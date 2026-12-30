package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AiWordDraft
import com.example.model.DEFAULT_TOPICS
import com.example.model.VocabWord
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LoraFontFamily
import com.example.viewmodel.AiBatchState
import com.example.viewmodel.AiEnrichState

private enum class AddSheetMode { SINGLE, BATCH }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWordBottomSheet(
    editingWord: VocabWord? = null,
    initialTopic: String = DEFAULT_TOPICS.first(),
    availableTopics: List<String> = DEFAULT_TOPICS,
    onAddCustomTopic: (String) -> Unit = {},
    aiState: AiEnrichState,
    aiBatchState: AiBatchState = AiBatchState.Idle,
    isSaving: Boolean,
    onEnrichClick: (wordInput: String, meaningHint: String, preferredTopic: String, lockedTopic: String?) -> Unit,
    onEnrichBatchClick: (rawText: String, lockedTopic: String?) -> Unit = { _, _ -> },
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
    ) -> Unit,
    onSaveBatch: (List<AiWordDraft>) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val topicList = remember(availableTopics) {
        (availableTopics + DEFAULT_TOPICS).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    var mode by remember(editingWord) { mutableStateOf(AddSheetMode.SINGLE) }

    // Shared topic lock state: null = AI auto-selects best topic; non-null = locked manual topic
    var autoTopicEnabled by remember(editingWord) { mutableStateOf(editingWord == null) }
    var selectedTopic by remember(editingWord, initialTopic) {
        mutableStateOf(
            editingWord?.topic?.takeIf { it.isNotBlank() }
                ?: initialTopic.takeIf { it in topicList }
                ?: topicList.first()
        )
    }
    var showNewTopicDialog by remember { mutableStateOf(false) }
    var newTopicInput by remember { mutableStateOf("") }

    // Single-word state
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
    var showDetails by remember(editingWord) { mutableStateOf(editingWord != null) }

    // Batch-mode state
    var batchInput by remember { mutableStateOf("") }
    val batchDrafts = remember { mutableStateListOf<AiWordDraft>() }
    val batchChecked = remember { mutableStateListOf<Boolean>() }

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
            // Only overwrite topic if user left it on "AI tự chọn"
            if (autoTopicEnabled) {
                selectedTopic = d.suggestedTopic
            }
            showDetails = true
        }
    }

    LaunchedEffect(aiBatchState) {
        if (aiBatchState is AiBatchState.Success) {
            batchDrafts.clear()
            batchChecked.clear()
            aiBatchState.drafts.forEach { d ->
                batchDrafts.add(
                    if (!autoTopicEnabled) d.copy(suggestedTopic = selectedTopic) else d
                )
                batchChecked.add(true)
            }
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            editingWord != null -> "Chỉnh sửa thẻ từ"
                            mode == AddSheetMode.BATCH -> "Nhập nhiều từ với AI"
                            else -> "Thêm từ nhanh với AI"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (mode == AddSheetMode.BATCH && editingWord == null) {
                            "Dán tự do (xuống dòng, dấu phẩy, kèm nghĩa đều được) — AI tự tách thẻ."
                        } else {
                            "Chỉ cần nhập từ (hoặc nghĩa), AI sẽ tự điền phần còn lại."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_add_sheet_button")
                ) {
                    Icon(imageVector = Icons.Rounded.Close, contentDescription = "Đóng")
                }
            }

            // Mode switcher (only when adding new words)
            if (editingWord == null) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = mode == AddSheetMode.SINGLE,
                        onClick = { mode = AddSheetMode.SINGLE },
                        label = { Text("1 từ") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = mode == AddSheetMode.BATCH,
                        onClick = { mode = AddSheetMode.BATCH },
                        label = { Text("Nhiều từ (AI)") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Shared Topic Selector (AI auto-pick vs manual lock)
            Text(
                text = if (autoTopicEnabled) {
                    "Chủ đề: AI tự chọn (bấm tên chủ đề để khóa cố định)"
                } else {
                    "Chủ đề cố định: $selectedTopic"
                },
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
                if (editingWord == null) {
                    FilterChip(
                        selected = autoTopicEnabled,
                        onClick = { autoTopicEnabled = true },
                        label = { Text("AI tự chọn") },
                        leadingIcon = {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    )
                }
                topicList.forEach { topic ->
                    val isSelected = !autoTopicEnabled && selectedTopic == topic
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            autoTopicEnabled = false
                            selectedTopic = topic
                        },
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

            Spacer(Modifier.height(12.dp))

            if (mode == AddSheetMode.BATCH && editingWord == null) {
                // --- BATCH MODE UI ---
                OutlinedTextField(
                    value = batchInput,
                    onValueChange = { batchInput = it },
                    label = { Text("Dán danh sách từ (tối đa 20 từ/lần)") },
                    placeholder = {
                        Text("VD:\nresilient\nserendipity, concise\nburnout - kiệt sức")
                    },
                    minLines = 4,
                    maxLines = 8,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                Button(
                    onClick = {
                        val locked = if (autoTopicEnabled) null else selectedTopic
                        onEnrichBatchClick(batchInput, locked)
                    },
                    enabled = aiBatchState !is AiBatchState.Loading && batchInput.isNotBlank(),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (aiBatchState is AiBatchState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onSecondary,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("AI đang tổng hợp danh sách...")
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("AI tổng hợp tất cả", style = MaterialTheme.typography.labelLarge)
                    }
                }

                AnimatedVisibility(visible = aiBatchState is AiBatchState.Error) {
                    val msg = (aiBatchState as? AiBatchState.Error)?.message.orEmpty()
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

                if (batchDrafts.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Xem trước (${batchDrafts.size} từ) — chạm nhãn chủ đề để đổi nhanh:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        batchDrafts.forEachIndexed { idx, draft ->
                            val checked = batchChecked.getOrElse(idx) { true }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isOn ->
                                            if (idx < batchChecked.size) batchChecked[idx] = isOn
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        val pos = if (draft.partOfSpeech.isNotBlank()) " (${draft.partOfSpeech})" else ""
                                        Text(
                                            text = "${draft.word}$pos",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = LoraFontFamily,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = draft.meaningVi,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        modifier = Modifier.clickable {
                                            val curIdx = topicList.indexOf(draft.suggestedTopic)
                                            val nextTopic = topicList[(curIdx + 1) % topicList.size]
                                            batchDrafts[idx] = draft.copy(suggestedTopic = nextTopic)
                                        }
                                    ) {
                                        Text(
                                            text = draft.suggestedTopic,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    val selectedDrafts = batchDrafts.filterIndexed { idx, _ -> batchChecked.getOrElse(idx) { false } }
                    Button(
                        onClick = { onSaveBatch(selectedDrafts) },
                        enabled = !isSaving && selectedDrafts.isNotEmpty(),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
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
                                text = "Lưu ${selectedDrafts.size} từ đã chọn",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            } else {
                // --- SINGLE WORD MODE UI ---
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
                    label = { Text("Nghĩa tiếng Việt (có thể để trống cho AI tự điền)") },
                    placeholder = { Text("VD: kiên cường, dễ phục hồi...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_meaning_input")
                )

                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = {
                        val locked = if (autoTopicEnabled) null else selectedTopic
                        onEnrichClick(word, meaningVi, selectedTopic, locked)
                    },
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

                AnimatedVisibility(visible = word.isNotBlank() && (phonetic.isNotBlank() || partOfSpeech.isNotBlank())) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = word,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = LoraFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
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
                            autoTopicEnabled = false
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
}
