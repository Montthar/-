package com.example.data

import com.google.firebase.Timestamp
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

class LocalStudyRepository(
    private val db: LanadrusDatabase
) : StudyDataSource {

    private val accountDao = db.accountDao()
    private val taskDao = db.taskDao()
    private val quizDao = db.quizDao()

    fun observeAccount(): Flow<LocalAccountEntity?> = accountDao.observeAccount()

    suspend fun getAccount(): LocalAccountEntity? = accountDao.getAccount()

    suspend fun registerLocalAccount(
        displayName: String,
        phoneNumber: String,
        role: AccountRole,
        stageId: String
    ): Result<LocalAccountEntity> = try {
        val cleanName = displayName.trim().take(80)
        require(cleanName.isNotEmpty()) { "يرجى كتابة الاسم." }
        val normalizedPhone = PhoneUtils.normalizePhoneNumber(phoneNumber)
        require(PhoneUtils.isValidPhoneNumber(normalizedPhone)) { "يرجى إدخال رقم هاتف صحيح." }

        val existing = accountDao.getAccount()
        val now = System.currentTimeMillis()
        val entity = LocalAccountEntity(
            id = 1,
            displayName = cleanName,
            phoneNumber = normalizedPhone,
            role = role.name,
            stageId = stageId.ifBlank { existing?.stageId ?: "prep_6_sci" },
            dailyGoal = existing?.dailyGoal ?: 5L,
            streakDays = existing?.streakDays ?: 1L,
            totalCorrect = existing?.totalCorrect ?: 0L,
            totalAnswered = existing?.totalAnswered ?: 0L,
            pairingPin = existing?.pairingPin?.takeIf { PhoneUtils.isValidPairingPin(it) }
                ?: PhoneUtils.generatePairingPin(),
            lanSharingEnabled = existing?.lanSharingEnabled ?: true,
            linkedHost = existing?.linkedHost.orEmpty(),
            linkedPort = existing?.linkedPort ?: 0,
            linkedPin = existing?.linkedPin.orEmpty(),
            linkedStudentName = existing?.linkedStudentName.orEmpty(),
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now
        )
        accountDao.upsertAccount(entity)
        Result.success(entity)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun switchRole(role: AccountRole): Result<Unit> = runDbCatching {
        accountDao.updateRole(role.name)
    }

    suspend fun regeneratePairingPin(): Result<String> = try {
        val pin = PhoneUtils.generatePairingPin()
        accountDao.updatePairingPin(pin)
        Result.success(pin)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun setLanSharingEnabled(enabled: Boolean): Result<Unit> = runDbCatching {
        accountDao.updateLanSharing(enabled)
    }

    suspend fun saveLinkedStudent(
        host: String,
        port: Int,
        pin: String,
        studentName: String
    ): Result<Unit> = runDbCatching {
        accountDao.updateLinkedStudent(
            host = host.trim().take(80),
            port = port,
            pin = PhoneUtils.normalizeDigits(pin.trim()).take(4),
            studentName = studentName.trim().take(80)
        )
    }

    suspend fun clearLinkedStudent(): Result<Unit> = runDbCatching {
        accountDao.updateLinkedStudent(host = "", port = 0, pin = "", studentName = "")
    }

    suspend fun logoutLocalAccount(): Result<Unit> = runDbCatching {
        accountDao.clearAccount()
    }

    override fun observeProfile(userId: String): Flow<StudentProfile?> =
        accountDao.observeAccount().map { account ->
            account?.let {
                StudentProfile(
                    id = "local",
                    userId = it.phoneNumber,
                    displayName = it.displayName,
                    stageId = it.stageId,
                    dailyGoal = it.dailyGoal,
                    streakDays = it.streakDays,
                    totalCorrect = it.totalCorrect,
                    totalAnswered = it.totalAnswered,
                    createdAt = Timestamp(it.createdAtMs / 1000L, 0),
                    updatedAt = Timestamp(it.updatedAtMs / 1000L, 0)
                )
            }
        }

    override fun observeTasks(userId: String): Flow<List<StudyTask>> =
        taskDao.observeTasks().map { list ->
            list.map { it.toDomainTask() }
                .sortedWith(
                    compareBy<StudyTask> { it.completed }
                        .thenByDescending { priorityRank(TaskPriority.safeFrom(it.priority)) }
                        .thenByDescending { it.createdAt?.seconds ?: 0L }
                )
        }

    override fun observeQuizzes(userId: String): Flow<List<QuizRecord>> =
        quizDao.observeQuizzes().map { list -> list.map { it.toDomainQuiz() } }

    override suspend fun ensureProfile(displayName: String): Result<Unit> = Result.success(Unit)

    override suspend fun updateStage(stageId: String): Result<Unit> = runDbCatching {
        accountDao.updateStage(stageId.trim().take(60))
    }

    override suspend fun updateDailyGoal(goal: Long): Result<Unit> = runDbCatching {
        accountDao.updateDailyGoal(goal.coerceIn(1L, 50L))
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
    ): Result<Unit> = addTaskInternal(
        title = title,
        subject = subject,
        stageName = stageName,
        details = details,
        taskType = taskType,
        priority = priority,
        dueLabel = dueLabel,
        listGroup = listGroup,
        fromParent = false
    )

    suspend fun addTaskFromParent(
        title: String,
        subject: String,
        details: String,
        priority: TaskPriority,
        taskType: TaskType,
        dueLabel: String
    ): Result<Unit> {
        val stageName = accountDao.getAccount()?.let {
            IraqiCurriculumCatalog.stageById(it.stageId).name
        }.orEmpty()
        return addTaskInternal(
            title = title,
            subject = subject,
            stageName = stageName,
            details = details,
            taskType = taskType,
            priority = priority,
            dueLabel = dueLabel.ifBlank { "اليوم" },
            listGroup = "من ولي الأمر",
            fromParent = true
        )
    }

    private suspend fun addTaskInternal(
        title: String,
        subject: String,
        stageName: String,
        details: String,
        taskType: TaskType,
        priority: TaskPriority,
        dueLabel: String,
        listGroup: String,
        fromParent: Boolean
    ): Result<Unit> = runDbCatching {
        val cleanTitle = title.trim().take(200)
        require(cleanTitle.isNotEmpty()) { "عنوان المهمة مطلوب." }
        val now = System.currentTimeMillis()
        taskDao.insertTask(
            LocalTaskEntity(
                id = UUID.randomUUID().toString(),
                title = cleanTitle,
                subject = subject.trim().ifEmpty { "عام" }.take(80),
                stageName = stageName.trim().take(80),
                details = details.trim().take(600),
                taskType = taskType.name,
                priority = priority.name,
                completed = false,
                dueLabel = dueLabel.trim().take(60),
                listGroup = listGroup.trim().take(100),
                fromParent = fromParent,
                createdAtMs = now,
                updatedAtMs = now
            )
        )
    }

    override suspend fun addTasksBatch(
        drafts: List<ParsedTaskDraft>,
        stageName: String
    ): Result<Int> = try {
        val valid = drafts.filter { it.title.trim().isNotEmpty() }.take(30)
        if (valid.isEmpty()) {
            Result.success(0)
        } else {
            val now = System.currentTimeMillis()
            val entities = valid.mapIndexed { idx, draft ->
                LocalTaskEntity(
                    id = UUID.randomUUID().toString(),
                    title = draft.title.trim().take(200),
                    subject = draft.subject.trim().ifEmpty { "عام" }.take(80),
                    stageName = stageName.trim().take(80),
                    details = draft.details.trim().take(600),
                    taskType = draft.taskType.name,
                    priority = draft.priority.name,
                    completed = false,
                    dueLabel = draft.dueLabel.trim().take(60),
                    listGroup = draft.listGroup.trim().take(100),
                    fromParent = false,
                    createdAtMs = now - idx,
                    updatedAtMs = now
                )
            }
            taskDao.insertTasks(entities)
            Result.success(entities.size)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun toggleTaskCompleted(taskId: String, completed: Boolean): Result<Unit> = runDbCatching {
        require(taskId.isNotBlank()) { "معرف المهمة غير صالح." }
        taskDao.toggleCompleted(taskId, completed)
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
    ): Result<Unit> = runDbCatching {
        require(taskId.isNotBlank()) { "معرف المهمة غير صالح." }
        val cleanTitle = title.trim().take(200)
        require(cleanTitle.isNotEmpty()) { "عنوان المهمة مطلوب." }
        taskDao.updateTask(
            taskId = taskId,
            title = cleanTitle,
            subject = subject.trim().ifEmpty { "عام" }.take(80),
            details = details.trim().take(600),
            taskType = taskType.name,
            priority = priority.name,
            dueLabel = dueLabel.trim().take(60),
            listGroup = listGroup.trim().take(100)
        )
    }

    override suspend fun deleteTask(taskId: String): Result<Unit> = runDbCatching {
        require(taskId.isNotBlank()) { "معرف المهمة غير صالح." }
        taskDao.deleteTask(taskId)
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
    ): Result<Unit> = runDbCatching {
        val safeTotal = totalQuestions.coerceIn(1, 100)
        val safeCorrect = correctCount.coerceIn(0, safeTotal)
        quizDao.insertQuiz(
            LocalQuizEntity(
                id = UUID.randomUUID().toString(),
                subject = subject.trim().ifEmpty { "عام" }.take(80),
                stageName = stageName.trim().take(80),
                topic = topic.trim().ifEmpty { "اختبار عام" }.take(160),
                sourceType = sourceType.name,
                extractedText = extractedText.trim().take(4000),
                correctCount = safeCorrect.toLong(),
                totalQuestions = safeTotal.toLong(),
                feedbackSummary = feedbackSummary.trim().take(600),
                createdAtMs = System.currentTimeMillis()
            )
        )
        accountDao.incrementQuizStats(safeCorrect.toLong(), safeTotal.toLong())
    }

    override suspend fun deleteQuizRecord(quizId: String): Result<Unit> = runDbCatching {
        require(quizId.isNotBlank()) { "معرف الاختبار غير صالح." }
        quizDao.deleteQuiz(quizId)
    }

    suspend fun buildLanSnapshotJson(): JSONObject {
        val account = accountDao.getAccount()
        val tasks = taskDao.getAllTasks().take(100)
        val quizzes = quizDao.getAllQuizzes().take(40)
        val stage = IraqiCurriculumCatalog.stageById(account?.stageId ?: "prep_6_sci")

        val tasksArray = JSONArray()
        tasks.forEach { t ->
            tasksArray.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("subject", t.subject)
                    put("details", t.details)
                    put("taskType", t.taskType)
                    put("priority", t.priority)
                    put("completed", t.completed)
                    put("dueLabel", t.dueLabel)
                    put("listGroup", t.listGroup)
                    put("fromParent", t.fromParent)
                }
            )
        }

        val quizzesArray = JSONArray()
        quizzes.forEach { q ->
            quizzesArray.put(
                JSONObject().apply {
                    put("id", q.id)
                    put("subject", q.subject)
                    put("stageName", q.stageName)
                    put("topic", q.topic)
                    put("sourceType", q.sourceType)
                    put("correctCount", q.correctCount)
                    put("totalQuestions", q.totalQuestions)
                    put("feedbackSummary", q.feedbackSummary)
                    put("createdAtMs", q.createdAtMs)
                }
            )
        }

        return JSONObject().apply {
            put("ok", true)
            put("displayName", account?.displayName ?: "طالب")
            put("stageName", stage.name)
            put("maskedPhone", PhoneUtils.maskPhoneForBroadcast(account?.phoneNumber.orEmpty()))
            put("dailyGoal", account?.dailyGoal ?: 5L)
            put("streakDays", account?.streakDays ?: 1L)
            put("totalCorrect", account?.totalCorrect ?: 0L)
            put("totalAnswered", account?.totalAnswered ?: 0L)
            put("updatedAtMs", System.currentTimeMillis())
            put("tasks", tasksArray)
            put("quizzes", quizzesArray)
        }
    }

    private suspend inline fun runDbCatching(block: () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun priorityRank(priority: TaskPriority): Int = when (priority) {
        TaskPriority.HIGH -> 3
        TaskPriority.MEDIUM -> 2
        TaskPriority.LOW -> 1
    }

    private fun LocalTaskEntity.toDomainTask(): StudyTask = StudyTask(
        id = id,
        userId = "local",
        title = title,
        subject = subject,
        stageName = stageName,
        details = details,
        taskType = taskType,
        priority = priority,
        completed = completed,
        dueLabel = dueLabel,
        listGroup = listGroup,
        createdAt = Timestamp(createdAtMs / 1000L, 0),
        updatedAt = Timestamp(updatedAtMs / 1000L, 0)
    )

    private fun LocalQuizEntity.toDomainQuiz(): QuizRecord = QuizRecord(
        id = id,
        userId = "local",
        subject = subject,
        stageName = stageName,
        topic = topic,
        sourceType = sourceType,
        extractedText = extractedText,
        correctCount = correctCount,
        totalQuestions = totalQuestions,
        feedbackSummary = feedbackSummary,
        createdAt = Timestamp(createdAtMs / 1000L, 0),
        updatedAt = Timestamp(createdAtMs / 1000L, 0)
    )
}
