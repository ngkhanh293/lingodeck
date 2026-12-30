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

object ReminderScheduler {
    const val CHANNEL_ID = "lingodeck_daily_reminders"
    const val EXTRA_SLOT_LABEL = "extra_reminder_slot_label"
    const val EXTRA_NOTIF_ID = "extra_reminder_notif_id"
    const val EXTRA_OPEN_REVIEW = "extra_open_review"
    private const val MAX_DYNAMIC_SLOTS = 10
    private const val BASE_REQUEST_CODE = 1000
    private const val BASE_NOTIF_ID = 2000
    const val TEST_NOTIF_ID = 2099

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

    fun scheduleAll(
        context: Context,
        config: CachedReminderConfig = LocalWidgetCache.getReminderConfig(context)
    ) {
        ensureChannel(context)
        cancelAll(context)
        if (!config.remindersEnabled) return

        config.customSlots.take(MAX_DYNAMIC_SLOTS).forEachIndexed { idx, slot ->
            if (!slot.enabled) return@forEachIndexed
            val slotNum = idx + 1
            scheduleSlot(
                context = context,
                requestCode = BASE_REQUEST_CODE + slotNum,
                notifId = BASE_NOTIF_ID + slotNum,
                label = "Lần $slotNum",
                hour = slot.hour,
                minute = slot.minute
            )
        }
    }

    private fun scheduleSlot(
        context: Context,
        requestCode: Int,
        notifId: Int,
        label: String,
        hour: Int,
        minute: Int
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_SLOT_LABEL, label)
            putExtra(EXTRA_NOTIF_ID, notifId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerAt = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 5_000L) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }.timeInMillis

        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            AlarmManager.INTERVAL_DAY,
            pendingIntent
        )
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (slotNum in 1..MAX_DYNAMIC_SLOTS) {
            val intent = Intent(context, ReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                BASE_REQUEST_CODE + slotNum,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
            }
        }
    }

    fun showVocabularyNotification(
        context: Context,
        label: String = "Ôn tập",
        notifId: Int = TEST_NOTIF_ID
    ): Boolean {
        ensureChannel(context)
        val config = LocalWidgetCache.getReminderConfig(context)
        val batch = LocalWidgetCache.pickRandomBatch(context, config.wordsPerReminder)
        if (batch.isEmpty()) return false

        val title = "$label · ${batch.size} từ ôn tập"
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
            notifId,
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
            NotificationManagerCompat.from(context).notify(notifId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
