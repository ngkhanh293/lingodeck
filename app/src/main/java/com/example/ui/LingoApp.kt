package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.AppUpdateChecker
import com.example.core.signOut
import com.example.data.AiWordRepository
import com.example.data.AppBgTheme
import com.example.data.LocalWidgetCache
import com.example.data.VocabRepository
import com.example.model.DEFAULT_TOPICS
import com.example.model.UserPreferences
import com.example.model.VocabWord
import com.example.viewmodel.AppUpdateState
import com.example.viewmodel.DataUiState
import com.example.viewmodel.LingoViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

enum class MainTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME(R.string.tab_today, Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    REVIEW(R.string.tab_review, Icons.Rounded.Style, Icons.Outlined.Style, "nav_review"),
    PRACTICE(R.string.tab_practice, Icons.Rounded.Headphones, Icons.Outlined.Headphones, "nav_practice"),
    LIBRARY(R.string.tab_library, Icons.Rounded.Book, Icons.Outlined.Book, "nav_library"),
    SETTINGS(R.string.tab_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

@Composable
fun LingoApp(openReviewOnStart: Boolean = false) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            AuthenticatedShell(
                userId = user.uid,
                userEmail = user.email,
                userDisplayName = user.displayName,
                openReviewOnStart = openReviewOnStart
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    userId: String,
    userEmail: String?,
    userDisplayName: String?,
    openReviewOnStart: Boolean
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: LingoViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                LingoViewModel(
                    appContext = appContext,
                    userId = userId,
                    vocabStore = VocabRepository(appContext, userId),
                    aiWordRepository = AiWordRepository()
                )
            }
        }
    )

    val wordsState by vm.wordsState.collectAsStateWithLifecycle()
    val preferencesState by vm.preferencesState.collectAsStateWithLifecycle()
    val aiEnrichState by vm.aiEnrichState.collectAsStateWithLifecycle()
    val aiBatchState by vm.aiBatchState.collectAsStateWithLifecycle()
    val practiceGenState by vm.practiceGenState.collectAsStateWithLifecycle()
    val practiceLessons by vm.practiceLessons.collectAsStateWithLifecycle()
    val playbackProgress by vm.playbackProgress.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val isSaving by vm.isSaving.collectAsStateWithLifecycle()
    val shuffleSeed by vm.shuffleSeed.collectAsStateWithLifecycle()
    val reminderSlots by vm.reminderSlots.collectAsStateWithLifecycle()
    val meaningOrder by vm.meaningOrder.collectAsStateWithLifecycle()
    val reviewSessionLimit by vm.reviewSessionLimit.collectAsStateWithLifecycle()
    val widgetTopics by vm.widgetTopics.collectAsStateWithLifecycle()
    val appBgTheme by vm.appBgTheme.collectAsStateWithLifecycle()
    val customBgVersion by vm.customBgVersion.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var currentTab by remember { mutableStateOf(if (openReviewOnStart) MainTab.REVIEW else MainTab.HOME) }
    LaunchedEffect(openReviewOnStart) {
        if (openReviewOnStart) currentTab = MainTab.REVIEW
    }
    LaunchedEffect(currentTab) {
        if (currentTab != MainTab.PRACTICE) {
            vm.stopPracticeAudio()
        }
    }

    var showAddSheet by remember { mutableStateOf(false) }
    var addSheetInitialTopic by remember { mutableStateOf(DEFAULT_TOPICS.first()) }
    var editingWord by remember { mutableStateOf<VocabWord?>(null) }
    var selectedDetailWord by remember { mutableStateOf<VocabWord?>(null) }

    // Return to Home tab on back press from secondary tabs
    BackHandler(enabled = currentTab != MainTab.HOME) {
        currentTab = MainTab.HOME
    }

    val words = (wordsState as? DataUiState.Success)?.data.orEmpty()
    val prefs = (preferencesState as? DataUiState.Success)?.data ?: UserPreferences(userId = userId)
    val availableTopics = remember(prefs.selectedTopics, words) {
        (DEFAULT_TOPICS + prefs.selectedTopics + words.map { it.topic })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val bgModel: Any? = remember(appBgTheme, customBgVersion) {
        when (appBgTheme) {
            AppBgTheme.NONE -> null
            AppBgTheme.FANTASY -> R.drawable.bg_anime_fantasy
            AppBgTheme.CITY_VIBE -> R.drawable.bg_anime_city
            AppBgTheme.CUSTOM -> LocalWidgetCache.getCustomBgFile(appContext)?.let { file ->
                ImageRequest.Builder(appContext)
                    .data(file)
                    .memoryCacheKey("custom_bg_$customBgVersion")
                    .diskCacheKey("custom_bg_$customBgVersion")
                    .build()
            }
        }
    }
    val hasCustomBackground = bgModel != null
    val isDark = isSystemInDarkTheme()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (bgModel != null) {
            AsyncImage(
                model = bgModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Soft scrim so cards and text stay crisp and readable over anime art
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isDark) Color(0xFF0E1418).copy(alpha = 0.56f)
                        else Color(0xFFF7F4EE).copy(alpha = 0.42f)
                    )
            )
        }

        Scaffold(
            containerColor = if (hasCustomBackground) Color.Transparent else MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (currentTab == MainTab.LIBRARY || currentTab == MainTab.HOME) {
                    FloatingActionButton(
                        onClick = {
                            editingWord = null
                            addSheetInitialTopic = DEFAULT_TOPICS.first()
                            vm.resetAiState()
                            showAddSheet = true
                        },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.testTag("fab_add_word")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.action_add_word))
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = if (hasCustomBackground) {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (val state = wordsState) {
                        is DataUiState.Loading -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }

                        is DataUiState.Error -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = state.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        is DataUiState.Success -> {
                            when (currentTab) {
                                MainTab.HOME -> HomeScreen(
                                    words = words,
                                    preferences = prefs,
                                    shuffleSeed = shuffleSeed,
                                    onReshuffle = { vm.reshuffleDailyBatch() },
                                    onStartReview = { currentTab = MainTab.REVIEW },
                                    onOpenAddWord = {
                                        editingWord = null
                                        addSheetInitialTopic = DEFAULT_TOPICS.first()
                                        vm.resetAiState()
                                        showAddSheet = true
                                    },
                                    onSeedStarterDeck = { vm.seedStarterDeck() },
                                    onSpeak = { vm.speak(it) },
                                    onSendTestNotification = { vm.sendTestNotification() },
                                    onRefreshWidget = { vm.refreshWidgetNow() },
                                    onOpenSettings = { currentTab = MainTab.SETTINGS },
                                    onWordClick = { selectedDetailWord = it },
                                    isSaving = isSaving
                                )

                                MainTab.REVIEW -> ReviewScreen(
                                    words = words,
                                    meaningOrder = meaningOrder,
                                    sessionLimit = reviewSessionLimit,
                                    onReview = { word, rating -> vm.submitReview(word, rating) },
                                    onSpeak = { vm.speak(it) },
                                    onOpenAddWord = {
                                        editingWord = null
                                        vm.resetAiState()
                                        showAddSheet = true
                                    },
                                    onSeedStarterDeck = { vm.seedStarterDeck() }
                                )

                                MainTab.PRACTICE -> PracticeScreen(
                                    availableTopics = availableTopics,
                                    cachedLessons = practiceLessons,
                                    genState = practiceGenState,
                                    playback = playbackProgress,
                                    onGenerate = { mode, topic, level ->
                                        vm.generatePracticeLesson(mode, topic, level)
                                    },
                                    onOpenLesson = { vm.clearPracticeGenState() },
                                    onDeleteLesson = { vm.deletePracticeLesson(it) },
                                    onSpeakShort = { vm.speak(it) },
                                    onPlayLong = { lessonId, text, rate ->
                                        vm.playPracticeAudio(lessonId, text, rate)
                                    },
                                    onStopAudio = { vm.stopPracticeAudio() },
                                    onClearActiveLesson = { vm.clearPracticeGenState() }
                                )

                                MainTab.LIBRARY -> LibraryScreen(
                                    words = words,
                                    availableTopics = availableTopics,
                                    onSpeak = { vm.speak(it) },
                                    onOpenAddWord = { topic ->
                                        editingWord = null
                                        addSheetInitialTopic = topic
                                        vm.resetAiState()
                                        showAddSheet = true
                                    },
                                    onWordClick = { selectedDetailWord = it },
                                    onSeedStarterDeck = { vm.seedStarterDeck() }
                                )

                                MainTab.SETTINGS -> SettingsScreen(
                                    userEmail = userEmail,
                                    userDisplayName = userDisplayName,
                                    preferences = prefs,
                                    reminderSlots = reminderSlots,
                                    onUpdateReminderSlots = { vm.updateReminderSlots(it) },
                                    availableTopics = availableTopics,
                                    onAddCustomTopic = { vm.addCustomTopic(it) },
                                    meaningOrder = meaningOrder,
                                    onUpdateMeaningOrder = { vm.updateMeaningOrder(it) },
                                    reviewSessionLimit = reviewSessionLimit,
                                    onUpdateReviewSessionLimit = { vm.updateReviewSessionLimit(it) },
                                    widgetTopics = widgetTopics,
                                    onUpdateWidgetTopics = { vm.updateWidgetTopics(it) },
                                    appBgTheme = appBgTheme,
                                    customBgVersion = customBgVersion,
                                    onUpdateAppBgTheme = { vm.updateAppBgTheme(it) },
                                    onPickCustomBgUri = { vm.setCustomBackground(it) },
                                    onUpdatePreferences = { vm.updatePreferences(it) },
                                    onSendTestNotification = { vm.sendTestNotification() },
                                    onRefreshWidget = { vm.refreshWidgetNow() },
                                    onSpeakSample = { vm.speak("Consistency builds lasting fluency.") },
                                    onSeedStarterDeck = { vm.seedStarterDeck() },
                                    currentBuildCommit = AppUpdateChecker.currentBuildCommit(),
                                    isCheckingUpdate = updateState is AppUpdateState.Checking,
                                    onCheckUpdate = { vm.checkForAppUpdate(manual = true) },
                                    onSignOut = {
                                        signOut(
                                            credentialManager = credentialManager,
                                            scope = scope,
                                            onBeforeSignOut = { vm.prepareForSignOut() }
                                        )
                                    },
                                    onShowMessage = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Word with AI Sheet
    if (showAddSheet) {
        val targetEdit = editingWord
        AddWordBottomSheet(
            editingWord = targetEdit,
            initialTopic = addSheetInitialTopic,
            availableTopics = availableTopics,
            onAddCustomTopic = { vm.addCustomTopic(it) },
            aiState = aiEnrichState,
            aiBatchState = aiBatchState,
            isSaving = isSaving,
            onEnrichClick = { wordInput, meaningHint, topic, lockedTopic ->
                vm.enrichWithAi(wordInput, meaningHint, topic, lockedTopic)
            },
            onEnrichBatchClick = { rawText, lockedTopic ->
                vm.enrichBatchWithAi(rawText, lockedTopic)
            },
            onSpeak = { vm.speak(it) },
            onDismiss = {
                showAddSheet = false
                editingWord = null
                vm.resetAiState()
            },
            onSaveBatch = { drafts ->
                vm.saveBatchWords(drafts) {
                    showAddSheet = false
                }
            },
            onSave = { word, phonetic, partOfSpeech, meaningVi, defEn, exEn, exVi, synonyms, tipVi, topic ->
                if (targetEdit != null) {
                    vm.updateWord(
                        wordId = targetEdit.id,
                        word = word,
                        phonetic = phonetic,
                        partOfSpeech = partOfSpeech,
                        meaningVi = meaningVi,
                        simpleDefinitionEn = defEn,
                        exampleEn = exEn,
                        exampleVi = exVi,
                        synonyms = synonyms,
                        memoryTipVi = tipVi,
                        topic = topic,
                        onUpdated = {
                            showAddSheet = false
                            editingWord = null
                        }
                    )
                } else {
                    vm.saveNewWord(
                        word = word,
                        phonetic = phonetic,
                        partOfSpeech = partOfSpeech,
                        meaningVi = meaningVi,
                        simpleDefinitionEn = defEn,
                        exampleEn = exEn,
                        exampleVi = exVi,
                        synonyms = synonyms,
                        memoryTipVi = tipVi,
                        topic = topic,
                        onSaved = {
                            showAddSheet = false
                        }
                    )
                }
            }
        )
    }

    // Word detail bottom sheet
    val detail = selectedDetailWord
    if (detail != null) {
        WordDetailBottomSheet(
            word = detail,
            onSpeak = { vm.speak(it) },
            onEdit = {
                selectedDetailWord = null
                editingWord = detail
                vm.resetAiState()
                showAddSheet = true
            },
            onDelete = {
                selectedDetailWord = null
                vm.deleteWord(detail)
            },
            onDismiss = { selectedDetailWord = null }
        )
    }

    // In-app update dialog when a newer GitHub Release APK is detected
    val availableUpdate = (updateState as? AppUpdateState.Available)?.release
    if (availableUpdate != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.dismissUpdateDialog() },
            title = { Text("Có bản cập nhật mới!") },
            text = {
                Text(
                    buildString {
                        append("Phiên bản mới: ")
                        append(availableUpdate.title)
                        append("\nBản đang cài: ")
                        append(AppUpdateChecker.currentBuildCommit())
                        if (availableUpdate.notes.isNotBlank()) {
                            append("\n\n")
                            append(availableUpdate.notes.take(260))
                        }
                    }
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    onClick = {
                        AppUpdateChecker.openDownloadUrl(context, availableUpdate.downloadUrl)
                        vm.dismissUpdateDialog()
                    }
                ) {
                    Text("Tải APK cài đè")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { vm.dismissUpdateDialog() }) {
                    Text("Để sau")
                }
            }
        )
    }
}
