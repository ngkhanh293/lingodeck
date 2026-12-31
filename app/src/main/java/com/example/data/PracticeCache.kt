package com.example.data

import android.content.Context
import com.example.model.MatchPair
import com.example.model.PracticeLesson
import com.example.model.PracticeMode
import com.example.model.PracticeQuestion
import com.example.model.QuestionType
import com.example.model.VocabNote
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object PracticeCache {
    private const val FILE_NAME = "practice_lessons_cache.json"
    private const val MAX_ITEMS = 12

    fun loadLessons(context: Context): List<PracticeLesson> {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText()
            parseLessonsJson(raw)
        }.getOrDefault(emptyList())
    }

    fun saveLesson(context: Context, lesson: PracticeLesson): List<PracticeLesson> {
        val existing = loadLessons(context)
            .filterNot { it.id == lesson.id }
        val updated = (listOf(lesson) + existing).take(MAX_ITEMS)
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        runCatching {
            file.writeText(serializeLessonsJson(updated))
        }
        return updated
    }

    fun deleteLesson(context: Context, lessonId: String): List<PracticeLesson> {
        val updated = loadLessons(context).filterNot { it.id == lessonId }
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        runCatching {
            file.writeText(serializeLessonsJson(updated))
        }
        return updated
    }

    internal fun serializeLessonsJson(lessons: List<PracticeLesson>): String {
        val arr = JSONArray()
        lessons.forEach { lesson ->
            val obj = JSONObject().apply {
                put("id", lesson.id)
                put("mode", lesson.mode.name)
                put("topic", lesson.topic)
                put("level", lesson.level)
                put("title", lesson.title)
                put("content", lesson.content)
                put("durationLabel", lesson.durationLabel)
                put("createdAtMillis", lesson.createdAtMillis)
                put("vocabNotes", JSONArray().apply {
                    lesson.vocabNotes.forEach { note ->
                        put(JSONObject().apply {
                            put("word", note.word)
                            put("meaningVi", note.meaningVi)
                        })
                    }
                })
                put("questions", JSONArray().apply {
                    lesson.questions.forEach { q ->
                        put(JSONObject().apply {
                            put("id", q.id)
                            put("type", q.type.name)
                            put("prompt", q.prompt)
                            put("options", JSONArray(q.options))
                            put("correctAnswer", q.correctAnswer)
                            put("explanationVi", q.explanationVi)
                            put("matchPairs", JSONArray().apply {
                                q.matchPairs.forEach { pair ->
                                    put(JSONObject().apply {
                                        put("left", pair.left)
                                        put("right", pair.right)
                                    })
                                }
                            })
                        })
                    }
                })
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun parseLessonsJson(raw: String): List<PracticeLesson> {
        if (raw.isBlank()) return emptyList()
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mode = runCatching {
                    PracticeMode.valueOf(obj.optString("mode", PracticeMode.READING.name))
                }.getOrDefault(PracticeMode.READING)

                val vocabNotes = buildList {
                    val notesArr = obj.optJSONArray("vocabNotes")
                    if (notesArr != null) {
                        for (j in 0 until notesArr.length()) {
                            val n = notesArr.optJSONObject(j) ?: continue
                            val word = n.optString("word").trim()
                            val meaningVi = n.optString("meaningVi").trim()
                            if (word.isNotEmpty() && meaningVi.isNotEmpty()) {
                                add(VocabNote(word = word, meaningVi = meaningVi))
                            }
                        }
                    }
                }

                val questions = buildList {
                    val qArr = obj.optJSONArray("questions")
                    if (qArr != null) {
                        for (j in 0 until qArr.length()) {
                            val q = qArr.optJSONObject(j) ?: continue
                            val options = buildList {
                                val optArr = q.optJSONArray("options")
                                if (optArr != null) {
                                    for (k in 0 until optArr.length()) {
                                        val s = optArr.optString(k).trim()
                                        if (s.isNotEmpty()) add(s)
                                    }
                                }
                            }
                            val pairs = buildList {
                                val pArr = q.optJSONArray("matchPairs")
                                if (pArr != null) {
                                    for (k in 0 until pArr.length()) {
                                        val p = pArr.optJSONObject(k) ?: continue
                                        val left = p.optString("left").trim()
                                        val right = p.optString("right").trim()
                                        if (left.isNotEmpty() && right.isNotEmpty()) {
                                            add(MatchPair(left = left, right = right))
                                        }
                                    }
                                }
                            }
                            add(
                                PracticeQuestion(
                                    id = q.optString("id").ifBlank { "q_${j + 1}" },
                                    type = QuestionType.fromRaw(q.optString("type")),
                                    prompt = q.optString("prompt").trim(),
                                    options = options,
                                    correctAnswer = q.optString("correctAnswer").trim(),
                                    matchPairs = pairs,
                                    explanationVi = q.optString("explanationVi").trim()
                                )
                            )
                        }
                    }
                }

                add(
                    PracticeLesson(
                        id = obj.optString("id").ifBlank { "lesson_$i" },
                        mode = mode,
                        topic = obj.optString("topic"),
                        level = obj.optString("level", "B1"),
                        title = obj.optString("title"),
                        content = obj.optString("content"),
                        durationLabel = obj.optString("durationLabel"),
                        vocabNotes = vocabNotes,
                        questions = questions,
                        createdAtMillis = obj.optLong("createdAtMillis", 0L)
                    )
                )
            }
        }
    }
}
