package com.vanshavali.app.care

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.vanshavali.app.MainActivity
import com.vanshavali.app.R
import com.vanshavali.app.VanshavaliApp
import com.vanshavali.app.care.FirestoreCareStore.Companion.toCare
import com.vanshavali.core.care.CheckIn
import com.vanshavali.core.care.CheckInState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.concurrent.TimeUnit

/**
 * Notifications for the daily check-in, worked out on each phone (no server is needed):
 *  - the elder's phone reminds them to say "I'm fine", with a button that does it straight away;
 *  - a watching relative's phone tells them when the elder has not checked in by their time, or
 *    has asked for help.
 * Phones look every 15 minutes or so (Android may wait longer when the phone is asleep), and at
 * once while the app is open.
 */
object CareAlerts {
    private const val CHANNEL_REMIND = "checkin"
    private const val CHANNEL_ALERT = "checkin_alerts"
    private const val WORK = "care_checks"
    const val ACTION_FINE = "com.vanshavali.app.CHECK_IN_FINE"
    const val EXTRA_FAMILY = "familyId"
    const val EXTRA_PERSON = "personId"

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<CareWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_REMIND) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_REMIND, context.getString(R.string.channel_checkin), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        if (manager.getNotificationChannel(CHANNEL_ALERT) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ALERT, context.getString(R.string.channel_checkin_alerts), NotificationManager.IMPORTANCE_HIGH),
            )
        }
    }

    private fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun notificationId(familyId: String, personId: Long, kind: String): Int = "$kind/$familyId/$personId".hashCode()

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** "Good morning 🙏 — tap I'm fine", with the button right on the notification. */
    fun remindElder(context: Context, familyId: String, care: Care) {
        if (!allowed(context)) return
        ensureChannels(context)
        val id = notificationId(familyId, care.personId, "remind")
        val fine = PendingIntent.getBroadcast(
            context, id,
            Intent(context, CareActionReceiver::class.java).setAction(ACTION_FINE)
                .putExtra(EXTRA_FAMILY, familyId).putExtra(EXTRA_PERSON, care.personId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_REMIND)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.checkin_remind_title))
            .setContentText(context.getString(R.string.checkin_remind_body))
            .setContentIntent(openApp(context))
            .addAction(0, context.getString(R.string.checkin_fine_button), fine)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    /** Tells a watching relative that [care]'s elder has not checked in, or asked for help. */
    fun alertWatcher(context: Context, familyId: String, care: Care, help: Boolean, phone: String?) {
        if (!allowed(context)) return
        ensureChannels(context)
        val id = notificationId(familyId, care.personId, if (help) "help" else "late")
        val title: String
        val body: String
        if (help) {
            val at = care.lastHelp?.let { timeText(it) }.orEmpty()
            title = context.getString(R.string.checkin_help_title, care.name)
            body = context.getString(R.string.checkin_help_body, at)
        } else {
            title = context.getString(R.string.checkin_late_title, care.name)
            body = context.getString(R.string.checkin_late_body, care.name, CheckIn.clock(care.deadline))
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
        if (phone != null) {
            val call = PendingIntent.getActivity(
                context, id,
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(0, context.getString(R.string.call), call)
        }
        NotificationManagerCompat.from(context).notify(id, builder.build())
    }

    fun cancel(context: Context, familyId: String, personId: Long) {
        val manager = NotificationManagerCompat.from(context)
        listOf("remind", "late", "help").forEach { manager.cancel(notificationId(familyId, personId, it)) }
    }

    fun timeText(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
}

/** Looks at the check-ins of every family this user belongs to. */
class CareWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as VanshavaliApp
        if (!app.cloud.isAvailable) return Result.success()
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return Result.success()
        val db = FirebaseFirestore.getInstance()
        val prefs = applicationContext.getSharedPreferences("care", Context.MODE_PRIVATE)
        val familyIds = runCatching {
            (db.collection("users").document(uid).get().await().get("familyIds") as? List<*>).orEmpty().filterIsInstance<String>()
        }.getOrElse { return Result.retry() }
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = LocalDate.now(zone)
        val minuteOfDay = LocalTime.now(zone).let { it.hour * 60 + it.minute }
        for (familyId in familyIds) {
            val cares = runCatching { db.collection("families").document(familyId).collection("care").get().await() }
                .getOrNull()?.documents.orEmpty().mapNotNull { it.toCare() }
            for (care in cares) {
                val state = care.state(now, zone)
                val key = "$familyId/${care.personId}"
                if (care.elderUid == uid) {
                    if (state != CheckInState.FINE && minuteOfDay >= CheckIn.reminderAt(care.deadline) &&
                        prefs.getString("remind/$key", null) != today.toString()
                    ) {
                        prefs.edit().putString("remind/$key", today.toString()).apply()
                        CareAlerts.remindElder(applicationContext, familyId, care)
                    }
                    continue
                }
                if (uid !in care.watchers) continue
                when (state) {
                    CheckInState.HELP -> if (prefs.getLong("help/$key", 0L) != care.lastHelp) {
                        prefs.edit().putLong("help/$key", care.lastHelp ?: 0L).apply()
                        CareAlerts.alertWatcher(applicationContext, familyId, care, help = true, phone = phoneOf(db, familyId, care))
                    }
                    CheckInState.LATE -> if (prefs.getString("late/$key", null) != today.toString()) {
                        prefs.edit().putString("late/$key", today.toString()).apply()
                        CareAlerts.alertWatcher(applicationContext, familyId, care, help = false, phone = phoneOf(db, familyId, care))
                    }
                    CheckInState.FINE -> CareAlerts.cancel(applicationContext, familyId, care.personId)
                    CheckInState.WAITING -> Unit
                }
            }
        }
        return Result.success()
    }

    private suspend fun phoneOf(db: FirebaseFirestore, familyId: String, care: Care): String? = runCatching {
        db.collection("families").document(familyId).collection("persons").document(care.personId.toString())
            .get().await().getString("phone")
    }.getOrNull()
}

/** The "I'm fine 🙏" button on the elder's reminder: checks in without opening the app. */
class CareActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CareAlerts.ACTION_FINE) return
        val familyId = intent.getStringExtra(CareAlerts.EXTRA_FAMILY) ?: return
        val personId = intent.getLongExtra(CareAlerts.EXTRA_PERSON, -1L).takeIf { it >= 0 } ?: return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                CareAlerts.cancel(context, familyId, personId)
                withTimeoutOrNull(9_000) { FirestoreCareStore(familyId, uid).checkIn(personId, help = false) }
            } finally {
                pending.finish()
            }
        }
    }
}
