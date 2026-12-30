package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra(ReminderScheduler.EXTRA_SLOT_LABEL) ?: "Ôn tập"
        val notifId = intent.getIntExtra(ReminderScheduler.EXTRA_NOTIF_ID, ReminderScheduler.TEST_NOTIF_ID)
        ReminderScheduler.showVocabularyNotification(context, label, notifId)
    }
}
