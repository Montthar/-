package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : StudyDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("يرجى تسجيل الدخول بحساب Google أولاً.")

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun tasksCol(uid: String) = userDoc(uid).collection("tasks")
    private fun quizzesCol(uid: String) = userDoc(uid).collection("quizzes")

    override fun observeProfile(userId: String): Flow<StudentProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            userDoc(userId).snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            StudentProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    override fun observeTasks(userId: String): Flow<List<StudyTask>> = flow {
        val path = "users/$userId/tasks"
        emitAll(
            tasksCol(userId).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudyTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<StudyTask> { it.completed }
                            .thenByDescending { priorityRank(TaskPriority.safeFrom(it.priority)) }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    override fun observeQuizzes(userId: String): Flow<List<QuizRecord>> = flow {
        val path = "users/$userId/quizzes"
        emitAll(
            quizzesCol(userId).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        QuizRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logIfActiveUser(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    private fun logIfActiveUser(
        error: Throwable,
        op: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    private fun priorityRank(priority: TaskPriority): Int = when (priority) {
        TaskPriority.HIGH -> 3
        TaskPriority.MEDIUM -> 2
        TaskPriority.LOW -> 1
    }

    override suspend fun ensureProfile(displayName: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val snap = ref.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "طالب العراق" }.take(100)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "stageId" to "prep_6_sci",
                    "dailyGoal" to 5L,
                    "streakDays" to 1L,
                    "totalCorrect" to 0L,
                    "totalAnswered" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateStage(stageId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "stageId" to stageId.trim().take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateDailyGoal(goal: Long): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid)
            docPath = ref.path
            val boundedGoal = goal.coerceIn(1L, 50L)
            ref.update(
                mapOf(
                    "dailyGoal" to boundedGoal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun addTask(
        title: String,
        subject: String,
        stageName: String,
        details: String,
        taskType: TaskType,
        priority: TaskPriority,
        dueLabel: String,
        listGroup: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "عنوان المهمة مطلوب." }
            val cleanSubject = subject.trim().ifEmpty { "عام" }.take(80)
            val docRef = tasksCol(uid).document()
            docPath = docRef.path
            val payload = buildMap<String, Any> {
                put("userId", uid)
                put("title", cleanTitle)
                put("subject", cleanSubject)
                put("taskType", taskType.name)
                put("priority", priority.name)
                put("completed", false)
                if (stageName.isNotBlank()) put("stageName", stageName.trim().take(80))
                if (details.isNotBlank()) put("details", details.trim().take(600))
                if (dueLabel.isNotBlank()) put("dueLabel", dueLabel.trim().take(60))
                if (listGroup.isNotBlank()) put("listGroup", listGroup.trim().take(100))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun addTasksBatch(
        drafts: List<ParsedTaskDraft>,
        stageName: String
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks"
        return try {
            val uid = requireUserId()
            val validDrafts = drafts.filter { it.title.trim().isNotEmpty() }.take(30)
            if (validDrafts.isEmpty()) return Result.success(0)

            val batch = db.batch()
            validDrafts.forEach { draft ->
                val docRef = tasksCol(uid).document()
                docPath = docRef.path
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    put("title", draft.title.trim().take(200))
                    put("subject", draft.subject.trim().ifEmpty { "عام" }.take(80))
                    put("taskType", draft.taskType.name)
                    put("priority", draft.priority.name)
                    put("completed", false)
                    if (stageName.isNotBlank()) put("stageName", stageName.trim().take(80))
                    if (draft.details.isNotBlank()) put("details", draft.details.trim().take(600))
                    if (draft.dueLabel.isNotBlank()) put("dueLabel", draft.dueLabel.trim().take(60))
                    if (draft.listGroup.isNotBlank()) put("listGroup", draft.listGroup.trim().take(100))
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(validDrafts.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun toggleTaskCompleted(taskId: String, completed: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "معرف المهمة غير صالح." }
            val ref = tasksCol(uid).document(taskId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateTask(
        taskId: String,
        title: String,
        subject: String,
        details: String,
        taskType: TaskType,
        priority: TaskPriority,
        dueLabel: String,
        listGroup: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "معرف المهمة غير صالح." }
            val cleanTitle = title.trim().take(200)
            require(cleanTitle.isNotEmpty()) { "عنوان المهمة مطلوب." }
            val ref = tasksCol(uid).document(taskId)
            docPath = ref.path
            val payload = mapOf(
                "title" to cleanTitle,
                "subject" to subject.trim().ifEmpty { "عام" }.take(80),
                "details" to details.trim().take(600),
                "taskType" to taskType.name,
                "priority" to priority.name,
                "dueLabel" to dueLabel.trim().take(60),
                "listGroup" to listGroup.trim().take(100),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteTask(taskId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            require(taskId.isNotBlank()) { "معرف المهمة غير صالح." }
            val ref = tasksCol(uid).document(taskId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun saveQuizRecordAndUpdateStats(
        subject: String,
        stageName: String,
        topic: String,
        sourceType: QuizSourceType,
        extractedText: String,
        correctCount: Int,
        totalQuestions: Int,
        feedbackSummary: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/quizzes"
        return try {
            val uid = requireUserId()
            val safeTotal = totalQuestions.coerceIn(1, 100)
            val safeCorrect = correctCount.coerceIn(0, safeTotal)

            val quizRef = quizzesCol(uid).document()
            docPath = quizRef.path
            val quizPayload = buildMap<String, Any> {
                put("userId", uid)
                put("subject", subject.trim().ifEmpty { "عام" }.take(80))
                put("topic", topic.trim().ifEmpty { "اختبار عام" }.take(160))
                put("sourceType", sourceType.name)
                put("correctCount", safeCorrect.toLong())
                put("totalQuestions", safeTotal.toLong())
                if (stageName.isNotBlank()) put("stageName", stageName.trim().take(80))
                if (extractedText.isNotBlank()) put("extractedText", extractedText.trim().take(4000))
                if (feedbackSummary.isNotBlank()) put("feedbackSummary", feedbackSummary.trim().take(600))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val profileRef = userDoc(uid)
            val batch = db.batch()
            batch.set(quizRef, quizPayload)
            batch.update(
                profileRef,
                mapOf(
                    "totalCorrect" to FieldValue.increment(safeCorrect.toLong()),
                    "totalAnswered" to FieldValue.increment(safeTotal.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteQuizRecord(quizId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/quizzes/$quizId"
        return try {
            val uid = requireUserId()
            require(quizId.isNotBlank()) { "معرف الاختبار غير صالح." }
            val ref = quizzesCol(uid).document(quizId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
