package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CloudParentLinkRepository
import com.example.data.CloudParentSnapshot
import com.example.data.ParentNotificationHelper
import com.example.data.PhoneUtils
import com.example.data.QuizRecord
import com.example.data.StudentProfile
import com.example.data.StudyTask
import com.example.data.TaskPriority
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudStudentLinkSheet(
    studentUid: String,
    displayName: String,
    stageName: String,
    profile: StudentProfile?,
    tasks: List<StudyTask>,
    quizzes: List<QuizRecord>,
    cloudLinkRepo: CloudParentLinkRepository,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val snapshot by remember(cloudLinkRepo, studentUid) {
        cloudLinkRepo.observeSnapshot(studentUid)
    }.collectAsStateWithLifecycle(initialValue = null)
    var isWorking by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("ربط ولي الأمر بالحساب (رمز أو توكن)", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = when {
                            snapshot?.active == true && !snapshot?.parentUid.isNullOrBlank() -> "مرتبط الآن بولي أمر ويصله كل جديد ✓"
                            snapshot?.active == true -> "الرمز فعّال وبانتظار إدخاله عند ولي الأمر"
                            else -> "يشتغل من أي مكان بدون اشتراط نفس الواي-فاي"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (snapshot?.active == true && !snapshot?.parentUid.isNullOrBlank()) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val code = snapshot?.takeIf { it.active }?.linkCode.orEmpty()
            if (code.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (code.length == 4) "رمز الربط (4 أرقام)" else "توكن الربط الخاص بك",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (code.length == 4) code.toCharArray().joinToString("  ") else code,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 3.sp
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("cloud_link_code", code))
                                onNotify("تم نسخ رمز الربط ✓")
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("نسخ الرمز وإرساله لولي الأمر")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            cloudLinkRepo.createOrRotateCloudLink(
                                displayName = displayName,
                                stageName = stageName,
                                profile = profile,
                                tasks = tasks,
                                quizzes = quizzes,
                                useStrongToken = false
                            ).onSuccess {
                                onNotify("تم توليد رمز ربط من 4 أرقام ✓")
                            }.onFailure {
                                onNotify(it.localizedMessage ?: "تعذر توليد الرمز.")
                            }
                            isWorking = false
                        }
                    },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("رمز 4 أرقام")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            cloudLinkRepo.createOrRotateCloudLink(
                                displayName = displayName,
                                stageName = stageName,
                                profile = profile,
                                tasks = tasks,
                                quizzes = quizzes,
                                useStrongToken = true
                            ).onSuccess {
                                onNotify("تم توليد توكن ربط قوي ✓")
                            }.onFailure {
                                onNotify(it.localizedMessage ?: "تعذر توليد التوكن.")
                            }
                            isWorking = false
                        }
                    },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("توكن 8 أحرف")
                }
            }

            if (snapshot?.active == true) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isWorking = true
                            cloudLinkRepo.revokeCloudLink()
                                .onSuccess { onNotify("تم إيقاف ربط ولي الأمر.") }
                                .onFailure { onNotify(it.localizedMessage ?: "تعذر إيقاف الربط.") }
                            isWorking = false
                        }
                    },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("إيقاف المشاركة وإلغاء الربط")
                }
            }

            Text(
                text = "بمجرد إدخال هذا الرمز أو التوكن في حساب ولي الأمر، يوصله تلقائياً كل شي تكمله والباقي عليك مع إشعارات فورية.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudParentMonitorSheet(
    cloudLinkRepo: CloudParentLinkRepository,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val prefs = remember(context) { context.getSharedPreferences("lanadrus_cloud_parent", Context.MODE_PRIVATE) }

    var linkedStudentUid by remember { mutableStateOf(prefs.getString("linked_student_uid", "").orEmpty()) }
    var codeInput by remember { mutableStateOf("") }
    var isClaiming by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Remote homework sending fields
    var hwTitle by remember { mutableStateOf("") }
    var hwSubject by remember { mutableStateOf("عام") }
    var hwPriority by remember { mutableStateOf(TaskPriority.HIGH) }
    var isSending by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onNotify("تم تفعيل الإشعارات بنجاح ✓")
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ParentNotificationHelper.hasNotificationPermission(context)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val snapshot: CloudParentSnapshot? = if (linkedStudentUid.isNotBlank()) {
        remember(cloudLinkRepo, linkedStudentUid) {
            cloudLinkRepo.observeSnapshot(linkedStudentUid)
        }.collectAsStateWithLifecycle(initialValue = null).value
    } else {
        null
    }

    var previousSnap by remember(linkedStudentUid) { mutableStateOf<CloudParentSnapshot?>(null) }
    LaunchedEffect(snapshot) {
        val current = snapshot ?: return@LaunchedEffect
        val old = previousSnap
        if (old != null) {
            val oldCompleted = old.completedTitles.toSet()
            val newlyDone = current.completedTitles.filter { it !in oldCompleted }
            if (newlyDone.isNotEmpty()) {
                ParentNotificationHelper.notifyTaskCompleted(
                    context = context,
                    studentName = current.displayName.ifBlank { "الطالب" },
                    completedTitles = newlyDone,
                    totalCompleted = current.completedCount.toInt(),
                    totalPending = current.pendingCount.toInt()
                )
            }
            val oldQuizzes = old.recentQuizSummaries.toSet()
            val newQuiz = current.recentQuizSummaries.firstOrNull { it !in oldQuizzes }
            if (newQuiz != null) {
                ParentNotificationHelper.notifyQuizCompleted(
                    context = context,
                    studentName = current.displayName.ifBlank { "الطالب" },
                    quizSummary = newQuiz
                )
            }
        }
        previousSnap = current
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("متابعة الطالب بالحساب (رمز أو توكن)", style = MaterialTheme.typography.titleLarge)

            if (linkedStudentUid.isBlank()) {
                Text(
                    "أدخل رمز الـ 4 أرقام أو التوكن الظاهر في حساب الطالب لتصلك إشعارات بكل واجب يكمله وشنو باقي عليه من أي مكان.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = {
                        codeInput = it.take(18)
                        errorMsg = null
                    },
                    label = { Text("رمز الربط (4 أرقام) أو التوكن") },
                    placeholder = { Text("مثال: 4821 أو K9M2X4AB") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        scope.launch {
                            isClaiming = true
                            errorMsg = null
                            cloudLinkRepo.claimStudentByCode(codeInput)
                                .onSuccess { studentUid ->
                                    prefs.edit().putString("linked_student_uid", studentUid).apply()
                                    linkedStudentUid = studentUid
                                    onNotify("تم ربط حساب الطالب بنجاح ✓")
                                }
                                .onFailure { err ->
                                    errorMsg = err.localizedMessage ?: "تعذر الربط بالرمز."
                                }
                            isClaiming = false
                        }
                    },
                    enabled = !isClaiming && PhoneUtils.isValidCloudLinkCode(codeInput),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    if (isClaiming) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                    } else {
                        Text("ربط ومتابعة الطالب")
                    }
                }
            } else {
                val snap = snapshot
                if (snap == null) {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    val progress = (snap.completedCount.toFloat() / snap.dailyGoal.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(snap.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "${snap.stageName} • منجز: ${snap.completedCount} | متبقي: ${snap.pendingCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                            )
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                                color = Color(0xFFF0C265),
                                trackColor = Color.White.copy(alpha = 0.25f)
                            )
                            if (snap.lastEvent.isNotBlank()) {
                                Text(
                                    "آخر تحديث: ${snap.lastEvent}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFDECC8)
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !ParentNotificationHelper.hasNotificationPermission(context)
                            ) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                ParentNotificationHelper.notifyProgressSummary(
                                    context = context,
                                    studentName = snap.displayName.ifBlank { "الطالب" },
                                    completedTitles = snap.completedTitles,
                                    pendingTitles = snap.pendingTitles
                                )
                                onNotify("وصل إشعار بملخص المنجز والمتبقي ✓")
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("أرسل لي إشعار بالمنجز والمتبقي")
                    }

                    // Completed Section
                    Text("المهام التي أكملها (${snap.completedTitles.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (snap.completedTitles.isEmpty()) {
                        Text("لم يُكمل مهاماً بعد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        snap.completedTitles.forEach { t ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
                                Text(t, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    // Remaining Section
                    Text("المهام المتبقية (${snap.pendingTitles.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (snap.pendingTitles.isEmpty()) {
                        Text("أحسنت! ما بقى عليه أي واجب اليوم 🎉", style = MaterialTheme.typography.bodySmall, color = SuccessGreen)
                    } else {
                        snap.pendingTitles.forEach { t ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                                Text(t, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    // Quiz Results
                    if (snap.recentQuizSummaries.isNotEmpty()) {
                        Text("نتائج الاختبارات", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        snap.recentQuizSummaries.take(5).forEach { q ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                                Text(q, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    // Send Homework Remotely
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("إرسال واجب أو تذكير للطالب", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                value = hwTitle,
                                onValueChange = { hwTitle = it.take(150) },
                                label = { Text("عنوان الواجب") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = hwSubject,
                                onValueChange = { hwSubject = it.take(50) },
                                label = { Text("المادة") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TaskPriority.entries.forEach { p ->
                                    FilterChip(selected = hwPriority == p, onClick = { hwPriority = p }, label = { Text(p.arabicLabel) })
                                }
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        isSending = true
                                        cloudLinkRepo.sendRemoteTask(
                                            studentUid = linkedStudentUid,
                                            title = hwTitle,
                                            subject = hwSubject,
                                            details = "",
                                            priority = hwPriority,
                                            dueLabel = "اليوم"
                                        ).onSuccess {
                                            hwTitle = ""
                                            onNotify("وصل الواجب لحساب الطالب ✓")
                                        }.onFailure {
                                            onNotify(it.localizedMessage ?: "تعذر إرسال الواجب.")
                                        }
                                        isSending = false
                                    }
                                },
                                enabled = !isSending && hwTitle.trim().isNotEmpty(),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("إرسال للطالب")
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        prefs.edit().remove("linked_student_uid").apply()
                        linkedStudentUid = ""
                        previousSnap = null
                        onNotify("تم فصل المتابعة.")
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("فصل حساب الطالب")
                }
            }
        }
    }
}
