package com.example.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.TtsSpeaker
import com.example.data.AppBgTheme
import com.example.data.LocalWidgetCache
import com.example.data.MeaningOrder
import com.example.data.ReminderTimeSlot
import com.example.model.DEFAULT_TOPICS
import com.example.model.UserPreferences
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LoraFontFamily
import com.example.widget.VocabWidgetProvider

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    userEmail: String?,
    userDisplayName: String?,
    preferences: UserPreferences,
    reminderSlots: List<ReminderTimeSlot> = LocalWidgetCache.defaultSlots(),
    onUpdateReminderSlots: (List<ReminderTimeSlot>) -> Unit = {},
    availableTopics: List<String> = DEFAULT_TOPICS,
    onAddCustomTopic: (String) -> Unit = {},
    meaningOrder: MeaningOrder = MeaningOrder.EN_PRIMARY,
    onUpdateMeaningOrder: (MeaningOrder) -> Unit = {},
    reviewSessionLimit: Int = 20,
    onUpdateReviewSessionLimit: (Int) -> Unit = {},
    widgetTopics: List<String> = emptyList(),
    onUpdateWidgetTopics: (List<String>) -> Unit = {},
    appBgTheme: AppBgTheme = AppBgTheme.NONE,
    customBgVersion: Long = 0L,
    onUpdateAppBgTheme: (AppBgTheme) -> Unit = {},
    onPickCustomBgUri: (Uri) -> Unit = {},
    onUpdatePreferences: ((UserPreferences) -> UserPreferences) -> Unit,
    onSendTestNotification: () -> Unit,
    onRefreshWidget: () -> Unit,
    onSpeakSample: () -> Unit,
    onSeedStarterDeck: () -> Unit,
    currentBuildCommit: String = "local",
    isCheckingUpdate: Boolean = false,
    onCheckUpdate: () -> Unit = {},
    onSignOut: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var editingSlotIndex by remember { mutableStateOf<Int?>(null) }
    val hasGoogleTts = remember(context) { TtsSpeaker.hasGoogleTts(context) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onPickCustomBgUri(uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onUpdatePreferences { it.copy(remindersEnabled = true) }
            onSendTestNotification()
        } else {
            onShowMessage("Bạn đã tắt quyền thông báo. Có thể bật lại trong Cài đặt máy.")
        }
    }

    fun requestOrSendTestNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        onSendTestNotification()
    }

    fun pinWidgetToHome() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = AppWidgetManager.getInstance(context)
            val provider = ComponentName(context, VocabWidgetProvider::class.java)
            if (manager.isRequestPinAppWidgetSupported) {
                manager.requestPinAppWidget(provider, null, null)
                onShowMessage("Xác nhận trên màn hình chính để thêm widget LingoDeck.")
                return
            }
        }
        onShowMessage("Nhấn giữ màn hình chính → chọn Widget → kéo LingoDeck ra ngoài.")
    }

    val widgetPreview = remember(preferences.selectedTopics, widgetTopics) {
        LocalWidgetCache.getWidgetWord(context).first
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Cài đặt",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Tùy chỉnh chủ đề, lịch nhắc 3 lần/ngày và widget",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 1. Flashcard & session settings
            item {
                SettingsCard(title = "Giao diện Flashcards & phiên học") {
                    Text(
                        text = "Thứ tự hiển thị nghĩa ở mặt sau:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MeaningOrder.entries.forEach { order ->
                            val selected = meaningOrder == order
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateMeaningOrder(order) },
                                label = { Text(order.labelVi) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Số từ tối đa mỗi phiên ôn (kiểu Anki):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            10 to "10 từ",
                            20 to "20 từ",
                            30 to "30 từ",
                            50 to "50 từ",
                            0 to "Không giới hạn"
                        ).forEach { (limit, label) ->
                            val selected = reviewSessionLimit == limit
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateReviewSessionLimit(limit) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }

            // 2. Anime & custom background theme
            item {
                SettingsCard(title = "Hình nền App & Widget") {
                    Text(
                        text = "Chọn nền anime có sẵn hoặc tải ảnh bất kỳ từ máy làm nền chung cho cả app và widget.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BgPreviewTile(
                            label = "Mặc định",
                            model = null,
                            selected = appBgTheme == AppBgTheme.NONE,
                            onClick = { onUpdateAppBgTheme(AppBgTheme.NONE) },
                            modifier = Modifier.weight(1f)
                        )
                        BgPreviewTile(
                            label = "Fantasy",
                            model = R.drawable.bg_anime_fantasy,
                            selected = appBgTheme == AppBgTheme.FANTASY,
                            onClick = { onUpdateAppBgTheme(AppBgTheme.FANTASY) },
                            modifier = Modifier.weight(1f)
                        )
                        BgPreviewTile(
                            label = "City Vibe",
                            model = R.drawable.bg_anime_city,
                            selected = appBgTheme == AppBgTheme.CITY_VIBE,
                            onClick = { onUpdateAppBgTheme(AppBgTheme.CITY_VIBE) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    val customFile = remember(customBgVersion) { LocalWidgetCache.getCustomBgFile(context) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { imagePickerLauncher.launch("image/*") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (customFile != null) "Đổi ảnh tự chọn" else "Chọn ảnh anime từ máy")
                        }
                        if (customFile != null) {
                            FilterChip(
                                selected = appBgTheme == AppBgTheme.CUSTOM,
                                onClick = { onUpdateAppBgTheme(AppBgTheme.CUSTOM) },
                                label = { Text("Dùng ảnh") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }

            // 3. Topics preference
            item {
                SettingsCard(title = "Chủ đề từ vựng ưu tiên") {
                    Text(
                        text = "Từ nhắc nhở hằng ngày và widget sẽ ưu tiên chọn ngẫu nhiên từ các chủ đề này.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    var newTopicName by remember { mutableStateOf("") }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availableTopics.forEach { topic ->
                            val selected = topic in preferences.selectedTopics
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onUpdatePreferences { current ->
                                        val next = if (selected) {
                                            if (current.selectedTopics.size > 1) {
                                                current.selectedTopics - topic
                                            } else current.selectedTopics
                                        } else {
                                            (current.selectedTopics + topic).distinct().take(20)
                                        }
                                        current.copy(selectedTopics = next)
                                    }
                                },
                                label = { Text(topic) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newTopicName,
                            onValueChange = { newTopicName = it.take(40) },
                            placeholder = { Text("Thêm chủ đề tự đặt (VD: IELTS)...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val clean = newTopicName.trim()
                                if (clean.isNotEmpty()) {
                                    onAddCustomTopic(clean)
                                    newTopicName = ""
                                }
                            },
                            enabled = newTopicName.isNotBlank(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Thêm")
                        }
                    }
                }
            }

            // 2. Words per reminder stepper
            item {
                SettingsCard(title = "Số lượng từ mỗi lần nhắc") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${preferences.wordsPerReminder} từ / thông báo",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Tương đương ~${preferences.wordsPerReminder * 3} lượt ôn nhanh mỗi ngày",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    onUpdatePreferences {
                                        it.copy(wordsPerReminder = (it.wordsPerReminder - 1).coerceAtLeast(1))
                                    }
                                },
                                enabled = preferences.wordsPerReminder > 1,
                                modifier = Modifier.testTag("decrease_word_count_button")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Giảm số từ")
                            }
                            Text(
                                text = "${preferences.wordsPerReminder}",
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(
                                onClick = {
                                    onUpdatePreferences {
                                        it.copy(wordsPerReminder = (it.wordsPerReminder + 1).coerceAtMost(10))
                                    }
                                },
                                enabled = preferences.wordsPerReminder < 10,
                                modifier = Modifier.testTag("increase_word_count_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tăng số từ")
                            }
                        }
                    }
                }
            }

            // 3. Daily 3x reminder schedule
            item {
                SettingsCard(title = "Lịch nhắc nhở hằng ngày") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text("Bật thông báo đẩy", style = MaterialTheme.typography.titleSmall)
                        }
                        Switch(
                            checked = preferences.remindersEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!granted) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        return@Switch
                                    }
                                }
                                onUpdatePreferences { it.copy(remindersEnabled = enabled) }
                            },
                            modifier = Modifier.testTag("master_reminder_switch")
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    // Number of daily reminders stepper (1..10)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Số lần nhắc mỗi ngày",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    if (reminderSlots.size > 1) {
                                        onUpdateReminderSlots(reminderSlots.dropLast(1))
                                    }
                                },
                                enabled = reminderSlots.size > 1
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Giảm số lần nhắc")
                            }
                            Text(
                                text = "${reminderSlots.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                            IconButton(
                                onClick = {
                                    if (reminderSlots.size < 10) {
                                        val lastHour = reminderSlots.lastOrNull()?.hour ?: 8
                                        val nextHour = (lastHour + 3) % 24
                                        onUpdateReminderSlots(
                                            reminderSlots + ReminderTimeSlot(
                                                id = reminderSlots.size + 1,
                                                hour = nextHour,
                                                minute = 0,
                                                enabled = true
                                            )
                                        )
                                    }
                                },
                                enabled = reminderSlots.size < 10
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Thêm mốc giờ nhắc")
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // Dynamic list of clickable clock slots (1 row per reminder)
                    reminderSlots.forEachIndexed { idx, slot ->
                        TimeSlotRow(
                            icon = Icons.Rounded.Schedule,
                            label = "Lần ${idx + 1}",
                            time = formatClock(slot.hour, slot.minute),
                            checked = slot.enabled,
                            enabled = preferences.remindersEnabled,
                            showRemove = reminderSlots.size > 1,
                            onPickTime = { editingSlotIndex = idx },
                            onToggle = { v ->
                                val next = reminderSlots.mapIndexed { i, s ->
                                    if (i == idx) s.copy(enabled = v) else s
                                }
                                onUpdateReminderSlots(next)
                            },
                            onRemove = {
                                onUpdateReminderSlots(reminderSlots.filterIndexed { i, _ -> i != idx })
                            }
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = { requestOrSendTestNotification() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_test_notification_button")
                    ) {
                        Text("Gửi thử thông báo ngay")
                    }
                }
            }

            // 4. Home screen widget
            item {
                SettingsCard(title = "Widget màn hình chính") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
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
                                        text = widgetPreview.topic,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Icon(
                                    Icons.Rounded.Widgets,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = widgetPreview.word,
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = LoraFontFamily),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = widgetPreview.meaningVi,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = "Chủ đề hiển thị trên widget:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val allSelected = widgetTopics.isEmpty()
                        FilterChip(
                            selected = allSelected,
                            onClick = { onUpdateWidgetTopics(emptyList()) },
                            label = { Text("Tất cả") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                        availableTopics.forEach { topic ->
                            val selected = topic in widgetTopics
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) widgetTopics - topic else (widgetTopics + topic).distinct()
                                    onUpdateWidgetTopics(next)
                                },
                                label = { Text(topic) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    var widgetRotateMinutes by remember {
                        mutableStateOf(LocalWidgetCache.getWidgetRotateMinutes(context))
                    }
                    Text(
                        text = "Tự đổi từ mới sau:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            0 to "Tắt",
                            15 to "15p",
                            30 to "30p",
                            60 to "1 giờ",
                            120 to "2 giờ"
                        ).forEach { (mins, label) ->
                            val selected = widgetRotateMinutes == mins
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    widgetRotateMinutes = mins
                                    LocalWidgetCache.saveWidgetRotateMinutes(context, mins)
                                    VocabWidgetProvider.scheduleAutoRotate(context)
                                    onShowMessage(
                                        if (mins == 0) "Đã tắt tự động đổi từ trên widget."
                                        else "Widget sẽ tự đổi từ sau mỗi $label."
                                    )
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { pinWidgetToHome() },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pin_widget_button")
                        ) {
                            Text("Ghim widget", style = MaterialTheme.typography.labelMedium)
                        }
                        OutlinedButton(
                            onClick = onRefreshWidget,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Đổi từ", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // 5. Speech rate + Starter pack
            item {
                SettingsCard(title = "Phát âm & dữ liệu") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tốc độ đọc tiếng Anh", style = MaterialTheme.typography.titleSmall)
                        IconButton(onClick = onSpeakSample) {
                            Icon(
                                Icons.Rounded.VolumeUp,
                                contentDescription = "Nghe thử tốc độ đọc",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.75 to "Chậm", 0.95 to "Chuẩn", 1.1 to "Tự nhiên").forEach { (rate, label) ->
                            val selected = kotlin.math.abs(preferences.speechRate - rate) < 0.06
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdatePreferences { it.copy(speechRate = rate) } },
                                label = { Text(label) }
                            )
                        }
                    }
                    if (!hasGoogleTts) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Từ đơn đã ưu tiên giọng người bản xứ online. Để đọc câu ví dụ chuẩn hơn, cài thêm \"Speech Recognition & Synthesis\" của Google.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )

                    OutlinedButton(
                        onClick = onSeedStarterDeck,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.LibraryAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Thêm bộ 9 từ mẫu theo chủ đề")
                    }
                }
            }

            // 6. App Update card
            item {
                SettingsCard(title = "Cập nhật ứng dụng") {
                    Text(
                        text = "Bản đang cài: $currentBuildCommit",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onCheckUpdate,
                        enabled = !isCheckingUpdate,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("check_update_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isCheckingUpdate) "Đang kiểm tra..." else "Kiểm tra bản mới trên GitHub")
                    }
                }
            }

            // 7. Account card
            item {
                SettingsCard(title = "Tài khoản Google") {
                    Text(
                        text = userDisplayName?.takeIf { it.isNotBlank() } ?: "Người học LingoDeck",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!userEmail.isNullOrBlank()) {
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Đăng xuất")
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // Material 3 Time Picker Dialog for any custom reminder slot
    val activeIdx = editingSlotIndex
    val activeSlot = activeIdx?.let { reminderSlots.getOrNull(it) }
    if (activeIdx != null && activeSlot != null) {
        val pickerState = rememberTimePickerState(
            initialHour = activeSlot.hour,
            initialMinute = activeSlot.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { editingSlotIndex = null },
            title = { Text("Giờ nhắc lần ${activeIdx + 1}") },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = reminderSlots.mapIndexed { i, s ->
                            if (i == activeIdx) s.copy(hour = pickerState.hour, minute = pickerState.minute) else s
                        }
                        onUpdateReminderSlots(updated)
                        editingSlotIndex = null
                    }
                ) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingSlotIndex = null }) {
                    Text("Hủy")
                }
            }
        )
    }
}

@Composable
private fun BgPreviewTile(
    label: String,
    model: Any?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (model != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(model)
                        .crossfade(true)
                        .build(),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                )
            }
            if (selected) {
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (model != null) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun TimeSlotRow(
    icon: ImageVector,
    label: String,
    time: String,
    checked: Boolean,
    enabled: Boolean,
    showRemove: Boolean = false,
    onPickTime: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled && checked) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TextButton(
                onClick = onPickTime,
                enabled = enabled
            ) {
                Text(
                    text = time,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
                )
            }
            Switch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onToggle
            )
            if (showRemove) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Xóa mốc giờ",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

private fun formatClock(hour: Int, minute: Int): String =
    String.format(java.util.Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
