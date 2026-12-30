package com.example.data

import com.example.domain.SrsUpdateResult
import com.example.model.AiWordDraft
import com.example.model.UserPreferences
import com.example.model.VocabWord
import kotlinx.coroutines.flow.Flow

interface VocabStore {
    fun observeWords(): Flow<List<VocabWord>>
    fun observePreferences(): Flow<UserPreferences?>
    suspend fun addWord(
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
    ): Result<String>

    suspend fun updateWordContent(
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
    ): Result<Unit>

    suspend fun recordReview(wordId: String, srs: SrsUpdateResult): Result<Unit>
    suspend fun deleteWord(wordId: String): Result<Unit>
    suspend fun ensurePreferences(): Result<Unit>
    suspend fun updatePreferences(prefs: UserPreferences): Result<Unit>
    suspend fun seedStarterWords(existingWords: List<VocabWord>): Result<Int>
    suspend fun addWordsBatch(drafts: List<AiWordDraft>): Result<Int>
}
