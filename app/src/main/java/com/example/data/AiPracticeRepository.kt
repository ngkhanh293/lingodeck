package com.example.data

import android.util.Log
import com.example.model.MatchPair
import com.example.model.PracticeLesson
import com.example.model.PracticeLevel
import com.example.model.PracticeMode
import com.example.model.PracticeQuestion
import com.example.model.QuestionType
import com.example.model.VocabNote
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "AiPracticeRepository"
private const val PRIMARY_TIMEOUT_MS = 35_000L
private const val FALLBACK_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiPracticeRepository {

    private fun buildLessonSchema() = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short engaging English title for the lesson"),
            "content" to Schema.string(description = "The English reading passage (paragraphs separated by blank lines) or spoken listening script"),
            "durationLabel" to Schema.string(description = "Estimated reading/listening duration, e.g. '~2 phút đọc' or '~1 phút nghe'"),
            "vocabNotes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "word" to Schema.string(description = "Useful English word or phrase from the passage"),
                        "meaningVi" to Schema.string(description = "Concise Vietnamese meaning")
                    )
                ),
                description = "3 to 5 useful vocabulary items from the passage"
            ),
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "type" to Schema.enumeration(
                            values = listOf("MCQ", "TRUE_FALSE", "MATCH_MAIN_IDEA"),
                            description = "Question type"
                        ),
                        "prompt" to Schema.string(description = "Clear question text in English"),
                        "options" to Schema.array(
                            items = Schema.string(),
                            description = "For MCQ: 4 concise options (without A./B. prefixes). For TRUE_FALSE: ['True', 'False']. For MATCH_MAIN_IDEA: empty array."
                        ),
                        "correctAnswer" to Schema.string(description = "For MCQ: exact text matching one option. For TRUE_FALSE: 'True' or 'False'. For MATCH_MAIN_IDEA: empty string."),
                        "matchPairs" to Schema.array(
                            items = Schema.obj(
                                properties = mapOf(
                                    "left" to Schema.string(description = "Paragraph label, e.g. 'Paragraph 1'"),
                                    "right" to Schema.string(description = "Short main idea for that paragraph (5-10 words)")
                                )
                            ),
                            description = "Only for MATCH_MAIN_IDEA: 3 pairs mapping paragraphs to main ideas. Empty for other types."
                        ),
                        "explanationVi" to Schema.string(description = "Short, clear Vietnamese explanation of the correct answer")
                    )
                ),
                description = "Comprehension questions"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = buildLessonSchema()
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun primaryModel(): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )

    private fun fallbackModel(): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun generateJsonWithFallback(prompt: String): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                val buffer = StringBuilder()
                primaryModel().generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary practice model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary practice model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            val buffer = StringBuilder()
            fallbackModel().generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
    }

    suspend fun generateReadingLesson(
        topic: String,
        level: PracticeLevel
    ): Result<PracticeLesson> {
        val cleanTopic = topic.trim().ifEmpty { "Hằng ngày" }
        val prompt = buildString {
            appendLine("Bạn là giáo viên tiếng Anh cho người Việt.")
            appendLine("Hãy tạo 1 bài ĐỌC HIỂU tiếng Anh ngắn, tự nhiên về chủ đề: \"$cleanTopic\", trình độ CEFR ${level.code}.")
            appendLine("Yêu cầu bài đọc (content):")
            appendLine("- Chia thành đúng 3 đoạn ngắn (cách nhau bởi \\n\\n), tổng cộng khoảng 150-200 từ.")
            appendLine("- Nội dung thú vị, thực tế, dễ hiểu với người Việt.")
            appendLine("Yêu cầu câu hỏi (questions): TẠO ĐÚNG 5 câu hỏi kết hợp đủ 3 dạng:")
            appendLine("- 2 câu type = \"MCQ\" (trắc nghiệm 4 lựa chọn ngắn gọn, không ghi A./B./C./D., correctAnswer khớp CHÍNH XÁC 1 option).")
            appendLine("- 2 câu type = \"TRUE_FALSE\" (options = [\"True\", \"False\"], correctAnswer là \"True\" hoặc \"False\").")
            appendLine("- 1 câu type = \"MATCH_MAIN_IDEA\" (nối ý chính cho đúng 3 đoạn: matchPairs gồm 3 cặp left=\"Paragraph 1\"/\"Paragraph 2\"/\"Paragraph 3\" và right là ý chính ngắn gọn 5-10 từ; options=[], correctAnswer=\"\").")
            appendLine("Mỗi câu hỏi kèm explanationVi ngắn gọn bằng tiếng Việt (1 câu).")
            appendLine("vocabNotes: 3-5 từ/cụm hữu ích trích từ bài đọc kèm nghĩa tiếng Việt ngắn gọn.")
            appendLine("durationLabel: \"~2 phút đọc\".")
        }

        return executeAndParse(
            prompt = prompt,
            mode = PracticeMode.READING,
            topic = cleanTopic,
            level = level.code,
            defaultDuration = "~2 phút đọc"
        )
    }

    suspend fun generateListeningLesson(
        topic: String,
        level: PracticeLevel
    ): Result<PracticeLesson> {
        val cleanTopic = topic.trim().ifEmpty { "Hằng ngày" }
        val prompt = buildString {
            appendLine("Bạn là giáo viên tiếng Anh cho người Việt.")
            appendLine("Hãy tạo 1 bài NGHE tiếng Anh ngắn dài khoảng 1 phút khi đọc tự nhiên, về chủ đề: \"$cleanTopic\", trình độ CEFR ${level.code}.")
            appendLine("Yêu cầu kịch bản nghe (content):")
            appendLine("- Viết dạng lời kể hoặc chia sẻ đời thường bằng tiếng Anh tự nhiên (1 người nói, không ghi tên nhân vật hay chỉ dẫn sân khấu).")
            appendLine("- Độ dài khoảng 125-150 từ (khi đọc giọng chuẩn sẽ vừa đúng ~55-65 giây).")
            appendLine("- Câu văn rõ ràng, ngắt câu hợp lý để máy đọc dễ nghe.")
            appendLine("Yêu cầu câu hỏi (questions): TẠO ĐÚNG 4 câu hỏi:")
            appendLine("- 2 câu type = \"MCQ\" (4 lựa chọn ngắn gọn, không ghi A./B./C./D., correctAnswer khớp CHÍNH XÁC 1 option).")
            appendLine("- 2 câu type = \"TRUE_FALSE\" (options = [\"True\", \"False\"], correctAnswer là \"True\" hoặc \"False\").")
            appendLine("Mỗi câu hỏi kèm explanationVi ngắn gọn bằng tiếng Việt (1 câu).")
            appendLine("vocabNotes: 3-5 từ/cụm hữu ích trong bài nghe kèm nghĩa tiếng Việt.")
            appendLine("durationLabel: \"~1 phút nghe\".")
        }

        return executeAndParse(
            prompt = prompt,
            mode = PracticeMode.LISTENING,
            topic = cleanTopic,
            level = level.code,
            defaultDuration = "~1 phút nghe"
        )
    }

    private suspend fun executeAndParse(
        prompt: String,
        mode: PracticeMode,
        topic: String,
        level: String,
        defaultDuration: String
    ): Result<PracticeLesson> {
        return try {
            val jsonText = generateJsonWithFallback(prompt)
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI chưa trả về nội dung. Vui lòng thử lại."))
            }
            val lesson = parseLessonJson(jsonText, mode, topic, level, defaultDuration)
            if (lesson.content.isBlank() || lesson.questions.isEmpty()) {
                Result.failure(IllegalStateException("Nội dung AI trả về chưa đầy đủ. Vui lòng thử lại."))
            } else {
                Result.success(lesson)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Practice generation timed out", e)
            Result.failure(Exception("AI phản hồi chậm. Thử lại sau giây lát nhé."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "AI quota exceeded", e)
            Result.failure(Exception("Gói AI free tạm chạm giới hạn phút này. Đợi chút rồi thử lại hoặc mở lại bài đã lưu nhé."))
        } catch (e: Exception) {
            Log.e(TAG, "Practice generation failed", e)
            val msg = e.localizedMessage.orEmpty()
            val friendly = if ("429" in msg || "quota" in msg.lowercase() || "resource_exhausted" in msg.lowercase()) {
                "Gói AI free tạm quá tải. Đợi khoảng 30–60 giây rồi thử lại nhé."
            } else {
                msg.ifBlank { "Không thể tạo bài lúc này." }
            }
            Result.failure(Exception(friendly))
        }
    }

    internal fun parseLessonJson(
        jsonText: String,
        mode: PracticeMode,
        topic: String,
        level: String,
        defaultDuration: String
    ): PracticeLesson {
        val obj = JSONObject(jsonText)
        val vocabNotes = buildList {
            val notesArr = obj.optJSONArray("vocabNotes")
            if (notesArr != null) {
                for (i in 0 until minOf(notesArr.length(), 6)) {
                    val n = notesArr.optJSONObject(i) ?: continue
                    val word = n.optString("word").trim()
                    val meaning = n.optString("meaningVi").trim()
                    if (word.isNotEmpty() && meaning.isNotEmpty()) {
                        add(VocabNote(word = word, meaningVi = meaning))
                    }
                }
            }
        }

        val questions = buildList {
            val qArr = obj.optJSONArray("questions")
            if (qArr != null) {
                for (i in 0 until minOf(qArr.length(), 8)) {
                    val q = qArr.optJSONObject(i) ?: continue
                    val type = QuestionType.fromRaw(q.optString("type"))
                    val prompt = q.optString("prompt").trim()
                    if (prompt.isEmpty()) continue

                    val options = buildList {
                        val optArr = q.optJSONArray("options")
                        if (optArr != null) {
                            for (j in 0 until optArr.length()) {
                                val opt = optArr.optString(j).trim()
                                if (opt.isNotEmpty()) add(opt)
                            }
                        }
                    }.let { raw ->
                        if (type == QuestionType.TRUE_FALSE && raw.isEmpty()) listOf("True", "False") else raw
                    }

                    val matchPairs = buildList {
                        val pArr = q.optJSONArray("matchPairs")
                        if (pArr != null) {
                            for (j in 0 until pArr.length()) {
                                val p = pArr.optJSONObject(j) ?: continue
                                val left = p.optString("left").trim()
                                val right = p.optString("right").trim()
                                if (left.isNotEmpty() && right.isNotEmpty()) {
                                    add(MatchPair(left = left, right = right))
                                }
                            }
                        }
                    }

                    val correctAnswer = q.optString("correctAnswer").trim()
                    val explanationVi = q.optString("explanationVi").trim()

                    // Skip malformed matching question without pairs
                    if (type == QuestionType.MATCH_MAIN_IDEA && matchPairs.isEmpty()) continue

                    add(
                        PracticeQuestion(
                            id = "q_${i + 1}",
                            type = type,
                            prompt = prompt,
                            options = options,
                            correctAnswer = correctAnswer,
                            matchPairs = matchPairs,
                            explanationVi = explanationVi
                        )
                    )
                }
            }
        }

        return PracticeLesson(
            id = UUID.randomUUID().toString(),
            mode = mode,
            topic = topic,
            level = level,
            title = obj.optString("title").trim().ifEmpty {
                if (mode == PracticeMode.READING) "Reading: $topic" else "Listening: $topic"
            },
            content = obj.optString("content").trim(),
            durationLabel = obj.optString("durationLabel").trim().ifEmpty { defaultDuration },
            vocabNotes = vocabNotes,
            questions = questions,
            createdAtMillis = System.currentTimeMillis()
        )
    }
}
