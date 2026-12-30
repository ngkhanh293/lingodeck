package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.data.CachedReminderConfig
import com.example.data.LocalWidgetCache
import java.util.Calendar

enum class ReminderSlot(val requestCode: Int, val labelVi: String, val notifId: Int) {
    MORNING(1001, "Buổi sáng", 2001),
    NOON(1002, "Buổi trưa", 2002),
    EVENING(1003, "Buổi tối", 2003),
    TEST(1099, "Ôn tập nhanh", 2099);

    companion object {
        fun fromName(raw: String?): ReminderSlot =
            entries.firstOrNull { it.name == raw } ?: TEST
    }
}

object ReminderScheduler {
    const val CHANNEL_ID = "lingodeck_daily_reminders"
    const val EXTRA_SLOT = "extra_reminder_slot"
    const val EXTRA_OPEN_REVIEW = "extra_open_review"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun scheduleAll(context: Context, config: CachedReminderConfig = LocalWidgetCache.getReminderConfig(context)) {
        ensureChannel(context)
        if (!config.remindersEnabled) {
            cancelAll(context)
            return
        }
        scheduleSlot(context, ReminderSlot.MORNING, config.morningEnabled, config.morningHour, config.morningMinute)
        scheduleSlot(context, ReminderSlot.NOON, config.noonEnabled, config.noonHour, config.noonMinute)
        scheduleSlot(context, ReminderSlot.EVENING, config.eveningEnabled, config.eveningHour, config.eveningMinute)
    }

    fun scheduleSlot(
        context: Context,
        slot: ReminderSlot,
        enabled: Boolean,
        hour: Int,
        minute: Int
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_SLOT, slot.name)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            slot.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        if (!enabled) {
            alarmManager.cancel(pendingIntent)
            return
        }

        val triggerAt = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 5_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }.timeInMillis

        // Inexact daily repeat avoids restricted exact-alarm permissions while keeping Play policy compliance.
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            AlarmManager.INTERVAL_DAY,
            pendingIntent
        )
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        listOf(ReminderSlot.MORNING, ReminderSlot.NOON, ReminderSlot.EVENING).forEach { slot ->
            val intent = Intent(context, ReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                slot.requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
            }
        }
    }

    fun showVocabularyNotification(context: Context, slot: ReminderSlot): Boolean {
        ensureChannel(context)
        val config = LocalWidgetCache.getReminderConfig(context)
        val batch = LocalWidgetCache.pickRandomBatch(context, config.wordsPerReminder)
        if (batch.isEmpty()) return false

        val title = "${slot.labelVi} · ${batch.size} từ ôn tập"
        val summary = batch.joinToString(" · ") { item ->
            val pos = if (item.partOfSpeech.isNotBlank()) " (${item.partOfSpeech})" else ""
            "${item.word}$pos"
        }
        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(title)
        batch.forEach { item ->
            val posPart = if (item.partOfSpeech.isNotBlank()) " (${item.partOfSpeech})" else ""
            inboxStyle.addLine("${item.word}$posPart — ${item.meaningVi}")
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_REVIEW, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            slot.notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_vocab)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(inboxStyle)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(slot.notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
