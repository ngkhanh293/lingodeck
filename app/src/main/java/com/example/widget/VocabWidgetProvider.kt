package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.LocalWidgetCache

class VocabWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateSingleWidget(context, appWidgetManager, appWidgetId, advance = false)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_NEXT_WORD) {
            LocalWidgetCache.advanceWidgetIndex(context)
            refreshAllWidgets(context)
        }
    }

    companion object {
        const val ACTION_NEXT_WORD = "com.example.action.WIDGET_NEXT_WORD"

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, VocabWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            ids.forEach { id ->
                updateSingleWidget(context, manager, id, advance = false)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int,
            advance: Boolean
        ) {
            val (item, position, total) = if (advance) {
                LocalWidgetCache.advanceWidgetIndex(context)
            } else {
                LocalWidgetCache.getWidgetWord(context)
            }

            val views = RemoteViews(context.packageName, R.layout.widget_vocab)
            views.setTextViewText(R.id.widget_topic, item.topic)
            views.setTextViewText(R.id.widget_counter, "$position / $total")
            views.setTextViewText(R.id.widget_word, item.word)

            val metaLine = buildString {
                if (item.phonetic.isNotBlank()) append(item.phonetic)
                if (item.partOfSpeech.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(item.partOfSpeech)
                }
            }.ifBlank { "English" }
            views.setTextViewText(R.id.widget_phonetic, metaLine)
            views.setTextViewText(R.id.widget_meaning, item.meaningVi)
            views.setTextViewText(
                R.id.widget_example,
                item.exampleEn.ifBlank { "Chạm để mở LingoDeck và ôn tập ngay." }
            )

            // Tap card to open the app
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                10,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPendingIntent)

            // Tap refresh button to show next word right on the home screen
            val nextIntent = Intent(context, VocabWidgetProvider::class.java).apply {
                action = ACTION_NEXT_WORD
            }
            val nextPendingIntent = PendingIntent.getBroadcast(
                context,
                20,
                nextIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_next_btn, nextPendingIntent)

            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
