package com.example.model

enum class PracticeMode(val labelVi: String) {
    READING("Đọc hiểu"),
    LISTENING("Nghe")
}

enum class PracticeLevel(val code: String, val labelVi: String) {
    A2("A2", "Cơ bản (A2)"),
    B1("B1", "Trung cấp (B1)"),
    B2("B2", "Khá (B2)")
}

enum class QuestionType {
    MCQ,
    TRUE_FALSE,
    MATCH_MAIN_IDEA;

    companion object {
        fun fromRaw(raw: String): QuestionType = when (raw.trim().uppercase()) {
            "TRUE_FALSE", "TRUE/FALSE", "TF" -> TRUE_FALSE
            "MATCH_MAIN_IDEA", "MATCH", "MATCHING" -> MATCH_MAIN_IDEA
            else -> MCQ
        }
    }
}

data class MatchPair(
    val left: String,
    val right: String
)

data class PracticeQuestion(
    val id: String,
    val type: QuestionType,
    val prompt: String,
    val options: List<String> = emptyList(),
    val correctAnswer: String = "",
    val matchPairs: List<MatchPair> = emptyList(),
    val explanationVi: String = ""
)

data class VocabNote(
    val word: String,
    val meaningVi: String
)

data class PracticeLesson(
    val id: String,
    val mode: PracticeMode,
    val topic: String,
    val level: String,
    val title: String,
    val content: String,
    val durationLabel: String = "",
    val vocabNotes: List<VocabNote> = emptyList(),
    val questions: List<PracticeQuestion> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
)
