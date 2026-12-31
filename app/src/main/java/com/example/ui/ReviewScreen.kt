package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.MeaningOrder
import com.example.domain.SrsEngine
import com.example.model.DEFAULT_TOPICS
import com.example.model.ReviewRating
import com.example.model.VocabWord
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LoraFontFamily
import com.example.ui.theme.SrsAgainColor
import com.example.ui.theme.SrsAgainContainer
import com.example.ui.theme.SrsEasyColor
import com.example.ui.theme.SrsEasyContainer
import com.example.ui.theme.SrsGoodColor
import com.example.ui.theme.SrsGoodContainer
import com.example.ui.theme.SrsHardColor
import com.example.ui.theme.SrsHardContainer

@Composable
fun ReviewScreen(
    words: List<VocabWord>,
    meaningOrder: MeaningOrder = MeaningOrder.EN_PRIMARY,
    sessionLimit: Int = 20,
    onReview: (VocabWord, ReviewRating) -> Unit,
    onSpeak: (String) -> Unit,
    onOpenAddWord: () -> Unit,
    onSeedStarterDeck: () -> Unit
) {
    var selectedTopic by remember { mutableStateOf("Tất cả") }
    var practiceAllMode by remember { mutableStateOf(false) }
    var practiceQueueIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var sessionCompletedCount by remember { mutableStateOf(0) }
    var sessionCap by remember(sessionLimit) { mutableStateOf(sessionLimit) }
    var isFlipped by remember { mutableStateOf(false) }

    val availableTopics = remember(words) {
        val fromWords = words.map { it.topic }.distinct().filter { it.isNotBlank() }
        listOf("Tất cả") + (DEFAULT_TOPICS + fromWords).distinct()
    }

    val filteredWords = remember(words, selectedTopic) {
        if (selectedTopic == "Tất cả") words
        else words.filter { it.topic == selectedTopic }
    }

    val dueQueue = remember(filteredWords) {
        filteredWords.filter { SrsEngine.isDue(it) }.sortedBy { it.nextReviewAtMillis }
    }

    val reachedSessionLimit = !practiceAllMode && sessionCap > 0 && sessionCompletedCount >= sessionCap && dueQueue.isNotEmpty()
    val remainingInSession = if (practiceAllMode) {
        practiceQueueIds.size
    } else if (sessionCap > 0) {
        (sessionCap - sessionCompletedCount).coerceAtLeast(0).coerceAtMost(dueQueue.size)
    } else {
        dueQueue.size
    }

    val activeCard: VocabWord? = remember(dueQueue, practiceAllMode, practiceQueueIds, filteredWords, reachedSessionLimit) {
        if (practiceAllMode) {
            val nextId = practiceQueueIds.firstOrNull()
            filteredWords.firstOrNull { it.id == nextId }
        } else if (reachedSessionLimit) {
            null
        } else {
            dueQueue.firstOrNull()
        }
    }

    // Reset flip whenever current card changes
    LaunchedEffect(activeCard?.id) {
        isFlipped = false
    }

    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "card_flip"
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ôn tập",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (practiceAllMode) {
                        "Còn ${practiceQueueIds.size} thẻ"
                    } else if (sessionCap > 0) {
                        "Phiên $sessionCompletedCount/$sessionCap · còn ${dueQueue.size} hạn"
                    } else {
                        "${dueQueue.size} đến hạn · đã ôn $sessionCompletedCount"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))

            // Topic filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableTopics.forEach { topic ->
                    FilterChip(
                        selected = selectedTopic == topic,
                        onClick = {
                            selectedTopic = topic
                            practiceAllMode = false
                            practiceQueueIds = emptyList()
                            sessionCompletedCount = 0
                            sessionCap = sessionLimit
                            isFlipped = false
                        },
                        label = { Text(topic) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            val totalForBar = (sessionCompletedCount + remainingInSession).coerceAtLeast(1)
            LinearProgressIndicator(
                progress = { (sessionCompletedCount.toFloat() / totalForBar.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(100.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(Modifier.height(4.dp))

            val card = activeCard
            if (card == null) {
                // Completed or Empty State
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(R.drawable.img_study_complete_1798636902501)
                } else null

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.size(196.dp)
                    ) {
                        AsyncImage(
                            model = R.drawable.img_study_complete_1798636902501,
                            contentDescription = "Hoàn thành phiên ôn tập",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(28.dp))
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = when {
                            filteredWords.isEmpty() -> "Chưa có từ vựng nào"
                            reachedSessionLimit -> "Xong phiên $sessionCompletedCount thẻ!"
                            else -> "Hoàn thành phiên ôn!"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when {
                            filteredWords.isEmpty() ->
                                "Thêm từ mới với AI hoặc nạp 9 từ mẫu để bắt đầu học theo phương pháp lặp lại ngắt quãng."
                            reachedSessionLimit ->
                                "Bạn đã hoàn thành giới hạn phiên này. Còn ${dueQueue.size} thẻ đến hạn — nghỉ ngắn hoặc học tiếp khi sẵn sàng."
                            else ->
                                "Tất cả từ đến hạn trong mục này đã được ghi nhận lịch ôn tiếp theo theo thuật toán Anki."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(Modifier.height(22.dp))
                    if (reachedSessionLimit) {
                        Button(
                            onClick = {
                                sessionCap += sessionLimit.coerceAtLeast(10)
                                isFlipped = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            val nextBatch = dueQueue.size.coerceAtMost(sessionLimit.coerceAtLeast(10))
                            Text("Học tiếp $nextBatch thẻ nữa")
                        }
                        Spacer(Modifier.height(10.dp))
                    } else if (filteredWords.isNotEmpty()) {
                        Button(
                            onClick = {
                                practiceAllMode = true
                                practiceQueueIds = filteredWords.shuffled().map { it.id }
                                isFlipped = false
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("practice_extra_button")
                        ) {
                            Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ôn luyện lại toàn bộ (${filteredWords.size} thẻ)")
                        }
                        Spacer(Modifier.height(10.dp))
                    } else {
                        OutlinedButton(
                            onClick = onSeedStarterDeck,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Thêm 9 từ mẫu")
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    OutlinedButton(
                        onClick = onOpenAddWord,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Thêm từ mới với AI")
                    }
                }
            } else {
                // Flashcard stage
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    tonalElevation = 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .graphicsLayer {
                            rotationY = rotation
                            cameraDistance = 12f * density
                        }
                        .clip(RoundedCornerShape(30.dp))
                        .testTag("flashcard_surface")
                ) {
                    if (rotation <= 90f) {
                        // Front Face
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(100.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = card.topic,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                Text(
                                    text = SrsEngine.formatIntervalShort(card.intervalDays),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = card.word,
                                    style = MaterialTheme.typography.displayLarge.copy(fontFamily = LoraFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                IconButton(
                                    onClick = { onSpeak(card.word) },
                                    modifier = Modifier.testTag("flashcard_speak_button")
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(100.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.VolumeUp,
                                                contentDescription = "Nghe phát âm",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = "Bấm \"Hiện đáp án\" bên dưới để xem nghĩa",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        // Minimal Back Face: Word + Large primary meaning + Small secondary meaning
                        val hasEnDef = card.simpleDefinitionEn.isNotBlank()
                        val primaryText = when (meaningOrder) {
                            MeaningOrder.EN_PRIMARY -> if (hasEnDef) card.simpleDefinitionEn else card.meaningVi
                            MeaningOrder.VI_PRIMARY -> card.meaningVi
                        }
                        val secondaryText = when (meaningOrder) {
                            MeaningOrder.EN_PRIMARY -> if (hasEnDef) card.meaningVi else ""
                            MeaningOrder.VI_PRIMARY -> if (hasEnDef) card.simpleDefinitionEn else ""
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { rotationY = 180f }
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = card.word,
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = LoraFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onSpeak(card.word) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VolumeUp,
                                        contentDescription = "Nghe phát âm",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                            ) {
                                HorizontalDivider(
                                    modifier = Modifier.width(64.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant
                                )
                                Text(
                                    text = primaryText,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                if (secondaryText.isNotBlank()) {
                                    Text(
                                        text = secondaryText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            Text(
                                text = card.topic,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Bottom action area
                AnimatedContent(
                    targetState = isFlipped,
                    label = "review_controls"
                ) { flipped ->
                    if (!flipped) {
                        Button(
                            onClick = { isFlipped = true },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("show_answer_button")
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Hiện đáp án", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RatingButton(
                                label = ReviewRating.AGAIN.labelVi,
                                interval = SrsEngine.previewIntervalLabel(card, ReviewRating.AGAIN),
                                containerColor = SrsAgainContainer,
                                contentColor = SrsAgainColor,
                                onClick = {
                                    if (practiceAllMode) {
                                        // Move card to back of queue when forgotten in practice mode
                                        val rest = practiceQueueIds.drop(1)
                                        practiceQueueIds = rest + card.id
                                    }
                                    onReview(card, ReviewRating.AGAIN)
                                    isFlipped = false
                                },
                                testTag = "rate_again_button",
                                modifier = Modifier.weight(1f)
                            )
                            RatingButton(
                                label = ReviewRating.HARD.labelVi,
                                interval = SrsEngine.previewIntervalLabel(card, ReviewRating.HARD),
                                containerColor = SrsHardContainer,
                                contentColor = SrsHardColor,
                                onClick = {
                                    sessionCompletedCount++
                                    if (practiceAllMode) {
                                        practiceQueueIds = practiceQueueIds.drop(1)
                                    }
                                    onReview(card, ReviewRating.HARD)
                                    isFlipped = false
                                },
                                testTag = "rate_hard_button",
                                modifier = Modifier.weight(1f)
                            )
                            RatingButton(
                                label = ReviewRating.GOOD.labelVi,
                                interval = SrsEngine.previewIntervalLabel(card, ReviewRating.GOOD),
                                containerColor = SrsGoodContainer,
                                contentColor = SrsGoodColor,
                                onClick = {
                                    sessionCompletedCount++
                                    if (practiceAllMode) {
                                        practiceQueueIds = practiceQueueIds.drop(1)
                                    }
                                    onReview(card, ReviewRating.GOOD)
                                    isFlipped = false
                                },
                                testTag = "rate_good_button",
                                modifier = Modifier.weight(1f)
                            )
                            RatingButton(
                                label = ReviewRating.EASY.labelVi,
                                interval = SrsEngine.previewIntervalLabel(card, ReviewRating.EASY),
                                containerColor = SrsEasyContainer,
                                contentColor = SrsEasyColor,
                                onClick = {
                                    sessionCompletedCount++
                                    if (practiceAllMode) {
                                        practiceQueueIds = practiceQueueIds.drop(1)
                                    }
                                    onReview(card, ReviewRating.EASY)
                                    isFlipped = false
                                },
                                testTag = "rate_easy_button",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RatingButton(
    label: String,
    interval: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier
            .height(62.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = contentColor
            )
            Text(
                text = interval,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = contentColor.copy(alpha = 0.85f)
            )
        }
    }
}
