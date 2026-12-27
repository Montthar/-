package com.example.data

import kotlinx.coroutines.flow.Flow

/**
 * Shared interface between local Room storage (phone-number mode, no cloud login required)
 * and optional Firestore storage (when the user explicitly signs in with Google).
 */
interface StudyDataSource {
    fun observeProfile(userId: String): Flow<StudentProfile?>
    fun observeTasks(userId: String): Flow<List<StudyTask>>
    fun observeQuizzes(userId: String): Flow<List<QuizRecord>>

    suspend fun ensureProfile(displayName: String): Result<Unit>
    suspend fun updateStage(stageId: String): Result<Unit>
    suspend fun updateDailyGoal(goal: Long): Result<Unit>

    suspend fun addTask(
        title: String,
        subject: String,
        stageName: String = "",
        details: String = "",
        taskType: TaskType = TaskType.HOMEWORK,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueLabel: String = "",
        listGroup: String = ""
    ): Result<Unit>

    suspend fun addTasksBatch(
        drafts: List<ParsedTaskDraft>,
        stageName: String
    ): Result<Int>

    suspend fun toggleTaskCompleted(taskId: String, completed: Boolean): Result<Unit>

    suspend fun updateTask(
        taskId: String,
        title: String,
        subject: String,
        details: String,
        taskType: TaskType,
        priority: TaskPriority,
        dueLabel: String,
        listGroup: String
    ): Result<Unit>

    suspend fun deleteTask(taskId: String): Result<Unit>

    suspend fun saveQuizRecordAndUpdateStats(
        subject: String,
        stageName: String,
        topic: String,
        sourceType: QuizSourceType,
        extractedText: String,
        correctCount: Int,
        totalQuestions: Int,
        feedbackSummary: String
    ): Result<Unit>

    suspend fun deleteQuizRecord(quizId: String): Result<Unit>
}
