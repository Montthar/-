package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

enum class AccountRole(val arabicLabel: String) {
    STUDENT("طالب"),
    PARENT("ولي أمر");

    companion object {
        fun safeFrom(raw: String?): AccountRole =
            entries.firstOrNull { it.name == raw?.uppercase() } ?: STUDENT
    }
}

@Entity(tableName = "local_account")
data class LocalAccountEntity(
    @PrimaryKey val id: Int = 1,
    val displayName: String,
    val phoneNumber: String,
    val role: String = AccountRole.STUDENT.name,
    val stageId: String = "prep_6_sci",
    val dailyGoal: Long = 5L,
    val streakDays: Long = 1L,
    val totalCorrect: Long = 0L,
    val totalAnswered: Long = 0L,
    val pairingPin: String = "1234",
    val lanSharingEnabled: Boolean = true,
    val linkedHost: String = "",
    val linkedPort: Int = 0,
    val linkedPin: String = "",
    val linkedStudentName: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_tasks")
data class LocalTaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subject: String = "عام",
    val stageName: String = "",
    val details: String = "",
    val taskType: String = TaskType.HOMEWORK.name,
    val priority: String = TaskPriority.MEDIUM.name,
    val completed: Boolean = false,
    val dueLabel: String = "",
    val listGroup: String = "",
    val fromParent: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_quizzes")
data class LocalQuizEntity(
    @PrimaryKey val id: String,
    val subject: String = "",
    val stageName: String = "",
    val topic: String = "",
    val sourceType: String = QuizSourceType.CURRICULUM.name,
    val extractedText: String = "",
    val correctCount: Long = 0L,
    val totalQuestions: Long = 1L,
    val feedbackSummary: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

@Dao
interface LocalAccountDao {
    @Query("SELECT * FROM local_account WHERE id = 1 LIMIT 1")
    fun observeAccount(): Flow<LocalAccountEntity?>

    @Query("SELECT * FROM local_account WHERE id = 1 LIMIT 1")
    suspend fun getAccount(): LocalAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: LocalAccountEntity)

    @Query("UPDATE local_account SET role = :role, updatedAtMs = :now WHERE id = 1")
    suspend fun updateRole(role: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE local_account SET stageId = :stageId, updatedAtMs = :now WHERE id = 1")
    suspend fun updateStage(stageId: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE local_account SET dailyGoal = :goal, updatedAtMs = :now WHERE id = 1")
    suspend fun updateDailyGoal(goal: Long, now: Long = System.currentTimeMillis())

    @Query("UPDATE local_account SET pairingPin = :pin, updatedAtMs = :now WHERE id = 1")
    suspend fun updatePairingPin(pin: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE local_account SET lanSharingEnabled = :enabled, updatedAtMs = :now WHERE id = 1")
    suspend fun updateLanSharing(enabled: Boolean, now: Long = System.currentTimeMillis())

    @Query(
        "UPDATE local_account SET totalCorrect = totalCorrect + :correctDelta, " +
            "totalAnswered = totalAnswered + :answeredDelta, updatedAtMs = :now WHERE id = 1"
    )
    suspend fun incrementQuizStats(
        correctDelta: Long,
        answeredDelta: Long,
        now: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE local_account SET linkedHost = :host, linkedPort = :port, " +
            "linkedPin = :pin, linkedStudentName = :studentName, updatedAtMs = :now WHERE id = 1"
    )
    suspend fun updateLinkedStudent(
        host: String,
        port: Int,
        pin: String,
        studentName: String,
        now: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM local_account")
    suspend fun clearAccount()
}

@Dao
interface LocalTaskDao {
    @Query("SELECT * FROM local_tasks ORDER BY completed ASC, createdAtMs DESC")
    fun observeTasks(): Flow<List<LocalTaskEntity>>

    @Query("SELECT * FROM local_tasks ORDER BY completed ASC, createdAtMs DESC")
    suspend fun getAllTasks(): List<LocalTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: LocalTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<LocalTaskEntity>)

    @Query("UPDATE local_tasks SET completed = :completed, updatedAtMs = :now WHERE id = :taskId")
    suspend fun toggleCompleted(taskId: String, completed: Boolean, now: Long = System.currentTimeMillis())

    @Query(
        "UPDATE local_tasks SET title = :title, subject = :subject, details = :details, " +
            "taskType = :taskType, priority = :priority, dueLabel = :dueLabel, listGroup = :listGroup, " +
            "updatedAtMs = :now WHERE id = :taskId"
    )
    suspend fun updateTask(
        taskId: String,
        title: String,
        subject: String,
        details: String,
        taskType: String,
        priority: String,
        dueLabel: String,
        listGroup: String,
        now: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM local_tasks WHERE id = :taskId")
    suspend fun deleteTask(taskId: String)
}

@Dao
interface LocalQuizDao {
    @Query("SELECT * FROM local_quizzes ORDER BY createdAtMs DESC")
    fun observeQuizzes(): Flow<List<LocalQuizEntity>>

    @Query("SELECT * FROM local_quizzes ORDER BY createdAtMs DESC")
    suspend fun getAllQuizzes(): List<LocalQuizEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuiz(quiz: LocalQuizEntity)

    @Query("DELETE FROM local_quizzes WHERE id = :quizId")
    suspend fun deleteQuiz(quizId: String)
}

@Database(
    entities = [
        LocalAccountEntity::class,
        LocalTaskEntity::class,
        LocalQuizEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LanadrusDatabase : RoomDatabase() {
    abstract fun accountDao(): LocalAccountDao
    abstract fun taskDao(): LocalTaskDao
    abstract fun quizDao(): LocalQuizDao

    companion object {
        @Volatile
        private var INSTANCE: LanadrusDatabase? = null

        fun getInstance(context: Context): LanadrusDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LanadrusDatabase::class.java,
                    "lanadrus_local.db"
                ).build().also { INSTANCE = it }
            }
    }
}
