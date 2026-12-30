package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class VocabWord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val word: String = "",
    val phonetic: String = "",
    val partOfSpeech: String = "",
    val meaningVi: String = "",
    val simpleDefinitionEn: String = "",
    val exampleEn: String = "",
    val exampleVi: String = "",
    val synonyms: List<String> = emptyList(),
    val memoryTipVi: String = "",
    val topic: String = DEFAULT_TOPICS.first(),
    val intervalDays: Int = 0,
    val easeFactor: Double = 2.5,
    val repetitions: Int = 0,
    val lapses: Int = 0,
    val nextReviewAtMillis: Long = 0L,
    val lastReviewedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "preferences",
    val userId: String = "",
    val selectedTopics: List<String> = DEFAULT_TOPICS.take(3),
    val wordsPerReminder: Int = 3,
    val remindersEnabled: Boolean = true,
    val morningEnabled: Boolean = true,
    val morningHour: Int = 7,
    val morningMinute: Int = 30,
    val noonEnabled: Boolean = true,
    val noonHour: Int = 12,
    val noonMinute: Int = 15,
    val eveningEnabled: Boolean = true,
    val eveningHour: Int = 20,
    val eveningMinute: Int = 30,
    val speechRate: Double = 0.95,
    val streakCount: Int = 0,
    val lastStudyDay: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class AiWordDraft(
    val word: String,
    val phonetic: String,
    val partOfSpeech: String,
    val meaningVi: String,
    val simpleDefinitionEn: String,
    val exampleEn: String,
    val exampleVi: String,
    val synonyms: List<String>,
    val memoryTipVi: String,
    val suggestedTopic: String
)

enum class ReviewRating(val labelVi: String) {
    AGAIN("Lại"),
    HARD("Khó"),
    GOOD("Tốt"),
    EASY("Dễ")
}

val DEFAULT_TOPICS = listOf(
    "Hằng ngày",
    "Công việc",
    "Du lịch",
    "Cảm xúc",
    "Công nghệ",
    "Ẩm thực"
)

data class StarterWordTemplate(
    val word: String,
    val phonetic: String,
    val partOfSpeech: String,
    val meaningVi: String,
    val simpleDefinitionEn: String,
    val exampleEn: String,
    val exampleVi: String,
    val synonyms: List<String>,
    val memoryTipVi: String,
    val topic: String
)

val STARTER_WORDS = listOf(
    StarterWordTemplate(
        word = "serendipity",
        phonetic = "/ˌser.ənˈdɪp.ə.ti/",
        partOfSpeech = "noun",
        meaningVi = "sự tình cờ may mắn",
        simpleDefinitionEn = "Finding something good or useful by chance.",
        exampleEn = "Finding that quiet café was pure serendipity.",
        exampleVi = "Tìm thấy quán cà phê yên tĩnh đó thật là một sự tình cờ may mắn.",
        synonyms = listOf("chance", "fortune", "luck"),
        memoryTipVi = "Gợi nhớ cảm giác êm dịu bất ngờ khi gặp điều tốt đẹp không lên kế hoạch.",
        topic = "Hằng ngày"
    ),
    StarterWordTemplate(
        word = "resilient",
        phonetic = "/rɪˈzɪl.jənt/",
        partOfSpeech = "adj",
        meaningVi = "kiên cường, dễ phục hồi",
        simpleDefinitionEn = "Able to recover quickly from difficulties.",
        exampleEn = "She stays resilient even after tough setbacks.",
        exampleVi = "Cô ấy vẫn luôn kiên cường ngay cả sau những trở ngại khó khăn.",
        synonyms = listOf("strong", "adaptable", "tough"),
        memoryTipVi = "Liên tưởng đến lò xo bật lại vị trí cũ dù bị nén mạnh.",
        topic = "Cảm xúc"
    ),
    StarterWordTemplate(
        word = "concise",
        phonetic = "/kənˈsaɪs/",
        partOfSpeech = "adj",
        meaningVi = "ngắn gọn, súc tích",
        simpleDefinitionEn = "Giving clear information using only a few words.",
        exampleEn = "Keep your email concise so everyone reads it.",
        exampleVi = "Hãy viết email ngắn gọn để mọi người đều đọc hết.",
        synonyms = listOf("brief", "short", "succinct"),
        memoryTipVi = "Cắt gọn (cise) phần thừa để câu văn sắc nét.",
        topic = "Công việc"
    ),
    StarterWordTemplate(
        word = "itinerary",
        phonetic = "/aɪˈtɪn.ə.rer.i/",
        partOfSpeech = "noun",
        meaningVi = "lịch trình chuyến đi",
        simpleDefinitionEn = "A detailed plan of places to visit on a trip.",
        exampleEn = "We printed our itinerary for the Da Nang trip.",
        exampleVi = "Chúng tôi đã in lịch trình cho chuyến đi Đà Nẵng.",
        synonyms = listOf("schedule", "plan", "route"),
        memoryTipVi = "Đi du lịch luôn cần ghi chú từng chặng (itinerary).",
        topic = "Du lịch"
    ),
    StarterWordTemplate(
        word = "seamless",
        phonetic = "/ˈsiːm.ləs/",
        partOfSpeech = "adj",
        meaningVi = "liền mạch, mượt mà",
        simpleDefinitionEn = "Happening smoothly without breaks or problems.",
        exampleEn = "The app offers a seamless sync across devices.",
        exampleVi = "Ứng dụng mang lại trải nghiệm đồng bộ liền mạch giữa các thiết bị.",
        synonyms = listOf("smooth", "effortless", "fluid"),
        memoryTipVi = "Seam (đường nối) + less (không có) = không thấy đường nối, cực mượt.",
        topic = "Công nghệ"
    ),
    StarterWordTemplate(
        word = "savory",
        phonetic = "/ˈseɪ.vər.i/",
        partOfSpeech = "adj",
        meaningVi = "đậm đà, thơm ngon (món mặn)",
        simpleDefinitionEn = "Having a pleasant salty or spicy taste, not sweet.",
        exampleEn = "I prefer a savory breakfast like noodle soup.",
        exampleVi = "Mình thích bữa sáng đậm đà vị mặn như phở hơn.",
        synonyms = listOf("flavorful", "tasty", "spicy"),
        memoryTipVi = "Trái ngược với sweet (ngọt), savory dùng cho món mặn đậm vị.",
        topic = "Ẩm thực"
    ),
    StarterWordTemplate(
        word = "mindful",
        phonetic = "/ˈmaɪnd.fəl/",
        partOfSpeech = "adj",
        meaningVi = "chánh niệm, để tâm",
        simpleDefinitionEn = "Paying calm attention to the present moment.",
        exampleEn = "Try to be mindful while drinking your morning tea.",
        exampleVi = "Hãy thử tập trung trọn vẹn khi uống tách trà buổi sáng.",
        synonyms = listOf("aware", "attentive", "conscious"),
        memoryTipVi = "Mind (tâm trí) + ful (đầy) = tâm trí hiện diện đầy đủ.",
        topic = "Hằng ngày"
    ),
    StarterWordTemplate(
        word = "prioritize",
        phonetic = "/praɪˈɔːr.ə.taɪz/",
        partOfSpeech = "verb",
        meaningVi = "ưu tiên sắp xếp",
        simpleDefinitionEn = "To decide which tasks are most important first.",
        exampleEn = "Let us prioritize the key features for launch.",
        exampleVi = "Hãy ưu tiên các tính năng quan trọng nhất trước khi ra mắt.",
        synonyms = listOf("rank", "focus on", "order"),
        memoryTipVi = "Từ gốc priority (sự ưu tiên) + đuôi động từ -ize.",
        topic = "Công việc"
    ),
    StarterWordTemplate(
        word = "wanderlust",
        phonetic = "/ˈwɒn.də.lʌst/",
        partOfSpeech = "noun",
        meaningVi = "niềm đam mê xê dịch",
        simpleDefinitionEn = "A strong desire to travel and explore new places.",
        exampleEn = "Autumn photos always spark my wanderlust.",
        exampleVi = "Những bức ảnh mùa thu luôn khơi dậy niềm muốn xê dịch trong mình.",
        synonyms = listOf("travel bug", "roaming"),
        memoryTipVi = "Wander (lang thang) + lust (khao khát) = khao khát khám phá thế giới.",
        topic = "Du lịch"
    )
)
