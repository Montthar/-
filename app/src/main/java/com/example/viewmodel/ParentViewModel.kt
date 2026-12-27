package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DiscoveredStudentDevice
import com.example.data.LanParentClient
import com.example.data.LanStudentSnapshot
import com.example.data.LocalAccountEntity
import com.example.data.LocalStudyRepository
import com.example.data.ParentNotificationHelper
import com.example.data.PhoneUtils
import com.example.data.TaskPriority
import com.example.data.TaskType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LinkedEndpoint(
    val host: String,
    val port: Int,
    val pin: String,
    val studentName: String
)

class ParentViewModel(
    private val appContext: Context,
    private val localRepo: LocalStudyRepository,
    private val lanClient: LanParentClient
) : ViewModel() {

    val accountState: StateFlow<LocalAccountEntity?> = localRepo.observeAccount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), null)

    val discoveredDevices: StateFlow<List<DiscoveredStudentDevice>> = lanClient.discoveredDevices
    val isDiscovering: StateFlow<Boolean> = lanClient.isDiscovering

    private val _linkedEndpoint = MutableStateFlow<LinkedEndpoint?>(null)
    val linkedEndpoint: StateFlow<LinkedEndpoint?> = _linkedEndpoint.asStateFlow()

    private val _snapshot = MutableStateFlow<LanStudentSnapshot?>(null)
    val snapshot: StateFlow<LanStudentSnapshot?> = _snapshot.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _connectionError = MutableStateFlow<String?>(null)
    val connectionError: StateFlow<String?> = _connectionError.asStateFlow()

    private val _isSendingTask = MutableStateFlow(false)
    val isSendingTask: StateFlow<Boolean> = _isSendingTask.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var pollingJob: Job? = null
    private var previousSnapshot: LanStudentSnapshot? = null

    init {
        lanClient.startDiscovery()
        viewModelScope.launch {
            val saved = localRepo.getAccount()
            if (saved != null && saved.linkedHost.isNotBlank() && saved.linkedPort in 1..65535 &&
                PhoneUtils.isValidPairingPin(saved.linkedPin)
            ) {
                val ep = LinkedEndpoint(
                    host = saved.linkedHost,
                    port = saved.linkedPort,
                    pin = saved.linkedPin,
                    studentName = saved.linkedStudentName
                )
                _linkedEndpoint.value = ep
                refreshSnapshotInternal(ep, silent = true)
                startPolling(ep)
            }
        }
    }

    fun restartDiscovery() {
        _connectionError.value = null
        lanClient.startDiscovery()
        _messages.tryEmit("جاري البحث عن جهاز الطالب على نفس شبكة Wi-Fi...")
    }

    fun clearConnectionError() {
        _connectionError.value = null
    }

    fun connectToStudent(
        host: String,
        port: Int,
        pin: String,
        fallbackName: String = "طالب",
        onSuccess: () -> Unit = {}
    ) {
        val cleanHost = host.trim()
        val cleanPin = PhoneUtils.normalizeDigits(pin.trim())
        if (cleanHost.isEmpty() || port !in 1..65535) {
            _connectionError.value = "أدخل عنوان IP ورقم المنفذ بشكل صحيح."
            return
        }
        if (!PhoneUtils.isValidPairingPin(cleanPin)) {
            _connectionError.value = "رمز الربط يجب أن يتكون من 4 أرقام."
            return
        }

        viewModelScope.launch {
            _isConnecting.value = true
            _connectionError.value = null
            lanClient.fetchSnapshot(cleanHost, port, cleanPin)
                .onSuccess { snap ->
                    val name = snap.displayName.ifBlank { fallbackName }
                    val ep = LinkedEndpoint(cleanHost, port, cleanPin, name)
                    _linkedEndpoint.value = ep
                    previousSnapshot = snap
                    _snapshot.value = snap
                    _isConnecting.value = false
                    localRepo.saveLinkedStudent(cleanHost, port, cleanPin, name)
                    startPolling(ep)
                    _messages.tryEmit("تم الربط بجهاز $name بنجاح ✓")
                    sendSummaryNotificationInternal(snap)
                    onSuccess()
                }
                .onFailure { err ->
                    _isConnecting.value = false
                    _connectionError.value = err.localizedMessage ?: "تعذر الاتصال بجهاز الطالب."
                }
        }
    }

    fun refreshNow() {
        val ep = _linkedEndpoint.value ?: return
        viewModelScope.launch {
            refreshSnapshotInternal(ep, silent = false)
        }
    }

    fun sendSummaryNotificationNow() {
        val snap = _snapshot.value ?: run {
            _messages.tryEmit("لا توجد بيانات متصلة حالياً.")
            return
        }
        if (!ParentNotificationHelper.hasNotificationPermission(appContext)) {
            _messages.tryEmit("يرجى تفعيل صلاحية الإشعارات أولاً.")
            return
        }
        sendSummaryNotificationInternal(snap)
        _messages.tryEmit("تم إرسال إشعار بملخص المنجز والمتبقي ✓")
    }

    private fun sendSummaryNotificationInternal(snap: LanStudentSnapshot) {
        ParentNotificationHelper.notifyProgressSummary(
            context = appContext,
            studentName = snap.displayName.ifBlank { "الطالب" },
            completedTitles = snap.tasks.filter { it.completed }.map { it.title },
            pendingTitles = snap.tasks.filter { !it.completed }.map { it.title }
        )
    }

    private fun checkAndNotifyChanges(oldSnap: LanStudentSnapshot?, newSnap: LanStudentSnapshot) {
        if (oldSnap == null) return
        val oldCompletedIds = oldSnap.tasks.filter { it.completed }.map { it.id }.toSet()
        val newlyCompleted = newSnap.tasks.filter { it.completed && it.id !in oldCompletedIds }
        if (newlyCompleted.isNotEmpty()) {
            val totalCompleted = newSnap.tasks.count { it.completed }
            val totalPending = newSnap.tasks.count { !it.completed }
            ParentNotificationHelper.notifyTaskCompleted(
                context = appContext,
                studentName = newSnap.displayName.ifBlank { "الطالب" },
                completedTitles = newlyCompleted.map { it.title },
                totalCompleted = totalCompleted,
                totalPending = totalPending
            )
        }

        val oldQuizIds = oldSnap.quizzes.map { it.id }.toSet()
        val newQuiz = newSnap.quizzes.firstOrNull { it.id !in oldQuizIds }
        if (newQuiz != null) {
            ParentNotificationHelper.notifyQuizCompleted(
                context = appContext,
                studentName = newSnap.displayName.ifBlank { "الطالب" },
                quizSummary = "${newQuiz.subject}: ${newQuiz.topic} — الدرجة ${newQuiz.correctCount}/${newQuiz.totalQuestions}"
            )
        }
    }

    private suspend fun refreshSnapshotInternal(ep: LinkedEndpoint, silent: Boolean) {
        if (!silent) _isRefreshing.value = true
        lanClient.fetchSnapshot(ep.host, ep.port, ep.pin)
            .onSuccess { snap ->
                checkAndNotifyChanges(previousSnapshot, snap)
                previousSnapshot = snap
                _snapshot.value = snap
                _connectionError.value = null
                if (!silent) _isRefreshing.value = false
            }
            .onFailure { err ->
                if (!silent) _isRefreshing.value = false
                _connectionError.value = err.localizedMessage ?: "انقطع الاتصال مؤقتاً بجهاز الطالب."
            }
    }

    private fun startPolling(ep: LinkedEndpoint) {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                delay(6_000L)
                if (_linkedEndpoint.value == ep) {
                    refreshSnapshotInternal(ep, silent = true)
                }
            }
        }
    }

    fun sendTaskToStudent(
        title: String,
        subject: String,
        details: String,
        priority: TaskPriority,
        dueLabel: String,
        onSuccess: () -> Unit = {}
    ) {
        val ep = _linkedEndpoint.value ?: run {
            _messages.tryEmit("اربط جهاز الطالب أولاً.")
            return
        }
        if (title.trim().isEmpty()) {
            _messages.tryEmit("اكتب عنوان الواجب أو التذكير أولاً.")
            return
        }
        viewModelScope.launch {
            _isSendingTask.value = true
            lanClient.sendTaskToStudent(
                host = ep.host,
                port = ep.port,
                pin = ep.pin,
                title = title,
                subject = subject,
                details = details,
                priority = priority,
                taskType = TaskType.HOMEWORK,
                dueLabel = dueLabel.ifBlank { "اليوم" }
            ).onSuccess { msg ->
                _isSendingTask.value = false
                _messages.tryEmit(msg)
                refreshSnapshotInternal(ep, silent = true)
                onSuccess()
            }.onFailure { err ->
                _isSendingTask.value = false
                _messages.tryEmit(err.localizedMessage ?: "تعذر إرسال الواجب.")
            }
        }
    }

    fun disconnectStudent() {
        pollingJob?.cancel()
        pollingJob = null
        previousSnapshot = null
        _linkedEndpoint.value = null
        _snapshot.value = null
        _connectionError.value = null
        viewModelScope.launch {
            localRepo.clearLinkedStudent()
            lanClient.startDiscovery()
            _messages.tryEmit("تم فصل الاتصال بجهاز الطالب.")
        }
    }

    override fun onCleared() {
        pollingJob?.cancel()
        lanClient.stopDiscovery()
        super.onCleared()
    }
}
