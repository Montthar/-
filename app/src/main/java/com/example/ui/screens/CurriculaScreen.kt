package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CurriculumStage
import com.example.data.CurriculumSubject
import com.example.data.IraqiCurriculumCatalog
import com.example.data.LessonSummary
import com.example.ui.theme.PartialAmber
import com.example.ui.theme.PartialAmberContainer
import com.example.viewmodel.AsyncActionState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurriculaScreen(
    stage: CurriculumStage,
    quizGenerationState: AsyncActionState<Unit>,
    summaryState: AsyncActionState<LessonSummary>,
    onOpenStagePicker: () -> Unit,
    onStartQuiz: (stageName: String, subject: String, topic: String, questionCount: Int, includeWritten: Boolean) -> Unit,
    onSummarizeLesson: (stageName: String, subject: String, topic: String, extraNotes: String) -> Unit,
    onClearSummary: () -> Unit,
    onFormatSummaryForCopy: (LessonSummary) -> String,
    onAddLessonTask: (subject: String, topic: String) -> Unit,
    onNotify: (String) -> Unit
) {
    var selectedSubjectForAction by remember { mutableStateOf<CurriculumSubject?>(null) }
    var preselectedTopic by remember { mutableStateOf("") }
    var showSummarySheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "المناهج العراقية",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "تشمل ${IraqiCurriculumCatalog.allStages.size} مرحلة دراسية — اختر تحضيرك ليلخصه الذكاء الاصطناعي أو يختبرك به.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenStagePicker)
                            .testTag("curricula_stage_selector")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.School,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = stage.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "${stage.level.label}${if (stage.isMinisterial) " • صف وزاري" else ""} • ${stage.subjects.size} مادة",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                            }
                            Text(
                                text = "تغيير المرحلة",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (quizGenerationState is AsyncActionState.Loading) {
                item(key = "generating_banner") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "جاري تحضير اختبار مخصص وفق منهج ${stage.name}...",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            items(items = stage.subjects, key = { it.id }) { subject ->
                val accent = Color(subject.accentColorHex)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = subject.emoji, fontSize = 22.sp)
                                }
                                Column {
                                    Text(
                                        text = subject.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${subject.sampleTopics.size} فصول ومواضيع",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    preselectedTopic = subject.sampleTopics.firstOrNull().orEmpty()
                                    selectedSubjectForAction = subject
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("subject_summarize_button_${subject.id}")
                            ) {
                                Icon(Icons.Rounded.Summarize, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("لخّص تحضيري", style = MaterialTheme.typography.labelMedium)
                            }
                            Button(
                                onClick = {
                                    preselectedTopic = subject.sampleTopics.firstOrNull().orEmpty()
                                    selectedSubjectForAction = subject
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("subject_quiz_button_${subject.id}")
                            ) {
                                Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("اختبرني", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            subject.sampleTopics.forEach { topic ->
                                Surface(
                                    shape = CircleShape,
                                    color = accent.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                                    modifier = Modifier.clickable {
                                        preselectedTopic = topic
                                        selectedSubjectForAction = subject
                                    }
                                ) {
                                    Text(
                                        text = topic,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    val actionSubject = selectedSubjectForAction
    if (actionSubject != null) {
        LessonActionSheet(
            stage = stage,
            subject = actionSubject,
            initialTopic = preselectedTopic,
            isQuizLoading = quizGenerationState is AsyncActionState.Loading,
            onSummarize = { topic, extraNotes ->
                selectedSubjectForAction = null
                showSummarySheet = true
                onSummarizeLesson(stage.name, actionSubject.name, topic, extraNotes)
            },
            onStartQuiz = { topic, count, includeWritten ->
                onStartQuiz(stage.name, actionSubject.name, topic, count, includeWritten)
                selectedSubjectForAction = null
            },
            onAddToTasks = { topic ->
                onAddLessonTask(actionSubject.name, topic)
                selectedSubjectForAction = null
            },
            onDismiss = { selectedSubjectForAction = null }
        )
    }

    if (showSummarySheet && summaryState !is AsyncActionState.Idle) {
        LessonSummarySheet(
            state = summaryState,
            onFormatForCopy = onFormatSummaryForCopy,
            onStartQuiz = { summary ->
                showSummarySheet = false
                onClearSummary()
                onStartQuiz(summary.stageName, summary.subject, summary.topic, 5, true)
            },
            onAddToTasks = { summary ->
                onAddLessonTask(summary.subject, summary.topic)
            },
            onNotify = onNotify,
            onDismiss = {
                showSummarySheet = false
                onClearSummary()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LessonActionSheet(
    stage: CurriculumStage,
    subject: CurriculumSubject,
    initialTopic: String,
    isQuizLoading: Boolean,
    onSummarize: (topic: String, extraNotes: String) -> Unit,
    onStartQuiz: (topic: String, questionCount: Int, includeWritten: Boolean) -> Unit,
    onAddToTasks: (topic: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var topic by remember { mutableStateOf(initialTopic) }
    var extraNotes by remember { mutableStateOf("") }
    var count by remember { mutableIntStateOf(5) }
    var includeWritten by remember { mutableStateOf(true) }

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
            Text(
                text = "${subject.emoji} ${subject.name} (${stage.name})",
                style = MaterialTheme.typography.titleLarge
            )

            OutlinedTextField(
                value = topic,
                onValueChange = { topic = it },
                label = { Text("اختر أو اكتب تحضيرك (فصل / موضوع / درس)") },
                placeholder = { Text("مثال: الفصل الأول الدرس الثاني أو من ص 10 إلى 14") },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quiz_topic_input")
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                subject.sampleTopics.forEach { sample ->
                    FilterChip(
                        selected = topic == sample,
                        onClick = { topic = sample },
                        label = { Text(sample, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            OutlinedTextField(
                value = extraNotes,
                onValueChange = { extraNotes = it },
                label = { Text("تحديد إضافي للملخص (اختياري)") },
                placeholder = { Text("مثال: ركّز على التعاليل، أو من تعريف كذا إلى كذا") },
                maxLines = 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Prominent Summarize Preparation Button
            Button(
                onClick = { if (topic.isNotBlank()) onSummarize(topic, extraNotes) },
                enabled = topic.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("summarize_lesson_button")
            ) {
                Icon(Icons.Rounded.Summarize, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("لخّص تحضيري الآن")
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("عدد أسئلة الاختبار:", style = MaterialTheme.typography.labelLarge)
                listOf(3, 5, 8).forEach { option ->
                    FilterChip(
                        selected = count == option,
                        onClick = { count = option },
                        label = { Text("$option") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("أسئلة فهمية وكتابية (تصحيح ذكي)", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "جاوب بفهمك أو بصوتك — مو شرط حفظ حرفي",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = includeWritten, onCheckedChange = { includeWritten = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { if (topic.isNotBlank()) onAddToTasks(topic) },
                    enabled = topic.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(0.9f)
                ) {
                    Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("أضف كمهمة")
                }
                Button(
                    onClick = { if (topic.isNotBlank()) onStartQuiz(topic, count, includeWritten) },
                    enabled = !isQuizLoading && topic.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .testTag("start_curriculum_quiz_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ابدأ الاختبار")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LessonSummarySheet(
    state: AsyncActionState<LessonSummary>,
    onFormatForCopy: (LessonSummary) -> String,
    onStartQuiz: (LessonSummary) -> Unit,
    onAddToTasks: (LessonSummary) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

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
            when (state) {
                is AsyncActionState.Loading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "جاري تلخيص تحضيرك بذكاء...",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "نستخرج أهم النقاط والتعاريف والتعاليل والقواعد",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is AsyncActionState.Error -> {
                    ErrorBanner(message = state.message, onDismiss = onDismiss)
                }

                is AsyncActionState.Success -> {
                    val summary = state.data
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "ملخص تحضيرك",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = summary.topic,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${summary.subject} • ${summary.stageName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(onFormatForCopy(summary)))
                                onNotify("تم نسخ الملخص! تكدر تحفظه أو ترسله ✓")
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("نسخ")
                        }
                    }

                    // Overview
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = summary.overview,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }

                    // Key points
                    if (summary.keyPoints.isNotEmpty()) {
                        Text("أهم النقاط:", style = MaterialTheme.typography.titleMedium)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            summary.keyPoints.forEachIndexed { idx, point ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "${idx + 1}.",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = point,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Definitions & Reasons (تعاريف وتعاليل)
                    if (summary.definitionsAndReasons.isNotEmpty()) {
                        Text("تعاريف وتعاليل مهمة:", style = MaterialTheme.typography.titleMedium)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            summary.definitionsAndReasons.forEach { qa ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = qa.term,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = qa.explanation,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rules / Formulas
                    if (summary.rulesOrFormulas.isNotEmpty()) {
                        Text("قوانين وقواعد أساسية:", style = MaterialTheme.typography.titleMedium)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            summary.rulesOrFormulas.forEach { rule ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = rule,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Exam Tip
                    if (summary.examTip.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = PartialAmberContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = PartialAmber, modifier = Modifier.size(20.dp))
                                Column {
                                    Text("نصيحة للحفظ والامتحان:", style = MaterialTheme.typography.labelLarge, color = PartialAmber)
                                    Text(summary.examTip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onAddToTasks(summary) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(0.95f)
                        ) {
                            Icon(Icons.Rounded.AddTask, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("أضف كمهمة")
                        }
                        Button(
                            onClick = { onStartQuiz(summary) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .testTag("quiz_from_summary_button")
                        ) {
                            Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("اختبرني بهذا التحضير")
                        }
                    }
                }

                AsyncActionState.Idle -> Unit
            }
        }
    }
}
