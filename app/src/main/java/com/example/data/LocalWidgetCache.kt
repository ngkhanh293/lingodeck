package com.example.data

import android.content.Context
import com.example.model.DEFAULT_TOPICS
import com.example.model.STARTER_WORDS
import com.example.model.UserPreferences
import com.example.model.VocabWord
import org.json.JSONArray
import org.json.JSONObject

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
    private const val KEY_REMINDER_CONFIG = "cached_reminder_config"
    private const val KEY_CUSTOM_SLOTS = "custom_reminder_slots_json"
    private const val KEY_WIDGET_ROTATE_MINUTES = "widget_rotate_minutes"

    fun defaultSlots(): List<ReminderTimeSlot> = listOf(
        ReminderTimeSlot(id = 1, hour = 7, minute = 30, enabled = true),
        ReminderTimeSlot(id = 2, hour = 12, minute = 15, enabled = true),
        ReminderTimeSlot(id = 3, hour = 20, minute = 30, enabled = true)
    )

    fun saveWords(context: Context, words: List<VocabWord>, selectedTopics: List<String>) {
        val pool = if (selectedTopics.isNotEmpty()) {
            val filtered = words.filter { it.topic in selectedTopics }
            if (filtered.isNotEmpty()) filtered else words
        } else {
            words
        }

        val array = JSONArray()
        pool.forEach { w ->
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

    fun getWidgetWord(context: Context): Triple<CachedWord, Int, Int> {
        val words = getWords(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val index = prefs.getInt(KEY_WIDGET_INDEX, 0).let { idx ->
            ((idx % words.size) + words.size) % words.size
        }
        return Triple(words[index], index + 1, words.size)
    }

    fun advanceWidgetIndex(context: Context): Triple<CachedWord, Int, Int> {
        val words = getWords(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nextIndex = (prefs.getInt(KEY_WIDGET_INDEX, 0) + 1) % words.size
        prefs.edit().putInt(KEY_WIDGET_INDEX, nextIndex).apply()
        return Triple(words[nextIndex], nextIndex + 1, words.size)
    }

    fun previousWidgetIndex(context: Context): Triple<CachedWord, Int, Int> {
        val words = getWords(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val prevIndex = (prefs.getInt(KEY_WIDGET_INDEX, 0) - 1 + words.size) % words.size
        prefs.edit().putInt(KEY_WIDGET_INDEX, prevIndex).apply()
        return Triple(words[prevIndex], prevIndex + 1, words.size)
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
        val pool = getWords(context)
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
