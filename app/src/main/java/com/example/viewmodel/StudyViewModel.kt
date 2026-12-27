package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiStudyRepository
import com.example.data.AnswerGradeResult
import com.example.data.CurriculumStage
import com.example.data.GradeVerdict
import com.example.data.IraqiCurriculumCatalog
import com.example.data.LessonSummary
import com.example.data.ParsedTaskDraft
import com.example.data.QuestionFormat
import com.example.data.QuizQuestion
import com.example.data.QuizRecord
import com.example.data.QuizSourceType
import com.example.data.ScannedPageAnalysis
import com.example.data.StudentProfile
import com.example.data.StudyDataSource
import com.example.data.StudyTask
import com.example.data.TaskPriority
import com.example.data.TaskType
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface AsyncActionState<out T> {
    data object Idle : AsyncActionState<Nothing>
    data object Loading : AsyncActionState<Nothing>
    data class Success<T>(val data: T) : AsyncActionState<T>
    data class Error(val message: String) : AsyncActionState<Nothing>
}

data class ActiveQuizSession(
    val subject: String,
    val stageName: String,
    val topic: String,
    val sourceType: QuizSourceType,
    val extractedText: String,
    val questions: List<QuizQuestion>,
    val currentIndex: Int = 0,
    val selectedOptionIndex: Int? = null,
    val writtenAnswer: String = "",
    val showHint: Boolean = false,
    val isGrading: Boolean = false,
    val currentGrade: AnswerGradeResult? = null,
    val results: Map<Int, AnswerGradeResult> = emptyMap(),
    val isFinished: Boolean = false,
    val isSaved: Boolean = false,
    val errorMessage: String? = null
) {
    val currentQuestion: QuizQuestion?
        get() = questions.getOrNull(currentIndex)

    val correctCount: Int
        get() = results.values.count { it.verdict == GradeVerdict.CORRECT }

    val partialCount: Int
        get() = results.values.count { it.verdict == GradeVerdict.PARTIAL }
}

class StudyViewModel(
    private val studyRepository: StudyDataSource,
    private val aiRepository: AiStudyRepository,
    private val currentUserId: String,
    initialDisplayName: String
) : ViewModel() {

    private companion object {
        const val TAG = "StudyViewModel"
        const val STOP_TIMEOUT_MS = 5_000L
    }

    init {
        viewModelScope.launch {
            studyRepository.ensureProfile(initialDisplayName).onFailure { err ->
                Log.w(TAG, "Failed to ensure profile", err)
            }
        }
    }

    val profileState: StateFlow<DataUiState<StudentProfile?>> =
        studyRepository.observeProfile(currentUserId)
            .map<StudentProfile?, DataUiState<StudentProfile?>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing profile", root)
                emit(DataUiState.Error(root.localizedMessage ?: "تعذر تحميل ملف الطالب."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DataUiState.Loading)

    val tasksState: StateFlow<DataUiState<List<StudyTask>>> =
        studyRepository.observeTasks(currentUserId)
            .map<List<StudyTask>, DataUiState<List<StudyTask>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing tasks", root)
                emit(DataUiState.Error(root.localizedMessage ?: "تعذر تحميل قائمة المهام."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DataUiState.Loading)

    val quizzesState: StateFlow<DataUiState<List<QuizRecord>>> =
        studyRepository.observeQuizzes(currentUserId)
            .map<List<QuizRecord>, DataUiState<List<QuizRecord>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing quizzes", root)
                emit(DataUiState.Error(root.localizedMessage ?: "تعذر تحميل سجل الاختبارات."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), DataUiState.Loading)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    // Photo scanning state
    private val _scanBitmap = MutableStateFlow<Bitmap?>(null)
    val scanBitmap: StateFlow<Bitmap?> = _scanBitmap.asStateFlow()

    private val _scanState = MutableStateFlow<AsyncActionState<ScannedPageAnalysis>>(AsyncActionState.Idle)
    val scanState: StateFlow<AsyncActionState<ScannedPageAnalysis>> = _scanState.asStateFlow()

    // Homework text parsing state
    private val _homeworkParseState = MutableStateFlow<AsyncActionState<List<ParsedTaskDraft>>>(AsyncActionState.Idle)
    val homeworkParseState: StateFlow<AsyncActionState<List<ParsedTaskDraft>>> = _homeworkParseState.asStateFlow()

    // Curriculum quiz generation state
    private val _quizGenerationState = MutableStateFlow<AsyncActionState<Unit>>(AsyncActionState.Idle)
    val quizGenerationState: StateFlow<AsyncActionState<Unit>> = _quizGenerationState.asStateFlow()

    // Lesson summary state
    private val _summaryState = MutableStateFlow<AsyncActionState<LessonSummary>>(AsyncActionState.Idle)
    val summaryState: StateFlow<AsyncActionState<LessonSummary>> = _summaryState.asStateFlow()

    // Active quiz session (modal full-screen)
    private val _activeQuiz = MutableStateFlow<ActiveQuizSession?>(null)
    val activeQuiz: StateFlow<ActiveQuizSession?> = _activeQuiz.asStateFlow()

    fun currentStage(): CurriculumStage {
        val profile = (profileState.value as? DataUiState.Success)?.data
        return IraqiCurriculumCatalog.stageById(profile?.stageId ?: "prep_6_sci")
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun selectStage(stageId: String) {
        viewModelScope.launch {
            studyRepository.updateStage(stageId)
                .onSuccess {
                    val stage = IraqiCurriculumCatalog.stageById(stageId)
                    _messages.tryEmit("تم تحديث مرحلتك إلى ${stage.name}")
                }
                .onFailure {
                    _messages.tryEmit(it.localizedMessage ?: "تعذر حفظ المرحلة الدراسية.")
                }
        }
    }

    fun updateDailyGoal(goal: Long) {
        viewModelScope.launch {
            studyRepository.updateDailyGoal(goal)
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "تعذر تحديث الهدف اليومي.") }
        }
    }

    // --- Task Management ---
    fun addTask(
        title: String,
        subject: String,
        details: String = "",
        taskType: TaskType = TaskType.HOMEWORK,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueLabel: String = "اليوم",
        listGroup: String = "واجبات اليوم"
    ) {
        val stageName = currentStage().name
        viewModelScope.launch {
            studyRepository.addTask(
                title = title,
                subject = subject,
                stageName = stageName,
                details = details,
                taskType = taskType,
                priority = priority,
                dueLabel = dueLabel,
                listGroup = listGroup
            ).onSuccess {
                _messages.tryEmit("تمت إضافة المهمة بنجاح ✓")
            }.onFailure {
                _messages.tryEmit(it.localizedMessage ?: "تعذر إضافة المهمة.")
            }
        }
    }

    fun updateTask(
        taskId: String,
        title: String,
        subject: String,
        details: String,
        taskType: TaskType,
        priority: TaskPriority,
        dueLabel: String,
        listGroup: String
    ) {
        viewModelScope.launch {
            studyRepository.updateTask(taskId, title, subject, details, taskType, priority, dueLabel, listGroup)
                .onSuccess { _messages.tryEmit("تم تحديث المهمة") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "تعذر تحديث المهمة.") }
        }
    }

    fun toggleTaskCompleted(task: StudyTask) {
        val newState = !task.completed
        viewModelScope.launch {
            studyRepository.toggleTaskCompleted(task.id, newState)
                .onSuccess {
                    if (newState) {
                        _messages.tryEmit("أحسنت! تم إنجاز «${task.title}» ✓")
                    }
                }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "تعذر تحديث حالة المهمة.") }
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            studyRepository.deleteTask(taskId)
                .onSuccess { _messages.tryEmit("تم حذف المهمة") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "تعذر حذف المهمة.") }
        }
    }

    fun parseHomeworkText(rawText: String, defaultSubject: String) {
        val cleaned = rawText.trim()
        if (cleaned.length < 3) {
            _homeworkParseState.value = AsyncActionState.Error("اكتب أو الصق نص الواجب أولاً.")
            return
        }
        val stageName = currentStage().name
        viewModelScope.launch {
            _homeworkParseState.value = AsyncActionState.Loading
            aiRepository.parseHomeworkToTasks(cleaned, stageName, defaultSubject)
                .onSuccess { drafts ->
                    _homeworkParseState.value = AsyncActionState.Success(drafts)
                }
                .onFailure { err ->
                    _homeworkParseState.value = AsyncActionState.Error(
                        err.localizedMessage ?: "تعذر ترتيب الواجبات."
                    )
                }
        }
    }

    fun saveParsedHomeworkDrafts(drafts: List<ParsedTaskDraft>) {
        val stageName = currentStage().name
        viewModelScope.launch {
            studyRepository.addTasksBatch(drafts, stageName)
                .onSuccess { count ->
                    _homeworkParseState.value = AsyncActionState.Idle
                    _messages.tryEmit("تم حفظ $count مهام منظمة في قائمتك ✓")
                }
                .onFailure { err ->
                    _messages.tryEmit(err.localizedMessage ?: "تعذر حفظ المهام.")
                }
        }
    }

    fun clearHomeworkParseState() {
        _homeworkParseState.value = AsyncActionState.Idle
    }

    fun addSuggestedTasksFromScan(analysis: ScannedPageAnalysis) {
        val drafts = analysis.suggestedTasks.map { title ->
            ParsedTaskDraft(
                title = title,
                subject = analysis.detectedSubject,
                details = "من صفحة: ${analysis.title}",
                taskType = TaskType.LESSON,
                priority = TaskPriority.MEDIUM,
                dueLabel = "اليوم",
                listGroup = "مهام الملزمة: ${analysis.title.take(40)}"
            )
        }
        saveParsedHomeworkDrafts(drafts)
    }

    fun formatTasksChecklistForCopy(tasks: List<StudyTask>, headerTitle: String): String {
        val builder = StringBuilder()
        builder.appendLine("📚 $headerTitle (${currentStage().name})")
        builder.appendLine("━━━━━━━━━━━━━━")
        tasks.groupBy { it.subject.ifBlank { "عام" } }.forEach { (subject, subjectTasks) ->
            builder.appendLine()
            builder.appendLine("▸ $subject:")
            subjectTasks.forEach { task ->
                val mark = if (task.completed) "✅" else "⬜"
                val detailSuffix = if (task.details.isNotBlank()) " — ${task.details}" else ""
                builder.appendLine("  $mark ${task.title}$detailSuffix")
            }
        }
        return builder.toString().trim()
    }

    // --- Photo Scan Flow ---
    fun setScanBitmap(bitmap: Bitmap?) {
        _scanBitmap.value = bitmap
        _scanState.value = AsyncActionState.Idle
    }

    fun analyzeCurrentScan(subject: String) {
        val bitmap = _scanBitmap.value ?: run {
            _scanState.value = AsyncActionState.Error("اختر صورة أو صوّر صفحة من الملزمة أولاً.")
            return
        }
        val stageName = currentStage().name
        viewModelScope.launch {
            _scanState.value = AsyncActionState.Loading
            aiRepository.analyzeMalzamaPage(bitmap, stageName, subject)
                .onSuccess { analysis ->
                    _scanState.value = AsyncActionState.Success(analysis)
                }
                .onFailure { err ->
                    _scanState.value = AsyncActionState.Error(
                        err.localizedMessage ?: "تعذر قراءة الصفحة."
                    )
                }
        }
    }

    fun startQuizFromScan(analysis: ScannedPageAnalysis) {
        _activeQuiz.value = ActiveQuizSession(
            subject = analysis.detectedSubject,
            stageName = currentStage().name,
            topic = analysis.title,
            sourceType = QuizSourceType.PHOTO,
            extractedText = analysis.extractedText.take(4000),
            questions = analysis.questions
        )
    }

    // --- Curriculum Quiz Flow ---
    fun startCurriculumQuiz(
        stageName: String,
        subject: String,
        topic: String,
        questionCount: Int = 5,
        includeWritten: Boolean = true
    ) {
        viewModelScope.launch {
            _quizGenerationState.value = AsyncActionState.Loading
            aiRepository.generateCurriculumQuiz(
                stageName = stageName,
                subject = subject,
                topic = topic,
                questionCount = questionCount,
                includeWritten = includeWritten
            ).onSuccess { questions ->
                _quizGenerationState.value = AsyncActionState.Idle
                _activeQuiz.value = ActiveQuizSession(
                    subject = subject,
                    stageName = stageName,
                    topic = topic,
                    sourceType = QuizSourceType.CURRICULUM,
                    extractedText = "",
                    questions = questions
                )
            }.onFailure { err ->
                _quizGenerationState.value = AsyncActionState.Error(
                    err.localizedMessage ?: "تعذر تحضير الاختبار."
                )
                _messages.tryEmit(err.localizedMessage ?: "تعذر تحضير الاختبار.")
            }
        }
    }

    fun clearQuizGenerationState() {
        _quizGenerationState.value = AsyncActionState.Idle
    }

    // --- Lesson Preparation Summarizer ---
    fun summarizeLesson(
        stageName: String,
        subject: String,
        topic: String,
        extraNotes: String = ""
    ) {
        val cleanTopic = topic.trim()
        if (cleanTopic.isEmpty()) {
            _summaryState.value = AsyncActionState.Error("اختر أو اكتب اسم تحضيرك أولاً.")
            return
        }
        viewModelScope.launch {
            _summaryState.value = AsyncActionState.Loading
            aiRepository.summarizeLesson(
                stageName = stageName,
                subject = subject,
                topic = cleanTopic,
                extraNotes = extraNotes
            ).onSuccess { summary ->
                _summaryState.value = AsyncActionState.Success(summary)
            }.onFailure { err ->
                _summaryState.value = AsyncActionState.Error(
                    err.localizedMessage ?: "تعذر تلخيص التحضير."
                )
            }
        }
    }

    fun clearSummaryState() {
        _summaryState.value = AsyncActionState.Idle
    }

    fun formatSummaryForCopy(summary: LessonSummary): String = buildString {
        appendLine("📘 ملخص: ${summary.topic}")
        appendLine("${summary.subject} • ${summary.stageName}")
        appendLine("━━━━━━━━━━━━━━")
        appendLine()
        appendLine(summary.overview)
        if (summary.keyPoints.isNotEmpty()) {
            appendLine()
            appendLine("🔹 أهم النقاط:")
            summary.keyPoints.forEach { appendLine("• $it") }
        }
        if (summary.definitionsAndReasons.isNotEmpty()) {
            appendLine()
            appendLine("📝 تعاريف وتعاليل مهمة:")
            summary.definitionsAndReasons.forEach { appendLine("• ${it.term}: ${it.explanation}") }
        }
        if (summary.rulesOrFormulas.isNotEmpty()) {
            appendLine()
            appendLine("📐 قوانين وقواعد:")
            summary.rulesOrFormulas.forEach { appendLine("• $it") }
        }
        if (summary.examTip.isNotBlank()) {
            appendLine()
            appendLine("💡 تذكير للامتحان: ${summary.examTip}")
        }
    }.trim()

    // --- Interactive Quiz Session Controls ---
    fun selectQuizOption(index: Int) {
        val session = _activeQuiz.value ?: return
        if (session.currentGrade != null || session.isGrading) return
        _activeQuiz.value = session.copy(selectedOptionIndex = index, errorMessage = null)
    }

    fun updateQuizWrittenAnswer(text: String) {
        val session = _activeQuiz.value ?: return
        if (session.currentGrade != null || session.isGrading) return
        _activeQuiz.value = session.copy(writtenAnswer = text, errorMessage = null)
    }

    fun toggleQuizHint() {
        val session = _activeQuiz.value ?: return
        _activeQuiz.value = session.copy(showHint = !session.showHint)
    }

    fun submitCurrentAnswer() {
        val session = _activeQuiz.value ?: return
        val question = session.currentQuestion ?: return
        if (session.currentGrade != null || session.isGrading) return

        if (question.format == QuestionFormat.MULTIPLE_CHOICE) {
            val chosen = session.selectedOptionIndex
            if (chosen == null) {
                _activeQuiz.value = session.copy(errorMessage = "اختر إجابة أولاً.")
                return
            }
            val isRight = chosen == question.correctIndex
            val verdict = if (isRight) GradeVerdict.CORRECT else GradeVerdict.WRONG
            val feedback = if (isRight) {
                "إجابة صحيحة وممتازة! أحسنت يا بطل."
            } else {
                "إجابة غير صحيحة. راجع الإجابة النموذجية أدناه وحاول تذكرها."
            }
            val grade = AnswerGradeResult(
                verdict = verdict,
                scorePercent = if (isRight) 100 else 0,
                feedback = feedback,
                correctedAnswer = question.modelAnswer
            )
            _activeQuiz.value = session.copy(
                currentGrade = grade,
                results = session.results + (question.id to grade),
                errorMessage = null
            )
        } else {
            val answer = session.writtenAnswer.trim()
            if (answer.isEmpty()) {
                _activeQuiz.value = session.copy(errorMessage = "اكتب إجابتك أولاً حتى يصححها الأستاذ الذكي.")
                return
            }
            viewModelScope.launch {
                _activeQuiz.value = _activeQuiz.value?.copy(isGrading = true, errorMessage = null)
                aiRepository.gradeWrittenAnswer(
                    stageName = session.stageName,
                    subject = session.subject,
                    question = question.prompt,
                    expectedAnswer = question.modelAnswer,
                    studentAnswer = answer
                ).onSuccess { grade ->
                    val latest = _activeQuiz.value ?: return@onSuccess
                    _activeQuiz.value = latest.copy(
                        isGrading = false,
                        currentGrade = grade,
                        results = latest.results + (question.id to grade),
                        errorMessage = null
                    )
                }.onFailure { err ->
                    val latest = _activeQuiz.value ?: return@onFailure
                    _activeQuiz.value = latest.copy(
                        isGrading = false,
                        errorMessage = err.localizedMessage ?: "تعذر تصحيح الإجابة، حاول مرة أخرى."
                    )
                }
            }
        }
    }

    fun nextQuestionOrFinish() {
        val session = _activeQuiz.value ?: return
        if (session.currentIndex + 1 < session.questions.size) {
            _activeQuiz.value = session.copy(
                currentIndex = session.currentIndex + 1,
                selectedOptionIndex = null,
                writtenAnswer = "",
                showHint = false,
                currentGrade = null,
                errorMessage = null
            )
        } else {
            val finished = session.copy(isFinished = true, errorMessage = null)
            _activeQuiz.value = finished
            saveFinishedQuiz(finished)
        }
    }

    private fun saveFinishedQuiz(session: ActiveQuizSession) {
        if (session.isSaved) return
        val correct = session.correctCount
        val total = session.questions.size
        val percent = if (total > 0) (correct * 100) / total else 0
        val summary = when {
            percent >= 80 -> "أداء متميز في ${session.subject}! استمر بهذا المستوى."
            percent >= 50 -> "مستوى جيد، راجع الأسئلة التي أخطأت فيها لتتقنها."
            else -> "بداية طيبة، أعد مراجعة الملزمة ثم جرب الاختبار مرة أخرى."
        }
        viewModelScope.launch {
            studyRepository.saveQuizRecordAndUpdateStats(
                subject = session.subject,
                stageName = session.stageName,
                topic = session.topic,
                sourceType = session.sourceType,
                extractedText = session.extractedText,
                correctCount = correct,
                totalQuestions = total,
                feedbackSummary = summary
            ).onSuccess {
                _activeQuiz.value = _activeQuiz.value?.copy(isSaved = true)
            }.onFailure { err ->
                Log.w(TAG, "Failed to save quiz record", err)
            }
        }
    }

    fun closeActiveQuiz() {
        _activeQuiz.value = null
    }

    fun deleteQuizRecord(quizId: String) {
        viewModelScope.launch {
            studyRepository.deleteQuizRecord(quizId)
                .onSuccess { _messages.tryEmit("تم حذف نتيجة الاختبار") }
                .onFailure { _messages.tryEmit(it.localizedMessage ?: "تعذر حذف السجل.") }
        }
    }
}
