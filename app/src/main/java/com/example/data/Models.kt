package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TaskType(val arabicLabel: String) {
    LESSON("درس"),
    HOMEWORK("واجب"),
    REVIEW("مراجعة"),
    EXAM("امتحان");

    companion object {
        fun safeFrom(raw: String?): TaskType =
            entries.firstOrNull { it.name == raw?.uppercase() } ?: HOMEWORK
    }
}

enum class TaskPriority(val arabicLabel: String) {
    LOW("هادئ"),
    MEDIUM("مهم"),
    HIGH("عاجل");

    companion object {
        fun safeFrom(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw?.uppercase() } ?: MEDIUM
    }
}

enum class QuizSourceType(val arabicLabel: String) {
    PHOTO("صورة ملزمة"),
    CURRICULUM("منهج عراقي"),
    TEXT("نص مرسل");

    companion object {
        fun safeFrom(raw: String?): QuizSourceType =
            entries.firstOrNull { it.name == raw?.uppercase() } ?: CURRICULUM
    }
}

@Keep
@IgnoreExtraProperties
data class StudentProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "طالب العراق",
    val stageId: String = "prep_6_sci",
    val dailyGoal: Long = 5L,
    val streakDays: Long = 1L,
    val totalCorrect: Long = 0L,
    val totalAnswered: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val subject: String = "عام",
    val stageName: String = "",
    val details: String = "",
    val taskType: String = TaskType.HOMEWORK.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val completed: Boolean = false,
    val dueLabel: String = "",
    val listGroup: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuizRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subject: String = "",
    val stageName: String = "",
    val topic: String = "",
    val sourceType: String = QuizSourceType.CURRICULUM.name,
    val extractedText: String = "",
    val correctCount: Long = 0L,
    val totalQuestions: Long = 1L,
    val feedbackSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// Domain models returned from Firebase AI Logic
data class ParsedTaskDraft(
    val title: String,
    val subject: String,
    val details: String,
    val taskType: TaskType,
    val priority: TaskPriority,
    val dueLabel: String,
    val listGroup: String
)

enum class QuestionFormat {
    MULTIPLE_CHOICE,
    WRITTEN
}

data class QuizQuestion(
    val id: Int,
    val format: QuestionFormat,
    val prompt: String,
    val options: List<String> = emptyList(),
    val correctIndex: Int = -1,
    val modelAnswer: String,
    val hint: String = ""
)

enum class GradeVerdict {
    CORRECT,
    PARTIAL,
    WRONG
}

data class AnswerGradeResult(
    val verdict: GradeVerdict,
    val scorePercent: Int,
    val feedback: String,
    val correctedAnswer: String,
    val understoodPoints: List<String> = emptyList(),
    val missingPoints: List<String> = emptyList()
)

data class KeyTermQA(
    val term: String,
    val explanation: String
)

data class LessonSummary(
    val stageName: String,
    val subject: String,
    val topic: String,
    val overview: String,
    val keyPoints: List<String>,
    val definitionsAndReasons: List<KeyTermQA>,
    val rulesOrFormulas: List<String>,
    val examTip: String
)

data class ScannedPageAnalysis(
    val title: String,
    val detectedSubject: String,
    val extractedText: String,
    val summaryBullets: List<String>,
    val suggestedTasks: List<String>,
    val questions: List<QuizQuestion>
)
