package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PracticeLesson
import com.example.model.PracticeLevel
import com.example.model.PracticeMode
import com.example.model.PracticeQuestion
import com.example.model.QuestionType
import com.example.ui.theme.LoraFontFamily
import com.example.ui.theme.SrsAgainColor
import com.example.ui.theme.SrsAgainContainer
import com.example.ui.theme.SrsGoodColor
import com.example.ui.theme.SrsGoodContainer
import com.example.viewmodel.PracticeGenState
import com.example.viewmodel.PlaybackProgress

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeScreen(
    availableTopics: List<String>,
    cachedLessons: List<PracticeLesson>,
    genState: PracticeGenState,
    playback: PlaybackProgress,
    onGenerate: (PracticeMode, String, PracticeLevel) -> Unit,
    onOpenLesson: (PracticeLesson) -> Unit,
    onDeleteLesson: (String) -> Unit,
    onSpeakShort: (String) -> Unit,
    onPlayLong: (lessonId: String, text: String, rate: Float) -> Unit,
    onStopAudio: () -> Unit,
    onClearActiveLesson: () -> Unit
) {
    var selectedMode by remember { mutableStateOf(PracticeMode.READING) }
    var selectedTopic by remember(availableTopics) {
        mutableStateOf(availableTopics.firstOrNull() ?: "Hằng ngày")
    }
    var customTopic by remember { mutableStateOf("") }
    var selectedLevel by remember { mutableStateOf(PracticeLevel.B1) }
    var activeLesson by remember { mutableStateOf<PracticeLesson?>(null) }

    LaunchedEffect(genState) {
        if (genState is PracticeGenState.Success) {
            activeLesson = genState.lesson
            selectedMode = genState.lesson.mode
        }
    }

    val filteredHistory = remember(cachedLessons, selectedMode) {
        cachedLessons.filter { it.mode == selectedMode }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Luyện tập",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Đọc hiểu & Nghe ngắn · AI tạo & lưu offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (activeLesson != null) {
                    TextButton(
                        onClick = {
                            onStopAudio()
                            activeLesson = null
                            onClearActiveLesson()
                        }
                    ) {
                        Text("Tạo bài khác")
                    }
                }
            }

            // Mode switcher
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PracticeMode.entries.forEach { mode ->
                        val selected = selectedMode == mode
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
                            tonalElevation = if (selected) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (selectedMode != mode) {
                                        onStopAudio()
                                        selectedMode = mode
                                        if (activeLesson?.mode != mode) {
                                            activeLesson = null
                                        }
                                    }
                                }
                                .testTag("practice_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (mode == PracticeMode.READING) Icons.Rounded.MenuBook else Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = mode.labelVi,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            val lesson = activeLesson
            if (lesson == null) {
                // Generator Setup Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (selectedMode == PracticeMode.READING) {
                                "Chọn chủ đề để AI tạo bài đọc"
                            } else {
                                "Chọn chủ đề để AI tạo bài nghe (~1 phút)"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (selectedMode == PracticeMode.READING) {
                                "Gồm 1 đoạn ngắn 3 ý và 5 câu hỏi (Trắc nghiệm, Đúng/Sai, Nối ý chính)."
                            } else {
                                "Gồm 1 kịch bản nghe tự nhiên ~1 phút (đọc miễn phí qua TTS) và 4 câu hỏi."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableTopics.forEach { topic ->
                                FilterChip(
                                    selected = customTopic.isBlank() && selectedTopic == topic,
                                    onClick = {
                                        customTopic = ""
                                        selectedTopic = topic
                                    },
                                    label = { Text(topic) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }

                        OutlinedTextField(
                            value = customTopic,
                            onValueChange = { customTopic = it.take(50) },
                            label = { Text("Hoặc nhập chủ đề tự do (tuỳ chọn)") },
                            placeholder = { Text("VD: Phỏng vấn IT, Quán cà phê, Bóng đá...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Level selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PracticeLevel.entries.forEach { level ->
                                FilterChip(
                                    selected = selectedLevel == level,
                                    onClick = { selectedLevel = level },
                                    label = { Text(level.labelVi) },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                )
                            }
                        }

                        if (genState is PracticeGenState.Error) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SrsAgainContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = genState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SrsAgainColor,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        val isLoading = genState is PracticeGenState.Loading
                        val effectiveTopic = customTopic.trim().ifEmpty { selectedTopic }
                        Button(
                            onClick = { onGenerate(selectedMode, effectiveTopic, selectedLevel) },
                            enabled = !isLoading && effectiveTopic.isNotBlank(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("practice_generate_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    if (selectedMode == PracticeMode.READING) "Đang tạo bài đọc..." else "Đang tạo bài nghe..."
                                )
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (selectedMode == PracticeMode.READING) "Tạo bài đọc ngay" else "Tạo bài nghe (~1 phút)"
                                )
                            }
                        }
                    }
                }

                // Cached recent lessons (0 AI calls to replay!)
                if (filteredHistory.isNotEmpty()) {
                    Text(
                        text = "Bài đã lưu trên máy (mở lại không tốn quota AI)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    filteredHistory.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    onStopAudio()
                                    activeLesson = item
                                    onOpenLesson(item)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.topic} · ${item.level} · ${item.questions.size} câu hỏi",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteLesson(item.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Xóa bài",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LessonPlayerView(
                    lesson = lesson,
                    playback = playback,
                    onSpeakShort = onSpeakShort,
                    onPlayLong = onPlayLong,
                    onStopAudio = onStopAudio
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LessonPlayerView(
    lesson: PracticeLesson,
    playback: PlaybackProgress,
    onSpeakShort: (String) -> Unit,
    onPlayLong: (lessonId: String, text: String, rate: Float) -> Unit,
    onStopAudio: () -> Unit
) {
    var speechRate by remember { mutableFloatStateOf(0.95f) }
    var showTranscript by remember(lesson.id) { mutableStateOf(lesson.mode == PracticeMode.READING) }
    var showVocab by remember(lesson.id) { mutableStateOf(false) }
    var submitted by remember(lesson.id) { mutableStateOf(false) }

    // Map questionId -> selected answer (for MCQ & TRUE_FALSE)
    val selectedAnswers = remember(lesson.id) { mutableStateMapOf<String, String>() }
    // Map "questionId|leftLabel" -> selected right main idea (for MATCH_MAIN_IDEA)
    val matchSelections = remember(lesson.id) { mutableStateMapOf<String, String>() }

    // Pre-shuffle match options per lesson so user has to think
    val shuffledMatchOptions = remember(lesson.id) {
        lesson.questions
            .filter { it.type == QuestionType.MATCH_MAIN_IDEA }
            .associate { q -> q.id to q.matchPairs.map { it.right }.shuffled() }
    }

    val isThisLessonPlaying = playback.isPlaying && playback.lessonId == lesson.id

    // Lesson header card
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallBadge(lesson.topic, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                SmallBadge("CEFR ${lesson.level}", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                if (lesson.durationLabel.isNotBlank()) {
                    SmallBadge(lesson.durationLabel, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Text(
                text = lesson.title,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = LoraFontFamily),
                color = MaterialTheme.colorScheme.onSurface
            )

            // Audio player bar (always available for Listening, also handy for Reading!)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (isThisLessonPlaying) onStopAudio()
                                else onPlayLong(lesson.id, lesson.content, speechRate)
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(42.dp)
                        ) {
                            Icon(
                                imageVector = if (isThisLessonPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isThisLessonPlaying) "Dừng" else "Phát audio")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isThisLessonPlaying && playback.total > 0) {
                                    "Đang đọc câu ${playback.current}/${playback.total}"
                                } else {
                                    "Giọng đọc miễn phí (TTS)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (isThisLessonPlaying && playback.total > 0) {
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (playback.current.toFloat() / playback.total.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(100.dp))
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Tốc độ:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(0.8f to "0.8x", 0.95f to "0.95x", 1.1f to "1.1x").forEach { (rate, label) ->
                            FilterChip(
                                selected = speechRate == rate,
                                onClick = { speechRate = rate },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            if (lesson.mode == PracticeMode.LISTENING) {
                OutlinedButton(
                    onClick = { showTranscript = !showTranscript },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (showTranscript) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (showTranscript) "Ẩn transcript" else "Hiện transcript (nếu muốn xem chữ)")
                }
            }

            AnimatedVisibility(visible = showTranscript) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val paragraphs = lesson.content
                        .split(Regex("\\n\\s*\\n"))
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    paragraphs.forEachIndexed { idx, para ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (lesson.mode == PracticeMode.READING && paragraphs.size > 1) {
                                Text(
                                    text = "Paragraph ${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = para,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (lesson.vocabNotes.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showVocab = !showVocab }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Từ vựng nổi bật (${lesson.vocabNotes.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (showVocab) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                AnimatedVisibility(visible = showVocab) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        lesson.vocabNotes.forEach { note ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(note.word, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                        Text(note.meaningVi, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(
                                        onClick = { onSpeakShort(note.word) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.VolumeUp,
                                            contentDescription = "Nghe từ",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Score banner after submitting
    val scoreInfo = if (submitted) {
        val correct = lesson.questions.count { q -> isQuestionCorrect(q, selectedAnswers, matchSelections) }
        correct to lesson.questions.size
    } else null

    if (scoreInfo != null) {
        val (correct, total) = scoreInfo
        val isGood = correct * 2 >= total
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (isGood) SrsGoodContainer else SrsAgainContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kết quả: $correct / $total câu đúng",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isGood) SrsGoodColor else SrsAgainColor
                )
                TextButton(
                    onClick = {
                        selectedAnswers.clear()
                        matchSelections.clear()
                        submitted = false
                    }
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Làm lại")
                }
            }
        }
    }

    // Questions list
    lesson.questions.forEachIndexed { index, q ->
        QuestionCard(
            index = index + 1,
            question = q,
            selectedAnswer = selectedAnswers[q.id],
            matchSelections = matchSelections,
            shuffledMatchOptions = shuffledMatchOptions[q.id].orEmpty(),
            submitted = submitted,
            onSelectAnswer = { ans ->
                if (!submitted) selectedAnswers[q.id] = ans
            },
            onSelectMatch = { left, right ->
                if (!submitted) matchSelections["${q.id}|$left"] = right
            }
        )
    }

    if (!submitted) {
        Button(
            onClick = { submitted = true },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("practice_submit_button")
        ) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Chấm điểm & xem giải thích")
        }
    }
}

@Composable
private fun QuestionCard(
    index: Int,
    question: PracticeQuestion,
    selectedAnswer: String?,
    matchSelections: Map<String, String>,
    shuffledMatchOptions: List<String>,
    submitted: Boolean,
    onSelectAnswer: (String) -> Unit,
    onSelectMatch: (left: String, right: String) -> Unit
) {
    val typeLabel = when (question.type) {
        QuestionType.MCQ -> "Trắc nghiệm"
        QuestionType.TRUE_FALSE -> "Đúng / Sai"
        QuestionType.MATCH_MAIN_IDEA -> "Nối ý chính"
    }

    val isCorrect = submitted && isQuestionCorrect(
        question,
        if (selectedAnswer != null) mapOf(question.id to selectedAnswer) else emptyMap(),
        matchSelections
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                !submitted -> MaterialTheme.colorScheme.outlineVariant
                isCorrect -> SrsGoodColor.copy(alpha = 0.7f)
                else -> SrsAgainColor.copy(alpha = 0.7f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmallBadge(
                    text = "Câu $index · $typeLabel",
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (submitted) {
                    Icon(
                        imageVector = if (isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                        contentDescription = null,
                        tint = if (isCorrect) SrsGoodColor else SrsAgainColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Text(
                text = question.prompt,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            when (question.type) {
                QuestionType.TRUE_FALSE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("True" to "Đúng (True)", "False" to "Sai (False)").forEach { (value, label) ->
                            val isSelected = selectedAnswer.equals(value, ignoreCase = true)
                            val isAnswer = question.correctAnswer.equals(value, ignoreCase = true)
                            val bg = when {
                                submitted && isAnswer -> SrsGoodContainer
                                submitted && isSelected && !isAnswer -> SrsAgainContainer
                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            }
                            val fg = when {
                                submitted && isAnswer -> SrsGoodColor
                                submitted && isSelected && !isAnswer -> SrsAgainColor
                                isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = bg,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !submitted) { onSelectAnswer(value) }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
                                }
                            }
                        }
                    }
                }

                QuestionType.MCQ -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        question.options.forEach { opt ->
                            val isSelected = selectedAnswer == opt
                            val isAnswer = question.correctAnswer.equals(opt, ignoreCase = true)
                            val bg = when {
                                submitted && isAnswer -> SrsGoodContainer
                                submitted && isSelected && !isAnswer -> SrsAgainContainer
                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            }
                            val fg = when {
                                submitted && isAnswer -> SrsGoodColor
                                submitted && isSelected && !isAnswer -> SrsAgainColor
                                isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = bg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = !submitted) { onSelectAnswer(opt) }
                            ) {
                                Text(
                                    text = opt,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = fg,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }

                QuestionType.MATCH_MAIN_IDEA -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        question.matchPairs.forEach { pair ->
                            val key = "${question.id}|${pair.left}"
                            val chosen = matchSelections[key]
                            val pairCorrect = submitted && chosen.equals(pair.right, ignoreCase = true)
                            var expanded by remember { mutableStateOf(false) }

                            Box(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        submitted && pairCorrect -> SrsGoodContainer
                                        submitted && !pairCorrect -> SrsAgainContainer
                                        chosen != null -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !submitted) { expanded = true }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pair.left,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = chosen ?: "Chạm để chọn ý chính...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (chosen != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (submitted && !pairCorrect) {
                                                Text(
                                                    text = "Đáp án: ${pair.right}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SrsGoodColor
                                                )
                                            }
                                        }
                                        if (!submitted) {
                                            Icon(
                                                imageVector = Icons.Rounded.ExpandMore,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                DropdownMenu(
                                    expanded = expanded,
                                    onDismissRequest = { expanded = false }
                                ) {
                                    shuffledMatchOptions.forEach { idea ->
                                        DropdownMenuItem(
                                            text = { Text(idea, style = MaterialTheme.typography.bodySmall) },
                                            onClick = {
                                                onSelectMatch(pair.left, idea)
                                                expanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (submitted && question.explanationVi.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Giải thích: ${question.explanationVi}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

private fun isQuestionCorrect(
    question: PracticeQuestion,
    selectedAnswers: Map<String, String>,
    matchSelections: Map<String, String>
): Boolean = when (question.type) {
    QuestionType.MATCH_MAIN_IDEA -> {
        question.matchPairs.isNotEmpty() && question.matchPairs.all { pair ->
            matchSelections["${question.id}|${pair.left}"].equals(pair.right, ignoreCase = true)
        }
    }
    QuestionType.TRUE_FALSE, QuestionType.MCQ -> {
        selectedAnswers[question.id].equals(question.correctAnswer, ignoreCase = true)
    }
}

@Composable
private fun SmallBadge(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = container
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
