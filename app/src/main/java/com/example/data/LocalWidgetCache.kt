package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.model.DEFAULT_TOPICS
import com.example.model.STARTER_WORDS
import com.example.model.UserPreferences
import com.example.model.VocabWord
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

enum class MeaningOrder(val key: String, val labelVi: String) {
    EN_PRIMARY("en_primary", "Anh to · Việt nhỏ"),
    VI_PRIMARY("vi_primary", "Việt to · Anh nhỏ");

    companion object {
        fun fromKey(key: String?): MeaningOrder =
            entries.firstOrNull { it.key == key } ?: EN_PRIMARY
    }
}

enum class AppBgTheme(val key: String, val labelVi: String) {
    NONE("none", "Mặc định"),
    FANTASY("fantasy", "Fantasy"),
    CITY_VIBE("city_vibe", "City Vibe"),
    CUSTOM("custom", "Ảnh tự chọn");

    companion object {
        fun fromKey(key: String?): AppBgTheme =
            entries.firstOrNull { it.key == key } ?: NONE
    }
}

data class CachedWord(
    val word: String,
    val phonetic: String,
    val partOfSpeech: String,
    val meaningVi: String,
    val exampleEn: String,
    val topic: String
)

data class ReminderTimeSlot(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean = true
)

data class CachedReminderConfig(
    val remindersEnabled: Boolean,
    val wordsPerReminder: Int,
    val morningEnabled: Boolean,
    val morningHour: Int,
    val morningMinute: Int,
    val noonEnabled: Boolean,
    val noonHour: Int,
    val noonMinute: Int,
    val eveningEnabled: Boolean,
    val eveningHour: Int,
    val eveningMinute: Int,
    val selectedTopics: List<String>,
    val customSlots: List<ReminderTimeSlot>
)

/**
 * Mirrors user flashcards and reminder settings locally so the home screen widget
 * and background AlarmManager notifications stay responsive even when offline or killed.
 */
object LocalWidgetCache {
    private const val PREFS_NAME = "lingodeck_local_cache"
    private const val KEY_WORDS_JSON = "cached_words_json"
    private const val KEY_WIDGET_INDEX = "widget_word_index"
    private const val KEY_WIDGET_TOPICS = "widget_topics_json"
    private const val KEY_REMINDER_CONFIG = "cached_reminder_config"
    private const val KEY_CUSTOM_SLOTS = "custom_reminder_slots_json"
    private const val KEY_WIDGET_ROTATE_MINUTES = "widget_rotate_minutes"
    private const val KEY_MEANING_ORDER = "flashcard_meaning_order"
    private const val KEY_REVIEW_SESSION_LIMIT = "review_session_limit"
    private const val KEY_APP_BG_THEME = "app_bg_theme"
    private const val KEY_CUSTOM_BG_VERSION = "custom_bg_version"
    private const val CUSTOM_BG_FILENAME = "custom_bg.jpg"

    fun defaultSlots(): List<ReminderTimeSlot> = listOf(
        ReminderTimeSlot(id = 1, hour = 7, minute = 30, enabled = true),
        ReminderTimeSlot(id = 2, hour = 12, minute = 15, enabled = true),
        ReminderTimeSlot(id = 3, hour = 20, minute = 30, enabled = true)
    )

    fun saveWords(context: Context, words: List<VocabWord>, selectedTopics: List<String>) {
        // Save all account words so the widget can independently filter by its own chosen topic(s).
        val array = JSONArray()
        words.forEach { w ->
            array.put(
                JSONObject().apply {
                    put("word", w.word)
                    put("phonetic", w.phonetic)
                    put("partOfSpeech", w.partOfSpeech)
                    put("meaningVi", w.meaningVi)
                    put("exampleEn", w.exampleEn)
                    put("topic", w.topic)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WORDS_JSON, array.toString())
            .apply()
    }

    fun getWords(context: Context): List<CachedWord> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WORDS_JSON, null)
        if (!raw.isNullOrBlank()) {
            try {
                val array = JSONArray(raw)
                val list = buildList {
                    for (i in 0 until array.length()) {
                        val o = array.optJSONObject(i) ?: continue
                        val word = o.optString("word").trim()
                        if (word.isNotEmpty()) {
                            add(
                                CachedWord(
                                    word = word,
                                    phonetic = o.optString("phonetic"),
                                    partOfSpeech = o.optString("partOfSpeech"),
                                    meaningVi = o.optString("meaningVi"),
                                    exampleEn = o.optString("exampleEn"),
                                    topic = o.optString("topic").ifBlank { DEFAULT_TOPICS.first() }
                                )
                            )
                        }
                    }
                }
                if (list.isNotEmpty()) return list
            } catch (_: Exception) {
                // Fall back to defaults below.
            }
        }
        return STARTER_WORDS.map {
            CachedWord(
                word = it.word,
                phonetic = it.phonetic,
                partOfSpeech = it.partOfSpeech,
                meaningVi = it.meaningVi,
                exampleEn = it.exampleEn,
                topic = it.topic
            )
        }
    }

    fun saveWidgetTopics(context: Context, topics: List<String>) {
        val clean = topics.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val arr = JSONArray(clean)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_WIDGET_TOPICS, arr.toString())
            .putInt(KEY_WIDGET_INDEX, 0)
            .apply()
    }

    fun getWidgetTopics(context: Context): List<String> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_WIDGET_TOPICS, null)
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                return buildList {
                    for (i in 0 until arr.length()) {
                        val t = arr.optString(i).trim()
                        if (t.isNotEmpty()) add(t)
                    }
                }
            } catch (_: Exception) {
                // Fall back to empty (all topics).
            }
        }
        return emptyList()
    }

    fun getWidgetWords(context: Context): List<CachedWord> {
        val all = getWords(context)
        val chosen = getWidgetTopics(context)
        if (chosen.isEmpty()) return all
        val filtered = all.filter { w -> chosen.any { it.equals(w.topic, ignoreCase = true) } }
        return if (filtered.isNotEmpty()) filtered else all
    }

    fun getWidgetWord(context: Context): Triple<CachedWord, Int, Int> {
        val words = getWidgetWords(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val index = prefs.getInt(KEY_WIDGET_INDEX, 0).let { idx ->
            ((idx % words.size) + words.size) % words.size
        }
        return Triple(words[index], index + 1, words.size)
    }

    fun advanceWidgetIndex(context: Context): Triple<CachedWord, Int, Int> {
        val words = getWidgetWords(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nextIndex = (prefs.getInt(KEY_WIDGET_INDEX, 0) + 1) % words.size
        prefs.edit().putInt(KEY_WIDGET_INDEX, nextIndex).apply()
        return Triple(words[nextIndex], nextIndex + 1, words.size)
    }

    fun previousWidgetIndex(context: Context): Triple<CachedWord, Int, Int> {
        val words = getWidgetWords(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevIndex = (prefs.getInt(KEY_WIDGET_INDEX, 0) - 1 + words.size) % words.size
        prefs.edit().putInt(KEY_WIDGET_INDEX, prevIndex).apply()
        return Triple(words[prevIndex], prevIndex + 1, words.size)
    }

    fun saveMeaningOrder(context: Context, order: MeaningOrder) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MEANING_ORDER, order.key)
            .apply()
    }

    fun getMeaningOrder(context: Context): MeaningOrder {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MEANING_ORDER, null)
        return MeaningOrder.fromKey(raw)
    }

    fun saveReviewSessionLimit(context: Context, limit: Int) {
        val safe = if (limit <= 0) 0 else limit.coerceIn(5, 200)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_REVIEW_SESSION_LIMIT, safe)
            .apply()
    }

    fun getReviewSessionLimit(context: Context): Int {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_REVIEW_SESSION_LIMIT, 20)
    }

    fun saveAppBgTheme(context: Context, theme: AppBgTheme) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APP_BG_THEME, theme.key)
            .apply()
    }

    fun getAppBgTheme(context: Context): AppBgTheme {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_APP_BG_THEME, null)
        return AppBgTheme.fromKey(raw)
    }

    fun getCustomBgFile(context: Context): File? {
        val file = File(context.applicationContext.filesDir, CUSTOM_BG_FILENAME)
        return if (file.exists() && file.length() > 0L) file else null
    }

    fun getCustomBgVersion(context: Context): Long {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(KEY_CUSTOM_BG_VERSION, 0L)
    }

    fun saveCustomBgFromUri(context: Context, uri: Uri): Boolean {
        return try {
            val appCtx = context.applicationContext
            val resolver = appCtx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: return false

            var sampleSize = 1
            val maxDim = 1280
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return false

            val outFile = File(appCtx.filesDir, CUSTOM_BG_FILENAME)
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            }
            bitmap.recycle()

            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_CUSTOM_BG_VERSION, System.currentTimeMillis())
                .putString(KEY_APP_BG_THEME, AppBgTheme.CUSTOM.key)
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadCustomBgBitmapForWidget(context: Context, maxWidth: Int = 720, maxHeight: Int = 360): Bitmap? {
        val file = getCustomBgFile(context) ?: return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxWidth || bounds.outHeight / sampleSize > maxHeight) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }

    fun saveWidgetRotateMinutes(context: Context, minutes: Int) {
        val safe = if (minutes <= 0) 0 else minutes.coerceIn(5, 720)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_WIDGET_ROTATE_MINUTES, safe)
            .apply()
    }

    fun getWidgetRotateMinutes(context: Context): Int {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_WIDGET_ROTATE_MINUTES, 30)
    }

    fun saveCustomSlots(context: Context, slots: List<ReminderTimeSlot>) {
        val clean = slots.take(10).mapIndexed { index, slot ->
            slot.copy(
                id = index + 1,
                hour = slot.hour.coerceIn(0, 23),
                minute = slot.minute.coerceIn(0, 59)
            )
        }
        val arr = JSONArray()
        clean.forEach { slot ->
            arr.put(
                JSONObject().apply {
                    put("id", slot.id)
                    put("hour", slot.hour)
                    put("minute", slot.minute)
                    put("enabled", slot.enabled)
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_SLOTS, arr.toString())
            .apply()
    }

    fun getCustomSlots(context: Context): List<ReminderTimeSlot> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_SLOTS, null)
        if (!raw.isNullOrBlank()) {
            try {
                val arr = JSONArray(raw)
                val parsed = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            ReminderTimeSlot(
                                id = o.optInt("id", i + 1).coerceIn(1, 10),
                                hour = o.optInt("hour", 8).coerceIn(0, 23),
                                minute = o.optInt("minute", 0).coerceIn(0, 59),
                                enabled = o.optBoolean("enabled", true)
                            )
                        )
                    }
                }
                if (parsed.isNotEmpty()) return parsed
            } catch (_: Exception) {
                // Fall back to defaults below.
            }
        }
        return defaultSlots()
    }

    fun saveReminderConfig(context: Context, prefs: UserPreferences) {
        val json = JSONObject().apply {
            put("remindersEnabled", prefs.remindersEnabled)
            put("wordsPerReminder", prefs.wordsPerReminder)
            put("morningEnabled", prefs.morningEnabled)
            put("morningHour", prefs.morningHour)
            put("morningMinute", prefs.morningMinute)
            put("noonEnabled", prefs.noonEnabled)
            put("noonHour", prefs.noonHour)
            put("noonMinute", prefs.noonMinute)
            put("eveningEnabled", prefs.eveningEnabled)
            put("eveningHour", prefs.eveningHour)
            put("eveningMinute", prefs.eveningMinute)
            put("selectedTopics", JSONArray(prefs.selectedTopics))
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_REMINDER_CONFIG, json.toString())
            .apply()
    }

    fun getReminderConfig(context: Context): CachedReminderConfig {
        val slots = getCustomSlots(context)
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_REMINDER_CONFIG, null)
        if (!raw.isNullOrBlank()) {
            try {
                val o = JSONObject(raw)
                val arr = o.optJSONArray("selectedTopics")
                val topics = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val t = arr.optString(i).trim()
                            if (t.isNotEmpty()) add(t)
                        }
                    }
                }
                return CachedReminderConfig(
                    remindersEnabled = o.optBoolean("remindersEnabled", true),
                    wordsPerReminder = o.optInt("wordsPerReminder", 3).coerceIn(1, 10),
                    morningEnabled = o.optBoolean("morningEnabled", true),
                    morningHour = o.optInt("morningHour", 7).coerceIn(0, 23),
                    morningMinute = o.optInt("morningMinute", 30).coerceIn(0, 59),
                    noonEnabled = o.optBoolean("noonEnabled", true),
                    noonHour = o.optInt("noonHour", 12).coerceIn(0, 23),
                    noonMinute = o.optInt("noonMinute", 15).coerceIn(0, 59),
                    eveningEnabled = o.optBoolean("eveningEnabled", true),
                    eveningHour = o.optInt("eveningHour", 20).coerceIn(0, 23),
                    eveningMinute = o.optInt("eveningMinute", 30).coerceIn(0, 59),
                    selectedTopics = topics,
                    customSlots = slots
                )
            } catch (_: Exception) {
                // Use defaults below.
            }
        }
        return CachedReminderConfig(
            remindersEnabled = true,
            wordsPerReminder = 3,
            morningEnabled = true,
            morningHour = 7,
            morningMinute = 30,
            noonEnabled = true,
            noonHour = 12,
            noonMinute = 15,
            eveningEnabled = true,
            eveningHour = 20,
            eveningMinute = 30,
            selectedTopics = DEFAULT_TOPICS.take(4),
            customSlots = slots
        )
    }

    fun pickRandomBatch(context: Context, count: Int): List<CachedWord> {
        val all = getWords(context)
        val selectedTopics = getReminderConfig(context).selectedTopics
        val pool = if (selectedTopics.isNotEmpty()) {
            val filtered = all.filter { it.topic in selectedTopics }
            if (filtered.isNotEmpty()) filtered else all
        } else {
            all
        }
        return pool.shuffled().take(count.coerceIn(1, pool.size))
    }

    fun clearOnSignOut(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_WORDS_JSON)
            .remove(KEY_WIDGET_INDEX)
            .apply()
    }
}
