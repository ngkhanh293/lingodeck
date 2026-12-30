package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val slot = ReminderSlot.fromName(intent.getStringExtra(ReminderScheduler.EXTRA_SLOT))
        ReminderScheduler.showVocabularyNotification(context, slot)
    }
}
