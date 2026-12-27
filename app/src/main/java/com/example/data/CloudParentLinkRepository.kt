package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class CloudParentSnapshot(
    val studentUid: String = "",
    val linkCode: String = "",
    val parentUid: String = "",
    val active: Boolean = false,
    val displayName: String = "",
    val stageName: String = "",
    val dailyGoal: Long = 5L,
    val totalCorrect: Long = 0L,
    val totalAnswered: Long = 0L,
    val completedCount: Long = 0L,
    val pendingCount: Long = 0L,
    val completedTitles: List<String> = emptyList(),
    val pendingTitles: List<String> = emptyList(),
    val recentQuizSummaries: List<String> = emptyList(),
    val lastEvent: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudInboxTask(
    val id: String = "",
    val studentUid: String = "",
    val parentUid: String = "",
    val title: String = "",
    val subject: String = "عام",
    val details: String = "",
    val priority: String = TaskPriority.HIGH.name,
    val dueLabel: String = "اليوم"
)

class CloudParentLinkRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("سجّل الدخول بحساب Google للربط السحابي.")

    private fun codeDoc(code: String) = db.collection("parentLinkCodes").document(code)
    private fun snapshotDoc(studentUid: String) = db.collection("parentSnapshots").document(studentUid)
    private fun inboxCol(studentUid: String) = snapshotDoc(studentUid).collection("inbox")

    fun observeSnapshot(studentUid: String): Flow<CloudParentSnapshot?> = flow {
        val path = "parentSnapshots/$studentUid"
        emitAll(
            snapshotDoc(studentUid).snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            CloudParentSnapshot::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        (error as? Exception)?.let { handleFirestoreError(it, OperationType.GET, path) }
                    }
                    throw error
                }
        )
    }

    fun observeInbox(studentUid: String): Flow<List<CloudInboxTask>> = flow {
        val path = "parentSnapshots/$studentUid/inbox"
        emitAll(
            inboxCol(studentUid).snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        val title = doc.getString("title")?.trim().orEmpty()
                        if (title.isEmpty()) return@mapNotNull null
                        CloudInboxTask(
                            id = doc.id,
                            studentUid = doc.getString("studentUid").orEmpty(),
                            parentUid = doc.getString("parentUid").orEmpty(),
                            title = title,
                            subject = doc.getString("subject").orEmpty().ifBlank { "عام" },
                            details = doc.getString("details").orEmpty(),
                            priority = doc.getString("priority").orEmpty().ifBlank { TaskPriority.HIGH.name },
                            dueLabel = doc.getString("dueLabel").orEmpty().ifBlank { "اليوم" }
                        )
                    }
                }
                .catch { error ->
                    if (error !is CancellationException) {
                        (error as? Exception)?.let { handleFirestoreError(it, OperationType.LIST, path) }
                    }
                    throw error
                }
        )
    }

    suspend fun deleteInboxTask(studentUid: String, taskId: String): Result<Unit> = try {
        requireUserId()
        inboxCol(studentUid).document(taskId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "parentSnapshots/$studentUid/inbox/$taskId")
        Result.failure(e)
    }

    /**
     * Generates/rotates a 4-digit PIN or 8-char token for remote parent linking across any network.
     */
    suspend fun createOrRotateCloudLink(
        displayName: String,
        stageName: String,
        profile: StudentProfile?,
        tasks: List<StudyTask>,
        quizzes: List<QuizRecord>,
        useStrongToken: Boolean
    ): Result<String> = try {
        val uid = requireUserId()
        val existingSnap = snapshotDoc(uid).get().await()
        val oldCode = existingSnap.getString("linkCode").orEmpty()

        // Find an unclaimed code (up to 5 attempts)
        var chosenCode = ""
        var attempts = 0
        while (chosenCode.isEmpty() && attempts < 5) {
            attempts++
            val candidate = if (useStrongToken) {
                PhoneUtils.generateLinkToken(8)
            } else {
                PhoneUtils.generatePairingPin()
            }
            val check = codeDoc(candidate).get().await()
            if (!check.exists()) {
                chosenCode = candidate
            }
        }
        if (chosenCode.isEmpty()) {
            chosenCode = PhoneUtils.generateLinkToken(8)
        }

        val safeName = displayName.trim().ifBlank { "طالب العراق" }.take(100)
        val codePayload = mapOf(
            "studentUid" to uid,
            "studentName" to safeName,
            "parentUid" to "",
            "active" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        codeDoc(chosenCode).set(codePayload).await()

        val completed = tasks.filter { it.completed }
        val pending = tasks.filter { !it.completed }
        val quizSummaries = quizzes.take(20).map {
            "${it.subject}: ${it.topic} — ${it.correctCount}/${it.totalQuestions}".take(120)
        }

        val snapshotPayload = buildMap<String, Any> {
            put("studentUid", uid)
            put("linkCode", chosenCode)
            put("parentUid", "")
            put("active", true)
            put("displayName", safeName)
            put("stageName", stageName.take(80))
            put("dailyGoal", (profile?.dailyGoal ?: 5L).coerceIn(1L, 50L))
            put("totalCorrect", (profile?.totalCorrect ?: 0L).coerceIn(0L, 100_000L))
            put("totalAnswered", maxOf(profile?.totalCorrect ?: 0L, profile?.totalAnswered ?: 0L).coerceIn(0L, 100_000L))
            put("completedCount", completed.size.toLong().coerceAtMost(1000L))
            put("pendingCount", pending.size.toLong().coerceAtMost(1000L))
            put("completedTitles", completed.take(50).map { it.title.take(120) })
            put("pendingTitles", pending.take(50).map { it.title.take(120) })
            put("recentQuizSummaries", quizSummaries)
            put("lastEvent", "تم تفعيل رمز الربط لولي الأمر")
            put("updatedAt", FieldValue.serverTimestamp())
            if (!existingSnap.exists()) {
                put("createdAt", FieldValue.serverTimestamp())
            }
        }

        if (existingSnap.exists()) {
            snapshotDoc(uid).update(snapshotPayload).await()
        } else {
            snapshotDoc(uid).set(snapshotPayload).await()
        }

        // Disable old code if student rotated
        if (oldCode.isNotBlank() && oldCode != chosenCode) {
            runCatching {
                codeDoc(oldCode).update(
                    mapOf("active" to false, "parentUid" to "", "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
        }

        Result.success(chosenCode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "parentSnapshots")
        Result.failure(e)
    }

    suspend fun syncStudentSnapshot(
        displayName: String,
        stageName: String,
        profile: StudentProfile?,
        tasks: List<StudyTask>,
        quizzes: List<QuizRecord>,
        lastEvent: String = ""
    ): Result<Unit> = try {
        val uid = requireUserId()
        val snap = snapshotDoc(uid).get().await()
        if (!snap.exists() || snap.getBoolean("active") != true) {
            return Result.success(Unit)
        }
        val completed = tasks.filter { it.completed }
        val pending = tasks.filter { !it.completed }
        val quizSummaries = quizzes.take(20).map {
            "${it.subject}: ${it.topic} — ${it.correctCount}/${it.totalQuestions}".take(120)
        }

        val updates = mapOf(
            "displayName" to displayName.trim().ifBlank { "طالب العراق" }.take(100),
            "stageName" to stageName.take(80),
            "dailyGoal" to (profile?.dailyGoal ?: 5L).coerceIn(1L, 50L),
            "totalCorrect" to (profile?.totalCorrect ?: 0L).coerceIn(0L, 100_000L),
            "totalAnswered" to maxOf(profile?.totalCorrect ?: 0L, profile?.totalAnswered ?: 0L).coerceIn(0L, 100_000L),
            "completedCount" to completed.size.toLong().coerceAtMost(1000L),
            "pendingCount" to pending.size.toLong().coerceAtMost(1000L),
            "completedTitles" to completed.take(50).map { it.title.take(120) },
            "pendingTitles" to pending.take(50).map { it.title.take(120) },
            "recentQuizSummaries" to quizSummaries,
            "lastEvent" to lastEvent.take(200),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        snapshotDoc(uid).update(updates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "parentSnapshots")
        Result.failure(e)
    }

    suspend fun revokeCloudLink(): Result<Unit> = try {
        val uid = requireUserId()
        val snap = snapshotDoc(uid).get().await()
        if (snap.exists()) {
            val code = snap.getString("linkCode").orEmpty()
            snapshotDoc(uid).update(
                mapOf("active" to false, "parentUid" to "", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            if (code.isNotBlank()) {
                runCatching {
                    codeDoc(code).update(
                        mapOf("active" to false, "parentUid" to "", "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                }
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "parentSnapshots")
        Result.failure(e)
    }

    /**
     * Claims a student's cloud link by 4-digit PIN or alphanumeric token.
     */
    suspend fun claimStudentByCode(rawCode: String): Result<String> = try {
        val parentUid = requireUserId()
        val code = PhoneUtils.normalizeCloudLinkCode(rawCode)
        require(PhoneUtils.isValidCloudLinkCode(code)) {
            "أدخل رمز ربط صحيح (4 أرقام أو توكن من 6–16 حرف/رقم)."
        }

        val lookup = codeDoc(code).get().await()
        if (!lookup.exists()) {
            return Result.failure(IllegalArgumentException("رمز الربط غير موجود أو غير صحيح."))
        }
        val active = lookup.getBoolean("active") == true
        val studentUid = lookup.getString("studentUid").orEmpty()
        val currentParent = lookup.getString("parentUid").orEmpty()

        if (!active || studentUid.isBlank()) {
            return Result.failure(IllegalStateException("هذا الرمز متوقف حالياً، اطلب من الطالب توليد رمز جديد."))
        }
        if (studentUid == parentUid) {
            return Result.failure(IllegalArgumentException("هذا الرمز يخص حسابك نفسه؛ افتحه من حساب ولي الأمر."))
        }
        if (currentParent.isNotEmpty() && currentParent != parentUid) {
            return Result.failure(IllegalStateException("هذا الرمز مرتبط بحساب ولي أمر آخر. اطلب رمزاً جديداً من الطالب."))
        }

        if (currentParent.isEmpty()) {
            codeDoc(code).update(
                mapOf("parentUid" to parentUid, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            snapshotDoc(studentUid).update(
                mapOf("parentUid" to parentUid, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }

        Result.success(studentUid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "parentLinkCodes")
        Result.failure(e)
    }

    suspend fun sendRemoteTask(
        studentUid: String,
        title: String,
        subject: String,
        details: String,
        priority: TaskPriority,
        dueLabel: String
    ): Result<Unit> = try {
        val parentUid = requireUserId()
        val cleanTitle = title.trim().take(200)
        require(cleanTitle.isNotEmpty()) { "عنوان الواجب مطلوب." }

        val ref = inboxCol(studentUid).document()
        val payload = mapOf(
            "studentUid" to studentUid,
            "parentUid" to parentUid,
            "title" to cleanTitle,
            "subject" to subject.trim().ifEmpty { "عام" }.take(80),
            "details" to details.trim().take(600),
            "priority" to priority.name,
            "dueLabel" to dueLabel.trim().ifEmpty { "اليوم" }.take(60),
            "createdAt" to FieldValue.serverTimestamp()
        )
        ref.set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "parentSnapshots/$studentUid/inbox")
        Result.failure(e)
    }
}
