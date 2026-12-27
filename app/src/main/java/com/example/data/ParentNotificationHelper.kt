package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object ParentNotificationHelper {
    private const val CHANNEL_ID = "lanadrus_parent_progress"
    private const val CHANNEL_NAME = "تقدم الطالب وواجباته"
    private const val CHANNEL_DESC = "إشعارات فورية لولي الأمر عند إكمال الطالب للواجبات أو الاختبارات وملخص المهام المتبقية"

    private const val NOTIF_ID_COMPLETED = 4101
    private const val NOTIF_ID_QUIZ = 4102
    private const val NOTIF_ID_SUMMARY = 4103

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = CHANNEL_DESC
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun contentIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun notifyTaskCompleted(
        context: Context,
        studentName: String,
        completedTitles: List<String>,
        totalCompleted: Int,
        totalPending: Int
    ) {
        if (!hasNotificationPermission(context) || completedTitles.isEmpty()) return
        ensureChannel(context)

        val title = "أنجز $studentName ✓"
        val headline = if (completedTitles.size == 1) {
            "${completedTitles.first()} — المنجز: $totalCompleted • المتبقي: $totalPending"
        } else {
            "أكمل ${completedTitles.size} مهام جديدة — المنجز: $totalCompleted • المتبقي: $totalPending"
        }

        val inbox = NotificationCompat.InboxStyle()
            .setBigContentTitle(title)
            .setSummaryText("المنجز: $totalCompleted | المتبقي: $totalPending")
        completedTitles.take(5).forEach { inbox.addLine("✓ $it") }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(headline)
            .setStyle(inbox)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent(context))
            .build()

        notifySafe(context, NOTIF_ID_COMPLETED, notification)
    }

    fun notifyQuizCompleted(
        context: Context,
        studentName: String,
        quizSummary: String
    ) {
        if (!hasNotificationPermission(context) || quizSummary.isBlank()) return
        ensureChannel(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("أكمل $studentName اختباراً جديداً 🏆")
            .setContentText(quizSummary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(quizSummary))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent(context))
            .build()

        notifySafe(context, NOTIF_ID_QUIZ, notification)
    }

    fun notifyProgressSummary(
        context: Context,
        studentName: String,
        completedTitles: List<String>,
        pendingTitles: List<String>
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val title = "ملخص $studentName: منجز ${completedTitles.size} • متبقي ${pendingTitles.size}"
        val shortText = if (pendingTitles.isEmpty()) {
            "ممتاز! أكمل جميع واجباته اليوم 🎉"
        } else {
            "المتبقي: ${pendingTitles.take(2).joinToString("، ")}"
        }

        val inbox = NotificationCompat.InboxStyle()
            .setBigContentTitle(title)
            .setSummaryText("تطبيق لندرس")

        completedTitles.take(3).forEach { inbox.addLine("✅ مكتمل: $it") }
        pendingTitles.take(4).forEach { inbox.addLine("⏳ متبقي: $it") }
        if (completedTitles.isEmpty() && pendingTitles.isEmpty()) {
            inbox.addLine("لا توجد مهام مسجلة حالياً.")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(inbox)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent(context))
            .build()

        notifySafe(context, NOTIF_ID_SUMMARY, notification)
    }

    private fun notifySafe(context: Context, id: Int, notification: android.app.Notification) {
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }
}
