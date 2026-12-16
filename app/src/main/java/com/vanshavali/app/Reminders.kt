package com.vanshavali.app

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
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.vanshavali.app.ui.components.eventEmoji
import com.vanshavali.app.ui.components.eventTitle
import com.vanshavali.core.calendar.EventKind
import com.vanshavali.core.calendar.FamilyCalendar
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * A notification each morning when the family has something that day: birthdays, anniversaries,
 * punyatithis and shraddh, plus a heads-up two days before a punyatithi or shraddh so there is
 * time to prepare.
 */
object Reminders {
    private const val CHANNEL = "family_days"
    private const val WORK = "morning_reminders"
    private val MORNING: LocalTime = LocalTime.of(7, 30)

    fun schedule(context: Context) {
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(MORNING)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    internal fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.channel_family_days), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    internal fun show(context: Context, title: String, lines: List<String>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val style = NotificationCompat.InboxStyle()
        lines.forEach { style.addLine(it) }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(lines.joinToString(" · "))
            .setStyle(style)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(1, notification)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as VanshavaliApp
        // A shared family is read from the phone's copy; give the cloud a moment if it has none yet.
        val graph = withTimeoutOrNull(30_000) { app.activeStore.value.snapshot() } ?: return Result.retry()
        if (graph.isEmpty()) return Result.success()
        val today = LocalDate.now()
        val events = FamilyCalendar.upcoming(graph, today, days = 3)
        val res = applicationContext.resources
        val lines = events.filter { it.date == today }.map { "${eventEmoji(it.kind)} ${eventTitle(res, it, graph)}" } +
            events.filter { it.date == today.plusDays(2) && (it.kind == EventKind.PUNYATITHI || it.kind == EventKind.PITRU_PAKSHA_SHRADDH) }
                .map { res.getString(R.string.in_two_days, "${eventEmoji(it.kind)} ${eventTitle(res, it, graph)}") }
        if (lines.isNotEmpty()) Reminders.show(applicationContext, res.getString(R.string.notification_title), lines)
        return Result.success()
    }
}
