package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.SrsUpdateResult
import com.example.model.AiWordDraft
import com.example.model.DEFAULT_TOPICS
import com.example.model.STARTER_WORDS
import com.example.model.UserPreferences
import com.example.model.VocabWord
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VocabRepository(
    private val db: FirebaseFirestore,
    private val boundUid: String = ""
) : VocabStore {

    constructor(context: Context, boundUid: String) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        boundUid
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Bạn cần đăng nhập Google trước khi truy cập dữ liệu.")
    }

    private fun wordsCollection(uid: String) =
        db.collection("users").document(uid).collection("words")

    private fun preferencesDoc(uid: String) =
        db.collection("users").document(uid).collection("settings").document("preferences")

    override fun observeWords(): Flow<List<VocabWord>> = observeWords(boundUid.ifBlank { requireUserId() })

    fun observeWords(uid: String): Flow<List<VocabWord>> = flow {
        val path = "users/$uid/words"
        emitAll(
            wordsCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VocabWord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: it.lastReviewedAtMillis }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    override fun observePreferences(): Flow<UserPreferences?> = observePreferences(boundUid.ifBlank { requireUserId() })

    fun observePreferences(uid: String): Flow<UserPreferences?> = flow {
        val path = "users/$uid/settings/preferences"
        emitAll(
            preferencesDoc(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        UserPreferences::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    override suspend fun addWord(
        word: String,
        phonetic: String,
        partOfSpeech: String,
        meaningVi: String,
        simpleDefinitionEn: String,
        exampleEn: String,
        exampleVi: String,
        synonyms: List<String>,
        memoryTipVi: String,
        topic: String
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/words"
        return try {
            val uid = requireUserId()
            val cleanWord = word.trim().take(120)
            val cleanMeaning = meaningVi.trim().take(500)
            val cleanTopic = topic.trim().ifEmpty { DEFAULT_TOPICS.first() }.take(60)
            require(cleanWord.isNotEmpty()) { "Từ tiếng Anh không được để trống." }
            require(cleanMeaning.isNotEmpty()) { "Nghĩa tiếng Việt không được để trống." }

            val docRef = wordsCollection(uid).document()
            docPath = docRef.path
            val payload = hashMapOf<String, Any>(
                "userId" to uid,
                "word" to cleanWord,
                "phonetic" to phonetic.trim().take(120),
                "partOfSpeech" to partOfSpeech.trim().take(60),
                "meaningVi" to cleanMeaning,
                "simpleDefinitionEn" to simpleDefinitionEn.trim().take(500),
                "exampleEn" to exampleEn.trim().take(500),
                "exampleVi" to exampleVi.trim().take(500),
                "synonyms" to synonyms.map { it.trim() }.filter { it.isNotEmpty() }.take(8),
                "memoryTipVi" to memoryTipVi.trim().take(500),
                "topic" to cleanTopic,
                "intervalDays" to 0,
                "easeFactor" to 2.5,
                "repetitions" to 0,
                "lapses" to 0,
                "nextReviewAtMillis" to System.currentTimeMillis(),
                "lastReviewedAtMillis" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updateWordContent(
        wordId: String,
        word: String,
        phonetic: String,
        partOfSpeech: String,
        meaningVi: String,
        simpleDefinitionEn: String,
        exampleEn: String,
        exampleVi: String,
        synonyms: List<String>,
        memoryTipVi: String,
        topic: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/words/$wordId"
        return try {
            val uid = requireUserId()
            require(wordId.isNotBlank()) { "Thiếu mã từ vựng." }
            val cleanWord = word.trim().take(120)
            val cleanMeaning = meaningVi.trim().take(500)
            val cleanTopic = topic.trim().ifEmpty { DEFAULT_TOPICS.first() }.take(60)
            require(cleanWord.isNotEmpty()) { "Từ tiếng Anh không được để trống." }
            require(cleanMeaning.isNotEmpty()) { "Nghĩa tiếng Việt không được để trống." }

            val docRef = wordsCollection(uid).document(wordId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "word" to cleanWord,
                    "phonetic" to phonetic.trim().take(120),
                    "partOfSpeech" to partOfSpeech.trim().take(60),
                    "meaningVi" to cleanMeaning,
                    "simpleDefinitionEn" to simpleDefinitionEn.trim().take(500),
                    "exampleEn" to exampleEn.trim().take(500),
                    "exampleVi" to exampleVi.trim().take(500),
                    "synonyms" to synonyms.map { it.trim() }.filter { it.isNotEmpty() }.take(8),
                    "memoryTipVi" to memoryTipVi.trim().take(500),
                    "topic" to cleanTopic,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun recordReview(wordId: String, srs: SrsUpdateResult): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/words/$wordId"
        return try {
            val uid = requireUserId()
            require(wordId.isNotBlank()) { "Thiếu mã từ vựng." }
            val docRef = wordsCollection(uid).document(wordId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "intervalDays" to srs.intervalDays,
                    "easeFactor" to srs.easeFactor,
                    "repetitions" to srs.repetitions,
                    "lapses" to srs.lapses,
                    "nextReviewAtMillis" to srs.nextReviewAtMillis,
                    "lastReviewedAtMillis" to srs.lastReviewedAtMillis,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteWord(wordId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/words/$wordId"
        return try {
            val uid = requireUserId()
            require(wordId.isNotBlank()) { "Thiếu mã từ vựng." }
            val docRef = wordsCollection(uid).document(wordId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun ensurePreferences(): Result<Unit> =
        ensurePreferences(boundUid.ifBlank { auth.currentUser?.uid ?: return Result.success(Unit) })

    suspend fun ensurePreferences(uid: String): Result<Unit> {
        val docRef = preferencesDoc(uid)
        return try {
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "selectedTopics" to DEFAULT_TOPICS.take(4),
                    "wordsPerReminder" to 3,
                    "remindersEnabled" to true,
                    "morningEnabled" to true,
                    "morningHour" to 7,
                    "morningMinute" to 30,
                    "noonEnabled" to true,
                    "noonHour" to 12,
                    "noonMinute" to 15,
                    "eveningEnabled" to true,
                    "eveningHour" to 20,
                    "eveningMinute" to 30,
                    "speechRate" to 0.95,
                    "streakCount" to 0,
                    "lastStudyDay" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    override suspend fun updatePreferences(prefs: UserPreferences): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/preferences"
        return try {
            val uid = requireUserId()
            val docRef = preferencesDoc(uid)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "selectedTopics" to prefs.selectedTopics.take(20),
                    "wordsPerReminder" to prefs.wordsPerReminder.coerceIn(1, 10),
                    "remindersEnabled" to prefs.remindersEnabled,
                    "morningEnabled" to prefs.morningEnabled,
                    "morningHour" to prefs.morningHour.coerceIn(0, 23),
                    "morningMinute" to prefs.morningMinute.coerceIn(0, 59),
                    "noonEnabled" to prefs.noonEnabled,
                    "noonHour" to prefs.noonHour.coerceIn(0, 23),
                    "noonMinute" to prefs.noonMinute.coerceIn(0, 59),
                    "eveningEnabled" to prefs.eveningEnabled,
                    "eveningHour" to prefs.eveningHour.coerceIn(0, 23),
                    "eveningMinute" to prefs.eveningMinute.coerceIn(0, 59),
                    "speechRate" to prefs.speechRate.coerceIn(0.5, 1.5),
                    "streakCount" to prefs.streakCount.coerceIn(0, 100_000),
                    "lastStudyDay" to prefs.lastStudyDay.take(20),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                docRef.update(
                    mapOf(
                        "selectedTopics" to prefs.selectedTopics.take(20),
                        "wordsPerReminder" to prefs.wordsPerReminder.coerceIn(1, 10),
                        "remindersEnabled" to prefs.remindersEnabled,
                        "morningEnabled" to prefs.morningEnabled,
                        "morningHour" to prefs.morningHour.coerceIn(0, 23),
                        "morningMinute" to prefs.morningMinute.coerceIn(0, 59),
                        "noonEnabled" to prefs.noonEnabled,
                        "noonHour" to prefs.noonHour.coerceIn(0, 23),
                        "noonMinute" to prefs.noonMinute.coerceIn(0, 59),
                        "eveningEnabled" to prefs.eveningEnabled,
                        "eveningHour" to prefs.eveningHour.coerceIn(0, 23),
                        "eveningMinute" to prefs.eveningMinute.coerceIn(0, 59),
                        "speechRate" to prefs.speechRate.coerceIn(0.5, 1.5),
                        "streakCount" to prefs.streakCount.coerceIn(0, 100_000),
                        "lastStudyDay" to prefs.lastStudyDay.take(20),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun seedStarterWords(existingWords: List<VocabWord>): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/words"
        return try {
            val uid = requireUserId()
            val existingSet = existingWords.map { it.word.trim().lowercase() }.toSet()
            val toInsert = STARTER_WORDS.filter { it.word.lowercase() !in existingSet }
            if (toInsert.isEmpty()) return Result.success(0)

            val batch = db.batch()
            val now = System.currentTimeMillis()
            toInsert.forEachIndexed { idx, item ->
                val ref = wordsCollection(uid).document()
                docPath = ref.path
                val payload = hashMapOf<String, Any>(
                    "userId" to uid,
                    "word" to item.word,
                    "phonetic" to item.phonetic,
                    "partOfSpeech" to item.partOfSpeech,
                    "meaningVi" to item.meaningVi,
                    "simpleDefinitionEn" to item.simpleDefinitionEn,
                    "exampleEn" to item.exampleEn,
                    "exampleVi" to item.exampleVi,
                    "synonyms" to item.synonyms,
                    "memoryTipVi" to item.memoryTipVi,
                    "topic" to item.topic,
                    "intervalDays" to 0,
                    "easeFactor" to 2.5,
                    "repetitions" to 0,
                    "lapses" to 0,
                    "nextReviewAtMillis" to (now - idx * 1000L),
                    "lastReviewedAtMillis" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(ref, payload)
            }
            batch.commit().await()
            Result.success(toInsert.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun addWordsBatch(drafts: List<AiWordDraft>): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/words"
        return try {
            val uid = requireUserId()
            val valid = drafts.filter { it.word.isNotBlank() && it.meaningVi.isNotBlank() }.take(20)
            if (valid.isEmpty()) return Result.success(0)

            val batch = db.batch()
            val now = System.currentTimeMillis()
            valid.forEachIndexed { idx, item ->
                val ref = wordsCollection(uid).document()
                docPath = ref.path
                val payload = hashMapOf<String, Any>(
                    "userId" to uid,
                    "word" to item.word.trim().take(120),
                    "phonetic" to item.phonetic.trim().take(120),
                    "partOfSpeech" to item.partOfSpeech.trim().take(60),
                    "meaningVi" to item.meaningVi.trim().take(500),
                    "simpleDefinitionEn" to item.simpleDefinitionEn.trim().take(500),
                    "exampleEn" to item.exampleEn.trim().take(500),
                    "exampleVi" to item.exampleVi.trim().take(500),
                    "synonyms" to item.synonyms.map { it.trim() }.filter { it.isNotEmpty() }.take(8),
                    "memoryTipVi" to item.memoryTipVi.trim().take(500),
                    "topic" to item.topicSafe(),
                    "intervalDays" to 0,
                    "easeFactor" to 2.5,
                    "repetitions" to 0,
                    "lapses" to 0,
                    "nextReviewAtMillis" to (now - idx * 1000L),
                    "lastReviewedAtMillis" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(ref, payload)
            }
            batch.commit().await()
            Result.success(valid.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun AiWordDraft.topicSafe(): String =
        suggestedTopic.trim().ifEmpty { DEFAULT_TOPICS.first() }.take(60)
}
