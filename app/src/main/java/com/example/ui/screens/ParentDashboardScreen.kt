package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DiscoveredStudentDevice
import com.example.data.LanStudentSnapshot
import com.example.data.LanTaskSnapshot
import com.example.data.ParentNotificationHelper
import com.example.data.PhoneUtils
import com.example.data.QuizSourceType
import com.example.data.TaskPriority
import com.example.data.TaskType
import com.example.ui.theme.SuccessGreen
import com.example.viewmodel.ParentViewModel

private enum class ParentTaskFilter(val label: String) {
    ALL("الكل"),
    PENDING("متبقية"),
    COMPLETED("منجزة ✓")
}

@Composable
fun ParentDashboardScreen(
    viewModel: ParentViewModel,
    onSwitchToStudent: () -> Unit,
    onLogout: () -> Unit
) {
    val account by viewModel.accountState.collectAsStateWithLifecycle()
    val discovered by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val isDiscovering by viewModel.isDiscovering.collectAsStateWithLifecycle()
    val linkedEndpoint by viewModel.linkedEndpoint.collectAsStateWithLifecycle()
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val isConnecting by viewModel.isConnecting.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val connectionError by viewModel.connectionError.collectAsStateWithLifecycle()
    val isSendingTask by viewModel.isSendingTask.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbarHostState.showSnackbar(it) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.sendSummaryNotificationNow()
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ParentNotificationHelper.hasNotificationPermission(context)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    var selectedDeviceForPin by remember { mutableStateOf<DiscoveredStudentDevice?>(null) }
    var showManualConnectDialog by remember { mutableStateOf(false) }
    var showSendTaskDialog by remember { mutableStateOf(false) }
    var taskFilter by remember { mutableStateOf(ParentTaskFilter.ALL) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (linkedEndpoint != null) {
                FloatingActionButton(
                    onClick = { showSendTaskDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("parent_send_task_fab")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "إرسال واجب للطالب")
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                item(key = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "لوحة ولي الأمر",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${account?.displayName ?: "ولي الأمر"} • متابعة عبر نفس شبكة Wi-Fi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onSwitchToStudent,
                                modifier = Modifier.testTag("switch_to_student_button")
                            ) {
                                Icon(
                                    Icons.Rounded.School,
                                    contentDescription = "التبديل لوضع الطالب",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onLogout,
                                modifier = Modifier.testTag("parent_logout_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "تسجيل الخروج",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                if (connectionError != null) {
                    item(key = "error") {
                        ErrorBanner(
                            message = connectionError.orEmpty(),
                            onDismiss = viewModel::clearConnectionError
                        )
                    }
                }

                val ep = linkedEndpoint
                val snap = snapshot
                if (ep == null) {
                    // Discovery / Pairing View
                    item(key = "discovery_card") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isDiscovering) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(28.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.WifiFind,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (isDiscovering) "جاري البحث عن جهاز الطالب..." else "جاهز للربط على نفس الواي-فاي",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "افتح تطبيق «لندرس» على جهاز الطالب وتأكد أن الجهازين متصلين بنفس الشبكة، ثم اضغط على اسم الطالب وأدخل رمز الربط المكوّن من 4 أرقام.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = viewModel::restartDiscovery,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("إعادة البحث")
                                    }
                                    OutlinedButton(
                                        onClick = { showManualConnectDialog = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("manual_connect_button")
                                    ) {
                                        Text("ربط بالـ IP")
                                    }
                                }
                            }
                        }
                    }

                    item(key = "devices_header") {
                        Text(
                            text = "الأجهزة المكتشفة على الشبكة (${discovered.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    if (discovered.isEmpty()) {
                        item(key = "no_devices") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.FamilyRestroom,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text("لم يتم العثور على جهاز طالب بعد", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "إذا كان الراوتر يمنع البحث التلقائي، استخدم زر «ربط بالـ IP» وأدخل العنوان الظاهر في جهاز الطالب.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(items = discovered, key = { "${it.host}:${it.port}" }) { device ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedDeviceForPin = device }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(SuccessGreen.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Wifi, contentDescription = null, tint = SuccessGreen)
                                        }
                                        Column {
                                            Text(device.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = listOfNotNull(
                                                    device.stageName.takeIf { it.isNotBlank() },
                                                    device.maskedPhone.takeIf { it.isNotBlank() }
                                                ).joinToString(" • ").ifBlank { "${device.host}:${device.port}" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = { selectedDeviceForPin = device },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text("ربط")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Connected Student Live Dashboard
                    item(key = "student_banner") {
                        StudentConnectedBanner(
                            studentName = snap?.displayName ?: ep.studentName,
                            stageName = snap?.stageName.orEmpty(),
                            maskedPhone = snap?.maskedPhone.orEmpty(),
                            dailyGoal = snap?.dailyGoal ?: 5L,
                            completedTasks = snap?.tasks?.count { it.completed } ?: 0,
                            isRefreshing = isRefreshing,
                            onRefresh = viewModel::refreshNow,
                            onDisconnect = viewModel::disconnectStudent
                        )
                    }

                    if (snap != null) {
                        val completedCount = snap.tasks.count { it.completed }
                        val totalTasks = snap.tasks.size
                        val accuracy = if (snap.totalAnswered > 0L) {
                            ((snap.totalCorrect * 100L) / snap.totalAnswered).toInt()
                        } else {
                            0
                        }

                        item(key = "stats_strip") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ParentStatCard(
                                    icon = Icons.Rounded.CheckCircle,
                                    value = "$completedCount/$totalTasks",
                                    label = "واجبات منجزة",
                                    tint = SuccessGreen,
                                    modifier = Modifier.weight(1f)
                                )
                                ParentStatCard(
                                    icon = Icons.Rounded.EmojiEvents,
                                    value = "${snap.quizzes.size}",
                                    label = "اختبارات",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.weight(1f)
                                )
                                ParentStatCard(
                                    icon = Icons.Rounded.AutoAwesome,
                                    value = "$accuracy%",
                                    label = "الدقة",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item(key = "send_task_cta") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showSendTaskDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("إرسال واجب", maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !ParentNotificationHelper.hasNotificationPermission(context)
                                        ) {
                                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            viewModel.sendSummaryNotificationNow()
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("parent_summary_notif_button")
                                ) {
                                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("إشعار بالملخص", maxLines = 1)
                                }
                            }
                        }

                        item(key = "tasks_header") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "مهام وواجبات الطالب (${snap.tasks.size})",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ParentTaskFilter.entries.forEach { f ->
                                        FilterChip(
                                            selected = taskFilter == f,
                                            onClick = { taskFilter = f },
                                            label = { Text(f.label) }
                                        )
                                    }
                                }
                            }
                        }

                        val filteredTasks = when (taskFilter) {
                            ParentTaskFilter.ALL -> snap.tasks
                            ParentTaskFilter.PENDING -> snap.tasks.filter { !it.completed }
                            ParentTaskFilter.COMPLETED -> snap.tasks.filter { it.completed }
                        }

                        if (filteredTasks.isEmpty()) {
                            item(key = "empty_tasks") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "لا توجد مهام في هذا القسم حالياً.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            }
                        } else {
                            items(items = filteredTasks, key = { it.id }) { task ->
                                ParentTaskRow(task)
                            }
                        }

                        if (snap.quizzes.isNotEmpty()) {
                            item(key = "quizzes_header") {
                                Text(
                                    text = "نتائج الاختبارات (${snap.quizzes.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            items(items = snap.quizzes.take(10), key = { "pq_${it.id}" }) { quiz ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(quiz.topic, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                            Text(
                                                "${quiz.subject} • ${QuizSourceType.safeFrom(quiz.sourceType).arabicLabel}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        SuccessPill("${quiz.correctCount}/${quiz.totalQuestions}")
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "loading_snapshot") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }

                item(key = "bottom_pad") { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }

    val pinTarget = selectedDeviceForPin
    if (pinTarget != null) {
        PairPinDialog(
            deviceName = pinTarget.displayName,
            isConnecting = isConnecting,
            errorMessage = connectionError,
            onConfirm = { pin ->
                viewModel.connectToStudent(
                    host = pinTarget.host,
                    port = pinTarget.port,
                    pin = pin,
                    fallbackName = pinTarget.displayName,
                    onSuccess = { selectedDeviceForPin = null }
                )
            },
            onDismiss = {
                selectedDeviceForPin = null
                viewModel.clearConnectionError()
            }
        )
    }

    if (showManualConnectDialog) {
        ManualConnectDialog(
            isConnecting = isConnecting,
            errorMessage = connectionError,
            onConfirm = { address, pin ->
                val parts = address.trim().split(":")
                val host = parts.getOrNull(0).orEmpty()
                val port = parts.getOrNull(1)?.let { PhoneUtils.normalizeDigits(it).toIntOrNull() } ?: 0
                viewModel.connectToStudent(
                    host = host,
                    port = port,
                    pin = pin,
                    onSuccess = { showManualConnectDialog = false }
                )
            },
            onDismiss = {
                showManualConnectDialog = false
                viewModel.clearConnectionError()
            }
        )
    }

    if (showSendTaskDialog) {
        SendTaskToStudentDialog(
            isSending = isSendingTask,
            onSend = { title, subject, details, priority, due ->
                viewModel.sendTaskToStudent(
                    title = title,
                    subject = subject,
                    details = details,
                    priority = priority,
                    dueLabel = due,
                    onSuccess = { showSendTaskDialog = false }
                )
            },
            onDismiss = { showSendTaskDialog = false }
        )
    }
}

@Composable
private fun StudentConnectedBanner(
    studentName: String,
    stageName: String,
    maskedPhone: String,
    dailyGoal: Long,
    completedTasks: Int,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onDisconnect: () -> Unit
) {
    val progress = (completedTasks.toFloat() / dailyGoal.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "متصل بجهاز الطالب ✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFDECC8)
                    )
                    Text(
                        text = studentName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    val subtitle = listOfNotNull(
                        stageName.takeIf { it.isNotBlank() },
                        maskedPhone.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                }
                Row {
                    IconButton(onClick = onRefresh) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "تحديث الآن")
                        }
                    }
                    IconButton(onClick = onDisconnect) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = "فصل الجهاز")
                    }
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = Color(0xFFF0C265),
                trackColor = Color.White.copy(alpha = 0.25f)
            )
            Text(
                text = "إنجاز اليوم: $completedTasks من $dailyGoal دروس",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f)
            )
        }
    }
}

@Composable
private fun ParentTaskRow(task: LanTaskSnapshot) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (task.completed) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (task.completed) "مكتمل" else "غير مكتمل",
                tint = if (task.completed) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                if (task.details.isNotBlank()) {
                    Text(
                        text = task.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniTag(task.subject, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    MiniTag(
                        TaskType.safeFrom(task.taskType).arabicLabel,
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (task.fromParent) {
                        MiniTag("من ولي الأمر", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun ParentStatCard(
    icon: ImageVector,
    value: String,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PairPinDialog(
    deviceName: String,
    isConnecting: Boolean,
    errorMessage: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ربط مع $deviceName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "أدخل رمز الربط (4 أرقام) الظاهر على شاشة الطالب عند الضغط على أيقونة الواي-فاي.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = PhoneUtils.normalizeDigits(it).filter(Char::isDigit).take(4) },
                    label = { Text("رمز الربط (4 أرقام)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(pin) },
                enabled = !isConnecting && pin.length == 4
            ) {
                Text(if (isConnecting) "جاري الربط..." else "ربط")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun ManualConnectDialog(
    isConnecting: Boolean,
    errorMessage: String?,
    onConfirm: (address: String, pin: String) -> Unit,
    onDismiss: () -> Unit
) {
    var address by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ربط يدوي بعنوان الشبكة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "انسخ عنوان الشبكة (مثل 192.168.1.15:45123) والرمز من شاشة ربط ولي الأمر في جهاز الطالب.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(40) },
                    label = { Text("عنوان الـ IP والمنفذ") },
                    placeholder = { Text("192.168.1.15:45123") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = PhoneUtils.normalizeDigits(it).filter(Char::isDigit).take(4) },
                    label = { Text("رمز الربط (4 أرقام)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(address, pin) },
                enabled = !isConnecting && address.contains(":") && pin.length == 4
            ) {
                Text(if (isConnecting) "جاري الاتصال..." else "اتصال")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

@Composable
private fun SendTaskToStudentDialog(
    isSending: Boolean,
    onSend: (title: String, subject: String, details: String, priority: TaskPriority, due: String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("عام") }
    var details by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(TaskPriority.HIGH) }
    var dueLabel by remember { mutableStateOf("اليوم") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إرسال واجب لجهاز الطالب") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(160) },
                    label = { Text("عنوان الواجب أو التذكير") },
                    placeholder = { Text("مثال: حل تمارين الرياضيات ص 24") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it.take(50) },
                    label = { Text("المادة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it.take(300) },
                    label = { Text("ملاحظة إضافية (اختياري)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dueLabel,
                    onValueChange = { dueLabel = it.take(30) },
                    label = { Text("الموعد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(p.arabicLabel) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSend(title, subject, details, priority, dueLabel) },
                enabled = !isSending && title.trim().isNotEmpty()
            ) {
                Text(if (isSending) "جاري الإرسال..." else "إرسال الآن")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
