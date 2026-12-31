package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppReleaseInfo
import com.example.core.AppUpdateChecker
import com.example.core.TtsSpeaker
import com.example.data.AiPracticeRepository
import com.example.data.AiWordRepository
import com.example.data.AppBgTheme
import com.example.data.LocalWidgetCache
import com.example.data.MeaningOrder
import com.example.data.PracticeCache
import com.example.data.ReminderTimeSlot
import com.example.data.VocabStore
import com.example.domain.SrsEngine
import com.example.model.AiWordDraft
import com.example.model.PracticeLesson
import com.example.model.PracticeLevel
import com.example.model.PracticeMode
import com.example.model.ReviewRating
import com.example.model.UserPreferences
import com.example.model.VocabWord
import com.example.notifications.ReminderScheduler
import com.example.widget.VocabWidgetProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

sealed interface AiEnrichState {
    data object Idle : AiEnrichState
    data object Loading : AiEnrichState
    data class Success(val draft: AiWordDraft) : AiEnrichState
    data class Error(val message: String) : AiEnrichState
}

sealed interface AiBatchState {
    data object Idle : AiBatchState
    data object Loading : AiBatchState
    data class Success(val drafts: List<AiWordDraft>) : AiBatchState
    data class Error(val message: String) : AiBatchState
}

sealed interface PracticeGenState {
    data object Idle : PracticeGenState
    data object Loading : PracticeGenState
    data class Success(val lesson: PracticeLesson) : PracticeGenState
    data class Error(val message: String) : PracticeGenState
}

data class PlaybackProgress(
    val lessonId: String = "",
    val isPlaying: Boolean = false,
    val current: Int = 0,
    val total: Int = 0
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class Available(val release: AppReleaseInfo) : AppUpdateState
    data class UpToDate(val currentCommit: String) : AppUpdateState
}

class LingoViewModel(
    private val appContext: Context,
    private val userId: String,
    private val vocabStore: VocabStore,
    private val aiWordRepository: AiWordRepository,
    private val aiPracticeRepository: AiPracticeRepository = AiPracticeRepository(),
) : ViewModel() {

    private val ttsSpeaker = TtsSpeaker(appContext)

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _aiEnrichState = MutableStateFlow<AiEnrichState>(AiEnrichState.Idle)
    val aiEnrichState: StateFlow<AiEnrichState> = _aiEnrichState.asStateFlow()

    private val _aiBatchState = MutableStateFlow<AiBatchState>(AiBatchState.Idle)
    val aiBatchState: StateFlow<AiBatchState> = _aiBatchState.asStateFlow()

    private val _practiceGenState = MutableStateFlow<PracticeGenState>(PracticeGenState.Idle)
    val practiceGenState: StateFlow<PracticeGenState> = _practiceGenState.asStateFlow()

    private val _practiceLessons = MutableStateFlow(PracticeCache.loadLessons(appContext))
    val practiceLessons: StateFlow<List<PracticeLesson>> = _practiceLessons.asStateFlow()

    private val _playbackProgress = MutableStateFlow(PlaybackProgress())
    val playbackProgress: StateFlow<PlaybackProgress> = _playbackProgress.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _shuffleSeed = MutableStateFlow(System.currentTimeMillis())
    val shuffleSeed: StateFlow<Long> = _shuffleSeed.asStateFlow()

    private val _reminderSlots = MutableStateFlow(LocalWidgetCache.getCustomSlots(appContext))
    val reminderSlots: StateFlow<List<ReminderTimeSlot>> = _reminderSlots.asStateFlow()

    private val _meaningOrder = MutableStateFlow(LocalWidgetCache.getMeaningOrder(appContext))
    val meaningOrder: StateFlow<MeaningOrder> = _meaningOrder.asStateFlow()

    private val _reviewSessionLimit = MutableStateFlow(LocalWidgetCache.getReviewSessionLimit(appContext))
    val reviewSessionLimit: StateFlow<Int> = _reviewSessionLimit.asStateFlow()

    private val _widgetTopics = MutableStateFlow(LocalWidgetCache.getWidgetTopics(appContext))
    val widgetTopics: StateFlow<List<String>> = _widgetTopics.asStateFlow()

    private val _appBgTheme = MutableStateFlow(LocalWidgetCache.getAppBgTheme(appContext))
    val appBgTheme: StateFlow<AppBgTheme> = _appBgTheme.asStateFlow()

    private val _customBgVersion = MutableStateFlow(LocalWidgetCache.getCustomBgVersion(appContext))
    val customBgVersion: StateFlow<Long> = _customBgVersion.asStateFlow()

    val wordsState: StateFlow<DataUiState<List<VocabWord>>> = vocabStore.observeWords()
        .map<List<VocabWord>, DataUiState<List<VocabWord>>> { words ->
            val currentPrefs = (preferencesState.value as? DataUiState.Success)?.data
                ?: UserPreferences(userId = userId)
            LocalWidgetCache.saveWords(appContext, words, currentPrefs.selectedTopics)
            VocabWidgetProvider.refreshAllWidgets(appContext)
            DataUiState.Success(words)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(DataUiState.Error(rootError.message ?: "Không thể tải danh sách từ vựng."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DataUiState.Loading
        )

    val preferencesState: StateFlow<DataUiState<UserPreferences>> = vocabStore.observePreferences()
        .map<UserPreferences?, DataUiState<UserPreferences>> { prefs ->
            val resolved = prefs ?: UserPreferences(userId = userId)
            LocalWidgetCache.saveReminderConfig(appContext, resolved)
            ReminderScheduler.scheduleAll(appContext, LocalWidgetCache.getReminderConfig(appContext))
            val currentWords = (wordsState.value as? DataUiState.Success)?.data
            if (currentWords != null) {
                LocalWidgetCache.saveWords(appContext, currentWords, resolved.selectedTopics)
                VocabWidgetProvider.refreshAllWidgets(appContext)
            }
            DataUiState.Success(resolved)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(DataUiState.Error(rootError.message ?: "Không thể tải cài đặt."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DataUiState.Loading
        )

    init {
        viewModelScope.launch {
            vocabStore.ensurePreferences()
        }
        checkForAppUpdate(manual = false)
    }

    fun checkForAppUpdate(manual: Boolean = true) {
        if (_updateState.value is AppUpdateState.Checking) return
        viewModelScope.launch {
            _updateState.value = AppUpdateState.Checking
            val result = AppUpdateChecker.checkLatestRelease()
            result.fold(
                onSuccess = { release ->
                    if (release.hasUpdate) {
                        _updateState.value = AppUpdateState.Available(release)
                    } else {
                        _updateState.value = AppUpdateState.UpToDate(AppUpdateChecker.currentBuildCommit())
                        if (manual) {
                            _toastMessage.tryEmit("Bạn đang dùng bản mới nhất (${AppUpdateChecker.currentBuildCommit()}).")
                        }
                    }
                },
                onFailure = { error ->
                    _updateState.value = AppUpdateState.Idle
                    if (manual) {
                        _toastMessage.tryEmit(error.message ?: "Không thể kiểm tra bản cập nhật.")
                    }
                }
            )
        }
    }

    fun dismissUpdateDialog() {
        _updateState.value = AppUpdateState.Idle
    }

    fun speak(text: String) {
        val prefs = (preferencesState.value as? DataUiState.Success)?.data
        val rate = (prefs?.speechRate ?: 0.95).toFloat()
        _playbackProgress.value = PlaybackProgress()
        ttsSpeaker.speak(text, rate)
    }

    fun playPracticeAudio(lessonId: String, text: String, rate: Float) {
        _playbackProgress.value = PlaybackProgress(lessonId = lessonId, isPlaying = true, current = 0, total = 0)
        ttsSpeaker.speakLong(
            text = text,
            rate = rate,
            onProgress = { current, total ->
                _playbackProgress.value = PlaybackProgress(
                    lessonId = lessonId,
                    isPlaying = true,
                    current = current,
                    total = total
                )
            },
            onDone = {
                _playbackProgress.value = PlaybackProgress()
            }
        )
    }

    fun stopPracticeAudio() {
        ttsSpeaker.stop()
        _playbackProgress.value = PlaybackProgress()
    }

    fun clearPracticeGenState() {
        _practiceGenState.value = PracticeGenState.Idle
    }

    fun generatePracticeLesson(mode: PracticeMode, topic: String, level: PracticeLevel) {
        stopPracticeAudio()
        viewModelScope.launch {
            _practiceGenState.value = PracticeGenState.Loading
            val result = when (mode) {
                PracticeMode.READING -> aiPracticeRepository.generateReadingLesson(topic, level)
                PracticeMode.LISTENING -> aiPracticeRepository.generateListeningLesson(topic, level)
            }
            result.fold(
                onSuccess = { lesson ->
                    _practiceLessons.value = PracticeCache.saveLesson(appContext, lesson)
                    _practiceGenState.value = PracticeGenState.Success(lesson)
                },
                onFailure = { error ->
                    _practiceGenState.value = PracticeGenState.Error(
                        error.message ?: "Không thể tạo bài luyện tập lúc này."
                    )
                }
            )
        }
    }

    fun deletePracticeLesson(lessonId: String) {
        if (_playbackProgress.value.lessonId == lessonId) {
            stopPracticeAudio()
        }
        _practiceLessons.value = PracticeCache.deleteLesson(appContext, lessonId)
        _toastMessage.tryEmit("Đã xóa bài đã lưu.")
    }

    fun reshuffleDailyBatch() {
        _shuffleSeed.value = System.currentTimeMillis()
    }

    fun resetAiState() {
        _aiEnrichState.value = AiEnrichState.Idle
        _aiBatchState.value = AiBatchState.Idle
    }

    private fun currentAvailableTopics(): List<String> {
        val currentPrefs = (preferencesState.value as? DataUiState.Success)?.data
        val currentWords = (wordsState.value as? DataUiState.Success)?.data.orEmpty()
        return (
            com.example.model.DEFAULT_TOPICS +
                currentPrefs?.selectedTopics.orEmpty() +
                currentWords.map { it.topic }
            )
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun enrichWithAi(
        wordInput: String,
        meaningHint: String,
        preferredTopic: String,
        lockedTopic: String? = null
    ) {
        val availableTopics = currentAvailableTopics()
        viewModelScope.launch {
            _aiEnrichState.value = AiEnrichState.Loading
            val result = aiWordRepository.enrichWord(
                wordInput = wordInput,
                meaningHint = meaningHint,
                preferredTopic = preferredTopic,
                availableTopics = availableTopics,
                lockedTopic = lockedTopic
            )
            result.fold(
                onSuccess = { draft -> _aiEnrichState.value = AiEnrichState.Success(draft) },
                onFailure = { error ->
                    _aiEnrichState.value = AiEnrichState.Error(
                        error.message ?: "Không thể tự động điền từ với AI."
                    )
                }
            )
        }
    }

    fun enrichBatchWithAi(rawText: String, lockedTopic: String? = null) {
        val availableTopics = currentAvailableTopics()
        viewModelScope.launch {
            _aiBatchState.value = AiBatchState.Loading
            val result = aiWordRepository.enrichWordsBatch(
                rawText = rawText,
                availableTopics = availableTopics,
                lockedTopic = lockedTopic
            )
            result.fold(
                onSuccess = { drafts -> _aiBatchState.value = AiBatchState.Success(drafts) },
                onFailure = { error ->
                    _aiBatchState.value = AiBatchState.Error(
                        error.message ?: "Không thể tổng hợp danh sách từ bằng AI."
                    )
                }
            )
        }
    }

    fun saveBatchWords(drafts: List<AiWordDraft>, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = vocabStore.addWordsBatch(drafts)
            _isSaving.value = false
            result.fold(
                onSuccess = { count ->
                    _toastMessage.tryEmit("Đã lưu $count từ mới vào bộ thẻ!")
                    _aiBatchState.value = AiBatchState.Idle
                    onSaved()
                },
                onFailure = { e ->
                    _toastMessage.tryEmit(e.message ?: "Lưu danh sách từ thất bại.")
                }
            )
        }
    }

    fun addCustomTopic(rawTopic: String) {
        val clean = rawTopic.trim().take(40)
        if (clean.isEmpty()) {
            _toastMessage.tryEmit("Vui lòng nhập tên chủ đề.")
            return
        }
        val current = (preferencesState.value as? DataUiState.Success)?.data
            ?: UserPreferences(userId = userId)
        if (current.selectedTopics.any { it.equals(clean, ignoreCase = true) }) {
            _toastMessage.tryEmit("Chủ đề \"$clean\" đã có trong danh sách ưu tiên.")
            return
        }
        if (current.selectedTopics.size >= 20) {
            _toastMessage.tryEmit("Tối đa 20 chủ đề ưu tiên.")
            return
        }
        updatePreferences { it.copy(selectedTopics = (it.selectedTopics + clean).distinct().take(20)) }
        _toastMessage.tryEmit("Đã thêm chủ đề \"$clean\".")
    }

    fun saveNewWord(
        word: String,
        phonetic: String,
        partOfSpeech: String,
        meaningVi: String,
        simpleDefinitionEn: String,
        exampleEn: String,
        exampleVi: String,
        synonyms: List<String>,
        memoryTipVi: String,
        topic: String,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = vocabStore.addWord(
                word = word,
                phonetic = phonetic,
                partOfSpeech = partOfSpeech,
                meaningVi = meaningVi,
                simpleDefinitionEn = simpleDefinitionEn,
                exampleEn = exampleEn,
                exampleVi = exampleVi,
                synonyms = synonyms,
                memoryTipVi = memoryTipVi,
                topic = topic
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _toastMessage.tryEmit("Đã lưu từ \"$word\" vào bộ thẻ.")
                    _aiEnrichState.value = AiEnrichState.Idle
                    onSaved()
                },
                onFailure = { e ->
                    _toastMessage.tryEmit(e.message ?: "Lưu từ thất bại.")
                }
            )
        }
    }

    fun updateWord(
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
        topic: String,
        onUpdated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = vocabStore.updateWordContent(
                wordId = wordId,
                word = word,
                phonetic = phonetic,
                partOfSpeech = partOfSpeech,
                meaningVi = meaningVi,
                simpleDefinitionEn = simpleDefinitionEn,
                exampleEn = exampleEn,
                exampleVi = exampleVi,
                synonyms = synonyms,
                memoryTipVi = memoryTipVi,
                topic = topic
            )
            _isSaving.value = false
            result.fold(
                onSuccess = {
                    _toastMessage.tryEmit("Đã cập nhật \"$word\".")
                    onUpdated()
                },
                onFailure = { e ->
                    _toastMessage.tryEmit(e.message ?: "Cập nhật thất bại.")
                }
            )
        }
    }

    fun deleteWord(word: VocabWord) {
        viewModelScope.launch {
            val result = vocabStore.deleteWord(word.id)
            result.fold(
                onSuccess = { _toastMessage.tryEmit("Đã xóa \"${word.word}\".") },
                onFailure = { e -> _toastMessage.tryEmit(e.message ?: "Không thể xóa từ này.") }
            )
        }
    }

    fun submitReview(word: VocabWord, rating: ReviewRating) {
        viewModelScope.launch {
            val srsUpdate = SrsEngine.calculateNext(word, rating)
            val result = vocabStore.recordReview(word.id, srsUpdate)
            result.fold(
                onSuccess = {
                    bumpStreakIfNeeded()
                },
                onFailure = { e ->
                    _toastMessage.tryEmit(e.message ?: "Không thể lưu kết quả ôn tập.")
                }
            )
        }
    }

    private suspend fun bumpStreakIfNeeded() {
        val current = (preferencesState.value as? DataUiState.Success)?.data ?: return
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        val today = sdf.format(cal.time)
        if (current.lastStudyDay == today) return

        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = sdf.format(cal.time)
        val nextStreak = if (current.lastStudyDay == yesterday) {
            current.streakCount + 1
        } else {
            1
        }
        vocabStore.updatePreferences(
            current.copy(
                streakCount = nextStreak,
                lastStudyDay = today
            )
        )
    }

    fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
        val current = (preferencesState.value as? DataUiState.Success)?.data
            ?: UserPreferences(userId = userId)
        val updated = transform(current)
        LocalWidgetCache.saveReminderConfig(appContext, updated)
        ReminderScheduler.scheduleAll(appContext, LocalWidgetCache.getReminderConfig(appContext))
        viewModelScope.launch {
            val result = vocabStore.updatePreferences(updated)
            result.onFailure { e ->
                _toastMessage.tryEmit(e.message ?: "Không thể lưu cài đặt.")
            }
        }
    }

    fun seedStarterDeck() {
        viewModelScope.launch {
            val existing = (wordsState.value as? DataUiState.Success)?.data.orEmpty()
            _isSaving.value = true
            val result = vocabStore.seedStarterWords(existing)
            _isSaving.value = false
            result.fold(
                onSuccess = { count ->
                    if (count > 0) {
                        _toastMessage.tryEmit("Đã thêm $count từ mẫu theo nhiều chủ đề!")
                    } else {
                        _toastMessage.tryEmit("Bạn đã có đủ toàn bộ từ mẫu rồi.")
                    }
                },
                onFailure = { e ->
                    _toastMessage.tryEmit(e.message ?: "Không thể thêm từ mẫu.")
                }
            )
        }
    }

    fun updateReminderSlots(slots: List<ReminderTimeSlot>) {
        val clean = slots.take(10).mapIndexed { index, slot ->
            slot.copy(
                id = index + 1,
                hour = slot.hour.coerceIn(0, 23),
                minute = slot.minute.coerceIn(0, 59)
            )
        }
        if (clean.isEmpty()) return
        _reminderSlots.value = clean
        LocalWidgetCache.saveCustomSlots(appContext, clean)
        ReminderScheduler.scheduleAll(appContext, LocalWidgetCache.getReminderConfig(appContext))
    }

    fun sendTestNotification() {
        val shown = ReminderScheduler.showVocabularyNotification(appContext, "Ôn tập nhanh")
        if (shown) {
            _toastMessage.tryEmit("Đã gửi thông báo ôn tập mẫu.")
        } else {
            _toastMessage.tryEmit("Vui lòng cấp quyền thông báo để nhận lời nhắc.")
        }
    }

    fun updateMeaningOrder(order: MeaningOrder) {
        _meaningOrder.value = order
        LocalWidgetCache.saveMeaningOrder(appContext, order)
    }

    fun updateReviewSessionLimit(limit: Int) {
        val safe = if (limit <= 0) 0 else limit.coerceIn(5, 200)
        _reviewSessionLimit.value = safe
        LocalWidgetCache.saveReviewSessionLimit(appContext, safe)
    }

    fun updateWidgetTopics(topics: List<String>) {
        val clean = topics.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        _widgetTopics.value = clean
        LocalWidgetCache.saveWidgetTopics(appContext, clean)
        VocabWidgetProvider.refreshAllWidgets(appContext)
    }

    fun updateAppBgTheme(theme: AppBgTheme) {
        if (theme == AppBgTheme.CUSTOM && LocalWidgetCache.getCustomBgFile(appContext) == null) {
            _toastMessage.tryEmit("Hãy chọn một ảnh từ thư viện trước.")
            return
        }
        _appBgTheme.value = theme
        LocalWidgetCache.saveAppBgTheme(appContext, theme)
        VocabWidgetProvider.refreshAllWidgets(appContext)
    }

    fun setCustomBackground(uri: Uri) {
        viewModelScope.launch {
            val ok = LocalWidgetCache.saveCustomBgFromUri(appContext, uri)
            if (ok) {
                _customBgVersion.value = LocalWidgetCache.getCustomBgVersion(appContext)
                _appBgTheme.value = AppBgTheme.CUSTOM
                VocabWidgetProvider.refreshAllWidgets(appContext)
                _toastMessage.tryEmit("Đã áp dụng ảnh nền cho app & widget!")
            } else {
                _toastMessage.tryEmit("Không thể đọc ảnh đã chọn.")
            }
        }
    }

    fun refreshWidgetNow() {
        val currentWords = (wordsState.value as? DataUiState.Success)?.data.orEmpty()
        val currentPrefs = (preferencesState.value as? DataUiState.Success)?.data
            ?: UserPreferences(userId = userId)
        LocalWidgetCache.saveWords(appContext, currentWords, currentPrefs.selectedTopics)
        LocalWidgetCache.advanceWidgetIndex(appContext)
        VocabWidgetProvider.refreshAllWidgets(appContext)
        _toastMessage.tryEmit("Đã chuyển từ tiếp theo trên widget.")
    }

    fun prepareForSignOut() {
        LocalWidgetCache.clearOnSignOut(appContext)
        VocabWidgetProvider.refreshAllWidgets(appContext)
    }

    override fun onCleared() {
        ttsSpeaker.release()
        super.onCleared()
    }
}
