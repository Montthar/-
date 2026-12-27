package com.example.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.util.Log
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

const val LAN_SERVICE_TYPE = "_lanadrus._tcp."
private const val TAG = "LanSync"
private const val MAX_REQUEST_BYTES = 16 * 1024
private const val SOCKET_TIMEOUT_MS = 5_000
private const val MAX_FAILED_PIN_ATTEMPTS = 5
private const val LOCKOUT_DURATION_MS = 60_000L

data class DiscoveredStudentDevice(
    val serviceName: String,
    val displayName: String,
    val stageName: String,
    val maskedPhone: String,
    val host: String,
    val port: Int
)

data class LanTaskSnapshot(
    val id: String,
    val title: String,
    val subject: String,
    val details: String,
    val taskType: String,
    val priority: String,
    val completed: Boolean,
    val dueLabel: String,
    val listGroup: String,
    val fromParent: Boolean
)

data class LanQuizSnapshot(
    val id: String,
    val subject: String,
    val stageName: String,
    val topic: String,
    val sourceType: String,
    val correctCount: Long,
    val totalQuestions: Long,
    val feedbackSummary: String,
    val createdAtMs: Long
)

data class LanStudentSnapshot(
    val displayName: String,
    val stageName: String,
    val maskedPhone: String,
    val dailyGoal: Long,
    val streakDays: Long,
    val totalCorrect: Long,
    val totalAnswered: Long,
    val tasks: List<LanTaskSnapshot>,
    val quizzes: List<LanQuizSnapshot>,
    val updatedAtMs: Long
)

fun getLocalWifiIpAddress(): String? = try {
    val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    val candidates = interfaces
        .filter { !it.isLoopback && it.isUp }
        .sortedByDescending {
            val name = it.name.lowercase()
            when {
                name.startsWith("wlan") -> 3
                name.startsWith("ap") -> 2
                name.startsWith("eth") -> 1
                else -> 0
            }
        }
    candidates.asSequence()
        .flatMap { it.inetAddresses.toList().asSequence() }
        .filterIsInstance<Inet4Address>()
        .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
        ?.hostAddress
} catch (e: Exception) {
    null
}

private fun isAllowedPrivateAddress(address: InetAddress?): Boolean {
    if (address == null) return false
    return address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress
}

private fun constantTimeEquals(a: String, b: String): Boolean {
    val bytesA = a.toByteArray(StandardCharsets.UTF_8)
    val bytesB = b.toByteArray(StandardCharsets.UTF_8)
    return MessageDigest.isEqual(bytesA, bytesB)
}

private fun readBoundedLine(reader: BufferedReader, maxChars: Int = MAX_REQUEST_BYTES): String? {
    val sb = StringBuilder()
    var count = 0
    while (count < maxChars) {
        val ch = reader.read()
        if (ch == -1) return if (sb.isEmpty()) null else sb.toString()
        if (ch == '\n'.code) return sb.toString()
        if (ch != '\r'.code) sb.append(ch.toChar())
        count++
    }
    return null
}

/**
 * Lightweight local Wi-Fi server hosted on the Student's device.
 * Accepts connections strictly from private LAN addresses and protects student data
 * with a constant-time verified 4-digit pairing PIN plus IP rate-limiting.
 */
class LanStudentServer(
    context: Context,
    private val localRepo: LocalStudyRepository,
    private val onParentTaskReceived: (title: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private var serverSocket: ServerSocket? = null
    private var serverScope: CoroutineScope? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private val failedAttempts = ConcurrentHashMap<String, Pair<Int, Long>>()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _serverPort = MutableStateFlow(0)
    val serverPort: StateFlow<Int> = _serverPort.asStateFlow()

    private val _localIp = MutableStateFlow(getLocalWifiIpAddress())
    val localIp: StateFlow<String?> = _localIp.asStateFlow()

    private val _connectedParentCount = MutableStateFlow(0)
    val connectedParentCount: StateFlow<Int> = _connectedParentCount.asStateFlow()

    private val _lastSyncMs = MutableStateFlow(0L)
    val lastSyncMs: StateFlow<Long> = _lastSyncMs.asStateFlow()

    fun refreshLocalIp() {
        _localIp.value = getLocalWifiIpAddress()
    }

    fun start(displayName: String, stageName: String, phoneNumber: String) {
        if (_isRunning.value) {
            refreshLocalIp()
            val port = _serverPort.value
            if (port > 0) {
                registerNsdService(port, displayName, stageName, phoneNumber)
            }
            return
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        serverScope = scope

        scope.launch {
            try {
                val socket = ServerSocket(0)
                serverSocket = socket
                val port = socket.localPort
                _serverPort.value = port
                _localIp.value = getLocalWifiIpAddress()
                _isRunning.value = true

                registerNsdService(port, displayName, stageName, phoneNumber)

                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (e: Exception) {
                        break
                    }
                    launch { handleClient(client) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "LAN server stopped: ${e.javaClass.simpleName}")
            } finally {
                _isRunning.value = false
                _serverPort.value = 0
            }
        }
    }

    fun stop() {
        unregisterNsdService()
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        serverScope?.cancel()
        serverScope = null
        _isRunning.value = false
        _serverPort.value = 0
    }

    private fun registerNsdService(
        port: Int,
        displayName: String,
        stageName: String,
        phoneNumber: String
    ) {
        val manager = nsdManager ?: return
        unregisterNsdService()

        val shortTag = PhoneUtils.maskPhoneForBroadcast(phoneNumber).takeLast(3)
        val safeServiceName = "Lanadrus-${shortTag}-${(port % 1000)}"
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = safeServiceName
            serviceType = LAN_SERVICE_TYPE
            setPort(port)
            setAttribute("name", displayName.trim().take(30))
            setAttribute("stage", stageName.trim().take(30))
            setAttribute("phone", PhoneUtils.maskPhoneForBroadcast(phoneNumber))
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.d(TAG, "NSD service registered")
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "NSD registration failed: $errorCode")
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) {
                Log.d(TAG, "NSD service unregistered")
            }

            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                Log.w(TAG, "NSD unregistration failed: $errorCode")
            }
        }
        registrationListener = listener
        try {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register NSD service: ${e.javaClass.simpleName}")
        }
    }

    private fun unregisterNsdService() {
        val listener = registrationListener ?: return
        registrationListener = null
        try {
            nsdManager?.unregisterService(listener)
        } catch (_: Exception) {
        }
    }

    private suspend fun handleClient(client: Socket) {
        client.use { socket ->
            if (!isAllowedPrivateAddress(socket.inetAddress)) {
                return
            }
            socket.soTimeout = SOCKET_TIMEOUT_MS
            val clientIp = socket.inetAddress?.hostAddress ?: "unknown"
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))

            val rawLine = try {
                readBoundedLine(reader)
            } catch (_: Exception) {
                return
            } ?: return

            val response = processRequest(clientIp, rawLine)
            try {
                writer.write(response.toString())
                writer.write("\n")
                writer.flush()
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun processRequest(clientIp: String, rawLine: String): JSONObject {
        val request = try {
            JSONObject(rawLine)
        } catch (_: Exception) {
            return errorJson("طلب غير صالح.")
        }

        val account = localRepo.getAccount() ?: return errorJson("حساب الطالب غير مهيأ بعد.")
        if (!account.lanSharingEnabled || AccountRole.safeFrom(account.role) != AccountRole.STUDENT) {
            return errorJson("مشاركة الطالب على الشبكة متوقفة حالياً.")
        }

        val cmd = request.optString("cmd", "")
        if (cmd == "PING") {
            val stage = IraqiCurriculumCatalog.stageById(account.stageId)
            return JSONObject().apply {
                put("ok", true)
                put("name", account.displayName)
                put("stage", stage.name)
                put("maskedPhone", PhoneUtils.maskPhoneForBroadcast(account.phoneNumber))
            }
        }

        // Check brute-force lockout for authenticated commands
        val now = System.currentTimeMillis()
        val existingBlock = failedAttempts[clientIp]
        if (existingBlock != null && existingBlock.first >= MAX_FAILED_PIN_ATTEMPTS && now < existingBlock.second) {
            return errorJson("تم إيقاف المحاولات مؤقتاً لمدة دقيقة بعد إدخال رمز خاطئ عدة مرات.")
        }

        val submittedPin = PhoneUtils.normalizeDigits(request.optString("pin", "").trim())
        if (!PhoneUtils.isValidPairingPin(submittedPin) || !constantTimeEquals(submittedPin, account.pairingPin)) {
            val currentFails = if (existingBlock != null && now < existingBlock.second) existingBlock.first + 1 else 1
            failedAttempts[clientIp] = currentFails to (now + LOCKOUT_DURATION_MS)
            return errorJson("رمز الربط غير صحيح.")
        }
        failedAttempts.remove(clientIp)

        return when (cmd) {
            "FETCH_SNAPSHOT" -> {
                _lastSyncMs.value = now
                _connectedParentCount.value = 1
                localRepo.buildLanSnapshotJson()
            }

            "ADD_TASK" -> {
                val title = request.optString("title", "").trim().take(200)
                if (title.isEmpty()) {
                    return errorJson("عنوان المهمة مطلوب.")
                }
                val subject = request.optString("subject", "عام").trim().ifEmpty { "عام" }.take(80)
                val details = request.optString("details", "").trim().take(600)
                val priority = TaskPriority.safeFrom(request.optString("priority", TaskPriority.HIGH.name))
                val taskType = TaskType.safeFrom(request.optString("taskType", TaskType.HOMEWORK.name))
                val dueLabel = request.optString("dueLabel", "اليوم").trim().ifEmpty { "اليوم" }.take(60)

                localRepo.addTaskFromParent(
                    title = title,
                    subject = subject,
                    details = details,
                    priority = priority,
                    taskType = taskType,
                    dueLabel = dueLabel
                ).fold(
                    onSuccess = {
                        _lastSyncMs.value = now
                        onParentTaskReceived(title)
                        JSONObject().apply {
                            put("ok", true)
                            put("message", "وصل الواجب لجهاز الطالب بنجاح ✓")
                        }
                    },
                    onFailure = {
                        errorJson("تعذر حفظ المهمة على جهاز الطالب.")
                    }
                )
            }

            else -> errorJson("أمر غير معروف.")
        }
    }

    private fun errorJson(message: String): JSONObject = JSONObject().apply {
        put("ok", false)
        put("error", message)
    }
}

/**
 * Local Wi-Fi discovery and sync client used on the Parent's device.
 * Discovers student devices running Lanadrus on the same Wi-Fi network without any cloud login.
 */
class LanParentClient(context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private val resolveQueueLock = Any()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredStudentDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredStudentDevice>> = _discoveredDevices.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    fun startDiscovery() {
        val manager = nsdManager ?: return
        stopDiscovery()
        _discoveredDevices.value = emptyList()

        try {
            val lock = wifiManager?.createMulticastLock("lanadrus_mdns_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        } catch (_: Exception) {
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _isDiscovering.value = true
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType != LAN_SERVICE_TYPE) return
                resolveServiceSafe(manager, service)
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _discoveredDevices.update { list ->
                    list.filterNot { it.serviceName == service.serviceName }
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _isDiscovering.value = false
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isDiscovering.value = false
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _isDiscovering.value = false
            }
        }
        discoveryListener = listener
        try {
            manager.discoverServices(LAN_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            _isDiscovering.value = false
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveServiceSafe(manager: NsdManager, service: NsdServiceInfo) {
        synchronized(resolveQueueLock) {
            try {
                manager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        Log.w(TAG, "Resolve failed: $errorCode")
                    }

                    override fun onServiceResolved(info: NsdServiceInfo) {
                        val host = info.host?.hostAddress ?: return
                        val port = info.port
                        if (port <= 0) return

                        val attrs = info.attributes
                        val name = attrs["name"]?.let { String(it, StandardCharsets.UTF_8) }
                            ?.ifBlank { "طالب" } ?: "طالب"
                        val stage = attrs["stage"]?.let { String(it, StandardCharsets.UTF_8) }.orEmpty()
                        val phone = attrs["phone"]?.let { String(it, StandardCharsets.UTF_8) }.orEmpty()

                        val device = DiscoveredStudentDevice(
                            serviceName = info.serviceName,
                            displayName = name,
                            stageName = stage,
                            maskedPhone = phone,
                            host = host,
                            port = port
                        )
                        _discoveredDevices.update { list ->
                            (list.filterNot { it.serviceName == device.serviceName || (it.host == host && it.port == port) } + device)
                                .sortedBy { it.displayName }
                        }
                    }
                })
            } catch (_: Exception) {
            }
        }
    }

    fun stopDiscovery() {
        val listener = discoveryListener
        discoveryListener = null
        if (listener != null) {
            try {
                nsdManager?.stopServiceDiscovery(listener)
            } catch (_: Exception) {
            }
        }
        try {
            multicastLock?.takeIf { it.isHeld }?.release()
        } catch (_: Exception) {
        }
        multicastLock = null
        _isDiscovering.value = false
    }

    suspend fun fetchSnapshot(
        host: String,
        port: Int,
        pin: String
    ): Result<LanStudentSnapshot> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("cmd", "FETCH_SNAPSHOT")
            put("pin", PhoneUtils.normalizeDigits(pin.trim()))
        }
        sendRequest(host, port, payload).mapCatching { json ->
            val tasksJson = json.optJSONArray("tasks")
            val tasks = buildList {
                if (tasksJson != null) {
                    for (i in 0 until tasksJson.length()) {
                        val obj = tasksJson.optJSONObject(i) ?: continue
                        add(
                            LanTaskSnapshot(
                                id = obj.optString("id"),
                                title = obj.optString("title"),
                                subject = obj.optString("subject", "عام"),
                                details = obj.optString("details"),
                                taskType = obj.optString("taskType", TaskType.HOMEWORK.name),
                                priority = obj.optString("priority", TaskPriority.MEDIUM.name),
                                completed = obj.optBoolean("completed", false),
                                dueLabel = obj.optString("dueLabel"),
                                listGroup = obj.optString("listGroup"),
                                fromParent = obj.optBoolean("fromParent", false)
                            )
                        )
                    }
                }
            }

            val quizzesJson = json.optJSONArray("quizzes")
            val quizzes = buildList {
                if (quizzesJson != null) {
                    for (i in 0 until quizzesJson.length()) {
                        val obj = quizzesJson.optJSONObject(i) ?: continue
                        add(
                            LanQuizSnapshot(
                                id = obj.optString("id"),
                                subject = obj.optString("subject", "عام"),
                                stageName = obj.optString("stageName"),
                                topic = obj.optString("topic"),
                                sourceType = obj.optString("sourceType", QuizSourceType.CURRICULUM.name),
                                correctCount = obj.optLong("correctCount", 0L),
                                totalQuestions = obj.optLong("totalQuestions", 1L).coerceAtLeast(1L),
                                feedbackSummary = obj.optString("feedbackSummary"),
                                createdAtMs = obj.optLong("createdAtMs", 0L)
                            )
                        )
                    }
                }
            }

            LanStudentSnapshot(
                displayName = json.optString("displayName", "طالب"),
                stageName = json.optString("stageName"),
                maskedPhone = json.optString("maskedPhone"),
                dailyGoal = json.optLong("dailyGoal", 5L).coerceAtLeast(1L),
                streakDays = json.optLong("streakDays", 1L),
                totalCorrect = json.optLong("totalCorrect", 0L),
                totalAnswered = json.optLong("totalAnswered", 0L),
                tasks = tasks,
                quizzes = quizzes,
                updatedAtMs = json.optLong("updatedAtMs", System.currentTimeMillis())
            )
        }
    }

    suspend fun sendTaskToStudent(
        host: String,
        port: Int,
        pin: String,
        title: String,
        subject: String,
        details: String,
        priority: TaskPriority,
        taskType: TaskType,
        dueLabel: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("cmd", "ADD_TASK")
            put("pin", PhoneUtils.normalizeDigits(pin.trim()))
            put("title", title.trim().take(200))
            put("subject", subject.trim().ifEmpty { "عام" }.take(80))
            put("details", details.trim().take(600))
            put("priority", priority.name)
            put("taskType", taskType.name)
            put("dueLabel", dueLabel.trim().ifEmpty { "اليوم" }.take(60))
        }
        sendRequest(host, port, payload).map { json ->
            json.optString("message", "تم إرسال الواجب لجهاز الطالب ✓")
        }
    }

    private fun sendRequest(host: String, port: Int, payload: JSONObject): Result<JSONObject> {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty() || port !in 1..65535) {
            return Result.failure(IllegalArgumentException("عنوان جهاز الطالب غير صالح."))
        }
        val address = try {
            InetAddress.getByName(cleanHost)
        } catch (_: Exception) {
            return Result.failure(IllegalArgumentException("تعذر الوصول لعنوان الجهاز على الشبكة."))
        }
        if (!isAllowedPrivateAddress(address)) {
            return Result.failure(SecurityException("يُسمح بالاتصال فقط بأجهزة نفس شبكة Wi-Fi المنزلية."))
        }

        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(address, port), SOCKET_TIMEOUT_MS)
                socket.soTimeout = SOCKET_TIMEOUT_MS
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))
                writer.write(payload.toString())
                writer.write("\n")
                writer.flush()

                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))
                val line = readBoundedLine(reader, maxChars = 512 * 1024)
                    ?: return Result.failure(IllegalStateException("لم يرد جهاز الطالب، تأكد أنه مفتوح على نفس الشبكة."))
                val json = JSONObject(line)
                if (!json.optBoolean("ok", false)) {
                    Result.failure(IllegalStateException(json.optString("error", "تعذر الاتصال بجهاز الطالب.")))
                } else {
                    Result.success(json)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.failure(IllegalStateException("تعذر الاتصال بجهاز الطالب. تأكد أن الجهازين على نفس الواي-فاي وتطبيق لندرس مفتوح."))
        }
    }
}
