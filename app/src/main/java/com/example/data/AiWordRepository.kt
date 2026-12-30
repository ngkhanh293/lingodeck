package com.example.data

import android.util.Log
import com.example.model.AiWordDraft
import com.example.model.DEFAULT_TOPICS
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

private const val TAG = "AiWordRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

class AiWordRepository {

    private fun buildVocabSchema(topicChoices: List<String>) = Schema.obj(
        properties = mapOf(
            "word" to Schema.string(description = "Clean English vocabulary word or short phrase in lowercase unless proper noun"),
            "phonetic" to Schema.string(description = "Accurate IPA transcription enclosed in slashes, e.g. /rɪˈzɪl.jənt/"),
            "partOfSpeech" to Schema.string(description = "Short part of speech: noun, verb, adj, adv, phrase, or idiom"),
            "meaningVi" to Schema.string(description = "Clear, concise Vietnamese meaning (natural for Vietnamese learners)"),
            "simpleDefinitionEn" to Schema.string(description = "Simple learner-friendly English definition in one short sentence"),
            "exampleEn" to Schema.string(description = "One natural, everyday English example sentence using the word"),
            "exampleVi" to Schema.string(description = "Natural Vietnamese translation of the example sentence"),
            "synonyms" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 common English synonyms or related phrases"
            ),
            "memoryTipVi" to Schema.string(description = "One short, practical Vietnamese memory trick or usage note"),
            "suggestedTopic" to Schema.enumeration(
                values = topicChoices,
                description = "Best matching vocabulary topic from the user's allowed topic list"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel, topicChoices: List<String>) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = buildVocabSchema(topicChoices)
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun primaryModelFor(topicChoices: List<String>): GenerativeModel =
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; use LOW safely.
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, topicChoices)
        )

    private fun fallbackModelFor(topicChoices: List<String>): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, topicChoices)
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

    private suspend fun <T> runWithFallback(
        topicChoices: List<String>,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModelFor(topicChoices)) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModelFor(topicChoices)) }
    }

    private fun buildBatchConfig(level: ThinkingLevel, topicChoices: List<String>) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = Schema.obj(
            properties = mapOf(
                "words" to Schema.array(
                    items = buildVocabSchema(topicChoices),
                    description = "List of vocabulary cards extracted from the user's input text"
                )
            )
        )
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun primaryBatchModelFor(topicChoices: List<String>): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildBatchConfig(ThinkingLevel.LOW, topicChoices)
        )

    private fun fallbackBatchModelFor(topicChoices: List<String>): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildBatchConfig(ThinkingLevel.MINIMAL, topicChoices)
        )

    private fun parseDraft(obj: JSONObject, fallbackWord: String, fallbackMeaning: String, fallbackTopic: String, topicChoices: List<String>): AiWordDraft {
        val synonymsArray = obj.optJSONArray("synonyms")
        val synonyms = buildList {
            if (synonymsArray != null) {
                for (i in 0 until minOf(synonymsArray.length(), 6)) {
                    val item = synonymsArray.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        }
        val suggestedTopicRaw = obj.optString("suggestedTopic").trim()
        val resolvedTopic = when {
            suggestedTopicRaw in topicChoices -> suggestedTopicRaw
            fallbackTopic in topicChoices -> fallbackTopic
            else -> topicChoices.first()
        }
        return AiWordDraft(
            word = obj.optString("word").trim().ifEmpty { fallbackWord }.take(120),
            phonetic = obj.optString("phonetic").trim().take(120),
            partOfSpeech = obj.optString("partOfSpeech").trim().take(60),
            meaningVi = obj.optString("meaningVi").trim().ifEmpty { fallbackMeaning }.take(500),
            simpleDefinitionEn = obj.optString("simpleDefinitionEn").trim().take(500),
            exampleEn = obj.optString("exampleEn").trim().take(500),
            exampleVi = obj.optString("exampleVi").trim().take(500),
            synonyms = synonyms,
            memoryTipVi = obj.optString("memoryTipVi").trim().take(500),
            suggestedTopic = resolvedTopic
        )
    }

    suspend fun enrichWordsBatch(
        rawText: String,
        availableTopics: List<String> = DEFAULT_TOPICS,
        lockedTopic: String? = null
    ): Result<List<AiWordDraft>> {
        val cleanInput = rawText.trim()
        if (cleanInput.isEmpty()) {
            return Result.failure(IllegalArgumentException("Vui lòng dán hoặc nhập ít nhất 1 từ vựng."))
        }

        val topicChoices = (availableTopics + DEFAULT_TOPICS + listOfNotNull(lockedTopic))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(25)

        val prompt = buildString {
            appendLine("Bạn là gia sư tiếng Anh cho người Việt theo phong cách tối giản, dễ nhớ.")
            appendLine("Hãy bóc tách TẤT CẢ các từ/cụm từ vựng tiếng Anh (hoặc tiếng Việt cần dịch sang tiếng Anh) từ đoạn văn bản tự do dưới đây (có thể cách nhau bằng xuống dòng, dấu phẩy, số thứ tự, hoặc kèm nghĩa lộn xộn). Bỏ qua từ trùng lặp, tối đa 20 từ.")
            appendLine("Danh sách chủ đề hiện có: ${topicChoices.joinToString(", ")}.")
            if (!lockedTopic.isNullOrBlank()) {
                appendLine("BẮT BUỘC đặt suggestedTopic = \"$lockedTopic\" cho TẤT CẢ các từ.")
            } else {
                appendLine("Với mỗi từ, tự phân tích nghĩa để chọn 1 chủ đề phù hợp nhất trong danh sách trên cho suggestedTopic.")
            }
            appendLine("Mỗi thẻ cần: phiên âm IPA Anh-Mỹ, loại từ ngắn gọn (noun/verb/adj/adv/phrase/idiom), nghĩa tiếng Việt ngắn gọn, định nghĩa tiếng Anh 1 câu, 1 ví dụ Anh-Việt sát đời sống, 2-4 từ đồng nghĩa, mẹo nhớ 1 câu.")
            appendLine("--- ĐẦU VÀO ---")
            appendLine(cleanInput.take(4000))
        }

        return try {
            val jsonText = try {
                withTimeout(45_000L) {
                    val buffer = StringBuilder()
                    primaryBatchModelFor(topicChoices).generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Batch primary timed out; falling back", e)
                withTimeout(55_000L) {
                    val buffer = StringBuilder()
                    fallbackBatchModelFor(topicChoices).generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) throw e
                Log.w(TAG, "Batch primary failed transiently; falling back", e)
                withTimeout(55_000L) {
                    val buffer = StringBuilder()
                    fallbackBatchModelFor(topicChoices).generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
            }

            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI chưa trả về nội dung. Vui lòng thử lại."))
            }

            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("words")
                ?: return Result.failure(IllegalStateException("Không đọc được danh sách từ từ AI."))

            val drafts = buildList {
                for (i in 0 until minOf(arr.length(), 20)) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val parsed = parseDraft(
                        obj = obj,
                        fallbackWord = "",
                        fallbackMeaning = "",
                        fallbackTopic = lockedTopic ?: topicChoices.first(),
                        topicChoices = topicChoices
                    )
                    if (parsed.word.isNotBlank() && parsed.meaningVi.isNotBlank()) {
                        add(
                            if (!lockedTopic.isNullOrBlank()) parsed.copy(suggestedTopic = lockedTopic)
                            else parsed
                        )
                    }
                }
            }

            if (drafts.isEmpty()) {
                Result.failure(IllegalStateException("Không tìm thấy từ vựng nào trong nội dung bạn nhập."))
            } else {
                Result.success(drafts)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI batch enrichment timed out", e)
            Result.failure(Exception("AI phản hồi chậm do danh sách dài. Thử chia nhỏ 5–10 từ nhé."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI batch enrichment failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Không thể gọi AI lúc này."))
        }
    }

    suspend fun enrichWord(
        wordInput: String,
        meaningHint: String = "",
        preferredTopic: String = "",
        availableTopics: List<String> = DEFAULT_TOPICS,
        lockedTopic: String? = null
    ): Result<AiWordDraft> {
        val cleanWord = wordInput.trim()
        val cleanHint = meaningHint.trim()
        if (cleanWord.isEmpty() && cleanHint.isEmpty()) {
            return Result.failure(IllegalArgumentException("Vui lòng nhập từ tiếng Anh hoặc nghĩa tiếng Việt."))
        }

        val topicChoices = (availableTopics + DEFAULT_TOPICS)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(25)

        val prompt = buildString {
            appendLine("Bạn là gia sư tiếng Anh cho người Việt theo phong cách tối giản, dễ nhớ.")
            if (cleanWord.isNotEmpty() && cleanHint.isNotEmpty()) {
                appendLine("Hãy tạo thẻ từ vựng hoàn chỉnh cho từ/cụm: \"$cleanWord\" với gợi ý nghĩa: \"$cleanHint\".")
            } else if (cleanWord.isNotEmpty()) {
                appendLine("Hãy tạo thẻ từ vựng hoàn chỉnh cho từ/cụm tiếng Anh (hoặc nếu người dùng nhập tiếng Việt thì chọn từ tiếng Anh tự nhiên phổ biến nhất): \"$cleanWord\".")
            } else {
                appendLine("Hãy chọn một từ tiếng Anh tự nhiên, thông dụng phù hợp với nghĩa tiếng Việt: \"$cleanHint\" và tạo thẻ từ vựng hoàn chỉnh.")
            }
            appendLine("Danh sách chủ đề hiện có của người dùng: ${topicChoices.joinToString(", ")}.")
            appendLine("Hãy tự phân tích nghĩa và ngữ cảnh của từ để chọn 1 chủ đề phù hợp nhất trong danh sách trên cho trường suggestedTopic.")
            if (preferredTopic.isNotBlank() && preferredTopic in topicChoices) {
                appendLine("Lưu ý: người dùng đang mở chủ đề \"$preferredTopic\", nhưng nếu từ khớp rõ ràng hơn với chủ đề khác trong danh sách thì ưu tiên chủ đề khớp nghĩa nhất.")
            }
            appendLine("Yêu cầu: phiên âm IPA chính xác theo Anh-Mỹ, nghĩa tiếng Việt ngắn gọn dễ hiểu, câu ví dụ đơn giản sát đời sống, 2-4 từ đồng nghĩa ngắn gọn, mẹo nhớ hoặc lưu ý dùng từ ngắn gọn (1 câu).")
        }

        return try {
            val jsonText = runWithFallback(topicChoices) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI chưa trả về nội dung. Vui lòng thử lại."))
            }

            val obj = JSONObject(jsonText)
            val draft = parseDraft(
                obj = obj,
                fallbackWord = cleanWord,
                fallbackMeaning = cleanHint,
                fallbackTopic = lockedTopic ?: preferredTopic,
                topicChoices = topicChoices
            ).let { parsed ->
                if (!lockedTopic.isNullOrBlank()) parsed.copy(suggestedTopic = lockedTopic) else parsed
            }
            Result.success(draft)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI word enrichment timed out after fallback", e)
            Result.failure(Exception("AI phản hồi hơi chậm. Vui lòng thử lại sau giây lát."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI word enrichment failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Không thể gọi AI lúc này."))
        }
    }
}
