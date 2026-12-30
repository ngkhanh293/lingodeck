package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.DEFAULT_TOPICS
import com.example.model.VocabWord
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LoraFontFamily
import com.example.viewmodel.AiEnrichState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWordBottomSheet(
    editingWord: VocabWord? = null,
    initialTopic: String = DEFAULT_TOPICS.first(),
    availableTopics: List<String> = DEFAULT_TOPICS,
    onAddCustomTopic: (String) -> Unit = {},
    aiState: AiEnrichState,
    isSaving: Boolean,
    onEnrichClick: (wordInput: String, meaningHint: String, preferredTopic: String) -> Unit,
    onSpeak: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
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
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var word by remember(editingWord) { mutableStateOf(editingWord?.word.orEmpty()) }
    var phonetic by remember(editingWord) { mutableStateOf(editingWord?.phonetic.orEmpty()) }
    var partOfSpeech by remember(editingWord) { mutableStateOf(editingWord?.partOfSpeech.orEmpty()) }
    var meaningVi by remember(editingWord) { mutableStateOf(editingWord?.meaningVi.orEmpty()) }
    var simpleDefEn by remember(editingWord) { mutableStateOf(editingWord?.simpleDefinitionEn.orEmpty()) }
    var exampleEn by remember(editingWord) { mutableStateOf(editingWord?.exampleEn.orEmpty()) }
    var exampleVi by remember(editingWord) { mutableStateOf(editingWord?.exampleVi.orEmpty()) }
    var synonymsText by remember(editingWord) {
        mutableStateOf(editingWord?.synonyms?.joinToString(", ").orEmpty())
    }
    var memoryTipVi by remember(editingWord) { mutableStateOf(editingWord?.memoryTipVi.orEmpty()) }
    val topicList = remember(availableTopics) {
        (availableTopics + DEFAULT_TOPICS).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
    var selectedTopic by remember(editingWord, initialTopic) {
        mutableStateOf(
            editingWord?.topic?.takeIf { it.isNotBlank() }
                ?: initialTopic.takeIf { it in topicList }
                ?: topicList.first()
        )
    }
    var showNewTopicDialog by remember { mutableStateOf(false) }
    var newTopicInput by remember { mutableStateOf("") }
    var showDetails by remember(editingWord) { mutableStateOf(editingWord != null) }

    LaunchedEffect(aiState) {
        if (aiState is AiEnrichState.Success) {
            val d = aiState.draft
            word = d.word
            phonetic = d.phonetic
            partOfSpeech = d.partOfSpeech
            meaningVi = d.meaningVi
            simpleDefEn = d.simpleDefinitionEn
            exampleEn = d.exampleEn
            exampleVi = d.exampleVi
            synonymsText = d.synonyms.joinToString(", ")
            memoryTipVi = d.memoryTipVi
            selectedTopic = d.suggestedTopic
            showDetails = true
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            // Sheet header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = if (editingWord != null) "Chỉnh sửa thẻ từ" else "Thêm từ nhanh với AI",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Chỉ cần nhập từ (hoặc nghĩa), AI sẽ tự điền phần còn lại.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_add_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Đóng"
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Primary word input + TTS preview
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = word,
                    onValueChange = { word = it },
                    label = { Text("Từ tiếng Anh (hoặc cụm từ)") },
                    placeholder = { Text("VD: resilient, look forward to...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_word_input")
                )
                IconButton(
                    onClick = { onSpeak(word) },
                    enabled = word.isNotBlank(),
                    modifier = Modifier.testTag("preview_tts_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = "Nghe phát âm",
                        tint = if (word.isNotBlank()) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = meaningVi,
                onValueChange = { meaningVi = it },
                label = { Text("Nghĩa tiếng Việt (tùy chọn khi dùng AI)") },
                placeholder = { Text("VD: kiên cường, dễ phục hồi...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_meaning_input")
            )

            Spacer(Modifier.height(12.dp))

            // Magic AI auto-fill button
            Button(
                onClick = { onEnrichClick(word, meaningVi, selectedTopic) },
                enabled = aiState !is AiEnrichState.Loading && (word.isNotBlank() || meaningVi.isNotBlank()),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("ai_autofill_button")
            ) {
                if (aiState is AiEnrichState.Loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onSecondary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("AI đang tra nghĩa, IPA và ví dụ...")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Tự động điền với AI", style = MaterialTheme.typography.labelLarge)
                }
            }

            // AI error notice
            AnimatedVisibility(visible = aiState is AiEnrichState.Error) {
                val msg = (aiState as? AiEnrichState.Error)?.message.orEmpty()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Preview card when AI enriched
            AnimatedVisibility(visible = showDetails && word.isNotBlank() && phonetic.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = word,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = LoraFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = listOf(phonetic, partOfSpeech).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        IconButton(onClick = { onSpeak(word) }) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = "Nghe từ",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Topic selector chips
            Text(
                text = "Chủ đề (AI tự gợi ý, bạn có thể đổi)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                topicList.forEach { topic ->
                    val isSelected = selectedTopic == topic
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedTopic = topic },
                        label = { Text(topic) },
                        leadingIcon = if (isSelected) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = {
                        newTopicInput = ""
                        showNewTopicDialog = true
                    },
                    label = { Text("Chủ đề mới") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }

            if (showNewTopicDialog) {
                AlertDialog(
                    onDismissRequest = { showNewTopicDialog = false },
                    title = { Text("Tạo chủ đề mới") },
                    text = {
                        OutlinedTextField(
                            value = newTopicInput,
                            onValueChange = { newTopicInput = it.take(40) },
                            label = { Text("Tên chủ đề") },
                            placeholder = { Text("VD: IELTS, Phim ảnh, Giao tiếp...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val clean = newTopicInput.trim()
                                if (clean.isNotEmpty()) {
                                    onAddCustomTopic(clean)
                                    selectedTopic = clean
                                }
                                showNewTopicDialog = false
                            }
                        ) { Text("Thêm") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showNewTopicDialog = false }) { Text("Hủy") }
                    }
                )
            }

            // Expand/collapse extra fields
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = { showDetails = !showDetails }) {
                    Text(if (showDetails) "Ẩn chi tiết" else "Chỉnh sửa chi tiết thủ công")
                }
            }

            AnimatedVisibility(visible = showDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = phonetic,
                            onValueChange = { phonetic = it },
                            label = { Text("Phiên âm IPA") },
                            placeholder = { Text("/.../") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = partOfSpeech,
                            onValueChange = { partOfSpeech = it },
                            label = { Text("Loại từ") },
                            placeholder = { Text("noun/verb") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = simpleDefEn,
                        onValueChange = { simpleDefEn = it },
                        label = { Text("Định nghĩa đơn giản (EN)") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = exampleEn,
                        onValueChange = { exampleEn = it },
                        label = { Text("Câu ví dụ (EN)") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = {
                            if (exampleEn.isNotBlank()) {
                                IconButton(onClick = { onSpeak(exampleEn) }) {
                                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Nghe ví dụ")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = exampleVi,
                        onValueChange = { exampleVi = it },
                        label = { Text("Dịch câu ví dụ (VI)") },
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = synonymsText,
                        onValueChange = { synonymsText = it },
                        label = { Text("Từ đồng nghĩa (phân cách bằng dấu phẩy)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = memoryTipVi,
                        onValueChange = { memoryTipVi = it },
                        label = { Text("Mẹo nhớ / cách dùng nhanh") },
                        maxLines = 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            val canSave = !isSaving && word.isNotBlank() && meaningVi.isNotBlank()
            Button(
                onClick = {
                    val synonyms = synonymsText
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .take(8)
                    onSave(
                        word.trim(),
                        phonetic.trim(),
                        partOfSpeech.trim(),
                        meaningVi.trim(),
                        simpleDefEn.trim(),
                        exampleEn.trim(),
                        exampleVi.trim(),
                        synonyms,
                        memoryTipVi.trim(),
                        selectedTopic
                    )
                },
                enabled = canSave,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_word_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Đang lưu...")
                } else {
                    Text(
                        text = if (editingWord != null) "Lưu thay đổi" else "Lưu vào bộ thẻ",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
