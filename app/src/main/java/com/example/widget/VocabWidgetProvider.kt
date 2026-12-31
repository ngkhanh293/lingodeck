package com.example.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.AppBgTheme
import com.example.data.LocalWidgetCache

class VocabWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleAutoRotate(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelAutoRotate(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        scheduleAutoRotate(context)
        appWidgetIds.forEach { appWidgetId ->
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_NEXT_WORD, ACTION_AUTO_NEXT_WORD -> {
                LocalWidgetCache.advanceWidgetIndex(context)
                refreshAllWidgets(context)
            }
            ACTION_PREV_WORD -> {
                LocalWidgetCache.previousWidgetIndex(context)
                refreshAllWidgets(context)
            }
        }
    }

    companion object {
        const val ACTION_NEXT_WORD = "com.example.action.WIDGET_NEXT_WORD"
        const val ACTION_PREV_WORD = "com.example.action.WIDGET_PREV_WORD"
        const val ACTION_AUTO_NEXT_WORD = "com.example.action.WIDGET_AUTO_NEXT_WORD"
        private const val AUTO_ROTATE_REQUEST_CODE = 3001

        fun scheduleAutoRotate(context: Context) {
            val minutes = LocalWidgetCache.getWidgetRotateMinutes(context)
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, VocabWidgetProvider::class.java).apply {
                action = ACTION_AUTO_NEXT_WORD
            }
            val pi = PendingIntent.getBroadcast(
                context,
                AUTO_ROTATE_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.cancel(pi)
            if (minutes <= 0) return

            val intervalMs = minutes * 60_000L
            alarmManager.setInexactRepeating(
                AlarmManager.RTC,
                System.currentTimeMillis() + intervalMs,
                intervalMs,
                pi
            )
        }

        fun cancelAutoRotate(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, VocabWidgetProvider::class.java).apply {
                action = ACTION_AUTO_NEXT_WORD
            }
            val pi = PendingIntent.getBroadcast(
                context,
                AUTO_ROTATE_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
            }
        }

        fun refreshAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, VocabWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            ids.forEach { id ->
                updateSingleWidget(context, manager, id)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val (item, position, total) = LocalWidgetCache.getWidgetWord(context)
            val bgTheme = LocalWidgetCache.getAppBgTheme(context)

            val views = RemoteViews(context.packageName, R.layout.widget_vocab)
            views.setTextViewText(R.id.widget_topic, item.topic)
            views.setTextViewText(R.id.widget_counter, "$position / $total")
            views.setTextViewText(R.id.widget_word, item.word)
            views.setTextViewText(R.id.widget_meaning, item.meaningVi)
            views.setTextViewText(
                R.id.widget_example,
                item.exampleEn.ifBlank { "Chạm giữa để mở LingoDeck." }
            )

            // Apply optional anime / custom background image
            val hasCustomBitmap = if (bgTheme == AppBgTheme.CUSTOM) {
                LocalWidgetCache.loadCustomBgBitmapForWidget(context)?.let { bmp ->
                    views.setImageViewBitmap(R.id.widget_bg_image, bmp)
                    true
                } ?: false
            } else false

            val showBgImage = when (bgTheme) {
                AppBgTheme.FANTASY -> {
                    views.setImageViewResource(R.id.widget_bg_image, R.drawable.bg_anime_fantasy)
                    true
                }
                AppBgTheme.CITY_VIBE -> {
                    views.setImageViewResource(R.id.widget_bg_image, R.drawable.bg_anime_city)
                    true
                }
                AppBgTheme.CUSTOM -> hasCustomBitmap
                AppBgTheme.NONE -> false
            }

            if (showBgImage) {
                views.setViewVisibility(R.id.widget_bg_image, View.VISIBLE)
                views.setViewVisibility(R.id.widget_bg_scrim, View.VISIBLE)
                views.setTextColor(R.id.widget_word, Color.WHITE)
                views.setTextColor(R.id.widget_meaning, Color.parseColor("#F1F5F4"))
                views.setTextColor(R.id.widget_example, Color.parseColor("#D6E0DC"))
                views.setTextColor(R.id.widget_counter, Color.parseColor("#E0E8E5"))
                views.setTextColor(R.id.widget_hint, Color.parseColor("#C7D4CF"))
            } else {
                views.setViewVisibility(R.id.widget_bg_image, View.GONE)
                views.setViewVisibility(R.id.widget_bg_scrim, View.GONE)
                views.setTextColor(R.id.widget_word, Color.parseColor("#1E2421"))
                views.setTextColor(R.id.widget_meaning, Color.parseColor("#1E2421"))
                views.setTextColor(R.id.widget_example, Color.parseColor("#5D6661"))
                views.setTextColor(R.id.widget_counter, Color.parseColor("#7D8681"))
                views.setTextColor(R.id.widget_hint, Color.parseColor("#9AA39E"))
            }

            // Center area opens app
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                10,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_center_zone, openPendingIntent)

            // Left edge taps back to previous word
            val prevIntent = Intent(context, VocabWidgetProvider::class.java).apply {
                action = ACTION_PREV_WORD
            }
            val prevPendingIntent = PendingIntent.getBroadcast(
                context,
                21,
                prevIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_prev_zone, prevPendingIntent)

            // Right edge taps forward to next word
            val nextIntent = Intent(context, VocabWidgetProvider::class.java).apply {
                action = ACTION_NEXT_WORD
            }
            val nextPendingIntent = PendingIntent.getBroadcast(
                context,
                20,
                nextIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_next_zone, nextPendingIntent)

            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
