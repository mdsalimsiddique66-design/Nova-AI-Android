package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.audio.NovaTtsController
import com.example.data.model.AiToolId
import com.example.data.model.MainTab
import com.example.firebase.onGoogleSignInClicked
import com.example.firebase.signOutUser
import com.example.service.NovaWakeWordService
import com.example.service.WakeWordEventBus
import com.example.service.WakeWordServiceStatus
import com.example.ui.components.ShisLogoAvatar
import com.example.ui.screens.tools.AudioStudioScreen
import com.example.ui.screens.tools.CodingAssistantScreen
import com.example.ui.screens.tools.ImageUnderstandingScreen
import com.example.ui.screens.tools.LiveAssistantScreen
import com.example.ui.screens.tools.PdfAssistantScreen
import com.example.ui.screens.tools.PhotoGeneratorScreen
import com.example.ui.screens.tools.PresentationScreen
import com.example.ui.screens.tools.ResearchScreen
import com.example.ui.screens.tools.StudyToolsScreen
import com.example.ui.screens.tools.VideoGeneratorScreen
import com.example.ui.screens.tools.VoiceAssistantScreen
import com.example.ui.screens.tools.WritingToolsScreen
import com.example.ui.theme.LocalShisColors
import com.example.ui.viewmodel.AiToolsViewModel
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.StreamState
import com.example.util.AdaptivePerformanceRuntime
import com.example.util.MediaAndExportUtils
import com.example.util.PerformanceTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class NavTabSpec(
    val tab: MainTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val PrimaryTabs = listOf(
    NavTabSpec(MainTab.HOME, R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home, "nav_tab_home"),
    NavTabSpec(MainTab.CHAT, R.string.nav_chat, Icons.AutoMirrored.Rounded.Chat, Icons.AutoMirrored.Outlined.Chat, "nav_tab_chat"),
    NavTabSpec(MainTab.CREATE, R.string.nav_create, Icons.Rounded.AutoAwesomeMosaic, Icons.Outlined.AutoAwesomeMosaic, "nav_tab_create"),
    NavTabSpec(MainTab.HISTORY, R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "nav_tab_history"),
    NavTabSpec(MainTab.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_tab_settings"),
)

@Composable
fun NovaSuperAppShell(
    chatViewModel: ChatViewModel,
    userDisplayName: String,
    userEmail: String,
    onSignedOut: () -> Unit,
    onExitGuestToWelcome: () -> Unit,
    pendingLiveLaunch: Pair<Long, String>? = null,
    onConsumeLiveLaunch: () -> Unit = {},
    toolsViewModel: AiToolsViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val palette = LocalShisColors.current

    // Single lightweight shared Android TTS controller (4GB RAM friendly, zero overlapping audio)
    val ttsController = remember(context) { NovaTtsController(context) }
    DisposableEffect(ttsController) {
        onDispose { ttsController.shutdown() }
    }

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var activeTool by rememberSaveable { mutableStateOf<AiToolId?>(null) }
    var liveInitialCommand by rememberSaveable { mutableStateOf<String?>(null) }
    var isSigningInWithGoogle by remember { mutableStateOf(false) }

    val preferences by chatViewModel.preferences.collectAsStateWithLifecycle()
    val sessionsState by chatViewModel.chatSessionsState.collectAsStateWithLifecycle()
    val canLoadMoreSessions by chatViewModel.canLoadMoreSessions.collectAsStateWithLifecycle()
    val activeChatId by chatViewModel.activeChatId.collectAsStateWithLifecycle()
    val searchQuery by chatViewModel.searchQuery.collectAsStateWithLifecycle()
    val isBusyClearing by chatViewModel.isBusyClearing.collectAsStateWithLifecycle()
    val wakeWordStatus by WakeWordEventBus.status.collectAsStateWithLifecycle()
    val memoryTrimEvents by AdaptivePerformanceRuntime.memoryTrimEvents.collectAsStateWithLifecycle()
    val sessions = (sessionsState as? StreamState.Success)?.data.orEmpty()

    // Release idle cached generated bitmaps automatically whenever Android notifies low memory
    LaunchedEffect(memoryTrimEvents) {
        if (memoryTrimEvents > 0L) {
            toolsViewModel.releaseIdleMedia(
                keepPhoto = activeTool == AiToolId.PHOTO_GENERATOR,
                keepVideoKeyframe = activeTool == AiToolId.VIDEO_GENERATOR,
            )
        }
    }

    // Keep TTS engine speed, pitch, and preferred voice synced with DataStore preferences
    LaunchedEffect(preferences.ttsSpeed, preferences.ttsPitch, preferences.preferredVoiceName) {
        ttsController.updateSettings(
            newSpeed = preferences.ttsSpeed,
            newPitch = preferences.ttsPitch,
            newPreferredVoiceName = preferences.preferredVoiceName,
        )
    }

    val wakePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            chatViewModel.setWakeWordEnabled(true)
            val started = NovaWakeWordService.start(context)
            if (!started) {
                scope.launch {
                    snackbarHostState.showSnackbar("Wake-word listening could not start here. Use the Live AI button to talk.")
                }
            }
        } else {
            chatViewModel.setWakeWordEnabled(false)
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission is required for \"Hey Nova\" wake word.")
            }
        }
    }

    val handleToggleWakeWord: (Boolean) -> Unit = { enabled ->
        if (enabled) {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            val hasNotif = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            if (hasMic && hasNotif) {
                chatViewModel.setWakeWordEnabled(true)
                NovaWakeWordService.start(context)
            } else {
                val needed = buildList {
                    if (!hasMic) add(Manifest.permission.RECORD_AUDIO)
                    if (!hasNotif && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }.toTypedArray()
                wakePermissionLauncher.launch(needed)
            }
        } else {
            chatViewModel.setWakeWordEnabled(false)
            NovaWakeWordService.stop(context)
        }
    }

    // Start/stop Android 14 foreground wake-word service when preference is enabled & mic granted
    LaunchedEffect(preferences.wakeWordEnabled) {
        if (preferences.wakeWordEnabled) {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic && activeTool != AiToolId.LIVE_ASSISTANT && wakeWordStatus is WakeWordServiceStatus.Stopped) {
                NovaWakeWordService.start(context)
            }
        } else if (wakeWordStatus !is WakeWordServiceStatus.Stopped) {
            NovaWakeWordService.stop(context)
        }
    }

    // Listen for in-process "Hey Nova" triggers
    LaunchedEffect(Unit) {
        WakeWordEventBus.triggers.collect { trigger ->
            ttsController.stop()
            liveInitialCommand = trigger.trailingCommand.takeIf { it.isNotBlank() }
            activeTool = AiToolId.LIVE_ASSISTANT
        }
    }

    // Listen for notification/intent launches from MainActivity.onNewIntent
    LaunchedEffect(pendingLiveLaunch) {
        val launch = pendingLiveLaunch ?: return@LaunchedEffect
        onConsumeLiveLaunch()
        ttsController.stop()
        liveInitialCommand = launch.second.takeIf { it.isNotBlank() }
        activeTool = AiToolId.LIVE_ASSISTANT
    }

    val openLiveAssistant: () -> Unit = {
        ttsController.stop()
        liveInitialCommand = null
        activeTool = AiToolId.LIVE_ASSISTANT
    }

    val openTool: (AiToolId) -> Unit = { toolId ->
        if (toolId == AiToolId.CHAT) {
            activeTool = null
            selectedTab = MainTab.CHAT
        } else {
            ttsController.stop()
            activeTool = toolId
        }
    }

    val handleGoogleSignIn: () -> Unit = {
        if (!isSigningInWithGoogle) {
            isSigningInWithGoogle = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { isSigningInWithGoogle = false },
                onAuthError = { msg ->
                    isSigningInWithGoogle = false
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
                scope = scope,
                onAuthCancelled = { isSigningInWithGoogle = false },
            )
        }
    }

    val handleSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = {
                ttsController.stop()
                NovaWakeWordService.stop(context)
                chatViewModel.cancelActiveGeneration()
                toolsViewModel.stopActiveTextTasks()
            },
            onSignOutComplete = onSignedOut,
        )
    }

    // Full-screen dedicated AI tool workspace overlay
    val currentTool = activeTool
    if (currentTool != null) {
        val closeTool = {
            toolsViewModel.stopActiveTextTasks()
            if (AdaptivePerformanceRuntime.currentConfig().tier == PerformanceTier.LOW) {
                toolsViewModel.releaseIdleMedia()
                AdaptivePerformanceRuntime.clearBitmapCache()
            }
            activeTool = null
        }
        when (currentTool) {
            AiToolId.CHAT -> { activeTool = null; selectedTab = MainTab.CHAT }
            AiToolId.LIVE_ASSISTANT -> LiveAssistantScreen(
                ttsController = ttsController,
                preferences = preferences,
                initialCommand = liveInitialCommand,
                onConsumeInitialCommand = { liveInitialCommand = null },
                onSpeedChange = chatViewModel::setTtsSpeed,
                onPitchChange = chatViewModel::setTtsPitch,
                onSelectVoice = chatViewModel::setPreferredVoiceName,
                onToggleBargeIn = chatViewModel::setBargeInEnabled,
                onToggleWakeWord = handleToggleWakeWord,
                onSendToChat = { prompt ->
                    activeTool = null
                    selectedTab = MainTab.CHAT
                    chatViewModel.startNewChat()
                    chatViewModel.sendMessage(prompt)
                },
                onBack = {
                    liveInitialCommand = null
                    closeTool()
                },
            )
            AiToolId.PHOTO_GENERATOR -> PhotoGeneratorScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
            AiToolId.VIDEO_GENERATOR -> VideoGeneratorScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
            AiToolId.VOICE_ASSISTANT -> VoiceAssistantScreen(
                toolsViewModel = toolsViewModel,
                autoSpeakEnabled = preferences.autoSpeakVoice,
                onToggleAutoSpeak = chatViewModel::setAutoSpeakVoice,
                onBack = closeTool,
            )
            AiToolId.IMAGE_UNDERSTANDING -> ImageUnderstandingScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
            AiToolId.CODING_ASSISTANT -> CodingAssistantScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
            AiToolId.PDF_ASSISTANT -> PdfAssistantScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
            AiToolId.STUDY_TOOLS -> StudyToolsScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
            AiToolId.WRITING_TOOLS -> WritingToolsScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
            AiToolId.RESEARCH -> ResearchScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
            AiToolId.MUSIC_AUDIO -> AudioStudioScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
            AiToolId.PRESENTATION_MAKER -> PresentationScreen(toolsViewModel = toolsViewModel, onBack = closeTool)
        }
        return
    }

    // Navigate back to Home tab before exiting app
    BackHandler(enabled = selectedTab != MainTab.HOME) {
        selectedTab = MainTab.HOME
    }

    val isWakeListening = wakeWordStatus is WakeWordServiceStatus.Listening

    val tabContent: @Composable (Modifier, Boolean) -> Unit = { contentMod, hasBottomNavBar ->
        Box(modifier = contentMod.fillMaxSize()) {
            when (selectedTab) {
                MainTab.HOME -> HomeScreen(
                    isGuestMode = chatViewModel.isGuestMode,
                    userDisplayName = userDisplayName,
                    recentSessions = sessions,
                    onQuickAsk = { prompt ->
                        chatViewModel.startNewChat()
                        selectedTab = MainTab.CHAT
                        chatViewModel.sendMessage(prompt)
                    },
                    onOpenTool = openTool,
                    onSeeAllTools = { selectedTab = MainTab.CREATE },
                    onSeeAllHistory = { selectedTab = MainTab.HISTORY },
                    onOpenSession = { id ->
                        chatViewModel.selectChat(id)
                        selectedTab = MainTab.CHAT
                    },
                    isWakeWordListening = isWakeListening,
                    onOpenLiveAssistant = openLiveAssistant,
                )

                MainTab.CHAT -> ChatScreen(
                    viewModel = chatViewModel,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    onSignedOut = onSignedOut,
                    embeddedInShell = hasBottomNavBar,
                    ttsController = ttsController,
                    onOpenLiveAssistant = openLiveAssistant,
                )

                MainTab.CREATE -> CreateDashboardScreen(
                    onOpenTool = openTool,
                )

                MainTab.HISTORY -> HistoryScreen(
                    isGuestMode = chatViewModel.isGuestMode,
                    sessionsState = sessionsState,
                    activeChatId = activeChatId,
                    searchQuery = searchQuery,
                    isBusyClearing = isBusyClearing,
                    onSearchQueryChanged = chatViewModel::onSearchQueryChanged,
                    onNewChat = {
                        chatViewModel.startNewChat()
                        selectedTab = MainTab.CHAT
                    },
                    onSelectChat = { id ->
                        chatViewModel.selectChat(id)
                        selectedTab = MainTab.CHAT
                    },
                    onTogglePin = chatViewModel::togglePinChat,
                    onRenameChat = chatViewModel::renameChat,
                    onDeleteChat = { id -> chatViewModel.deleteChat(id, successToast = "Chat deleted") },
                    onClearAllHistory = chatViewModel::clearAllHistory,
                    canLoadMore = canLoadMoreSessions,
                    onLoadMore = chatViewModel::loadMoreSessions,
                )

                MainTab.SETTINGS -> SettingsScreen(
                    isGuestMode = chatViewModel.isGuestMode,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    darkModeEnabled = preferences.darkModeEnabled,
                    autoSpeakVoice = preferences.autoSpeakVoice,
                    performanceMode = preferences.performanceMode,
                    ttsSpeed = preferences.ttsSpeed,
                    ttsPitch = preferences.ttsPitch,
                    preferredVoiceName = preferences.preferredVoiceName,
                    bargeInEnabled = preferences.bargeInEnabled,
                    wakeWordEnabled = preferences.wakeWordEnabled,
                    wakeWordStatus = wakeWordStatus,
                    ttsController = ttsController,
                    chatCount = sessions.size,
                    isSigningInWithGoogle = isSigningInWithGoogle,
                    isBusyClearing = isBusyClearing,
                    onToggleDarkMode = chatViewModel::setDarkMode,
                    onToggleAutoSpeakVoice = chatViewModel::setAutoSpeakVoice,
                    onPerformanceModeChange = chatViewModel::setPerformanceMode,
                    onFreeUnusedMemory = {
                        scope.launch {
                            toolsViewModel.releaseIdleMedia()
                            val freedBytes = withContext(Dispatchers.IO) {
                                AdaptivePerformanceRuntime.clearAllUnusedCaches(context)
                            }
                            val label = if (freedBytes > 0L) {
                                "Cleared ${MediaAndExportUtils.formatFileSize(freedBytes)} cache & released unused memory"
                            } else {
                                "Memory optimized — unused caches released"
                            }
                            snackbarHostState.showSnackbar(label)
                        }
                    },
                    onTtsSpeedChange = chatViewModel::setTtsSpeed,
                    onTtsPitchChange = chatViewModel::setTtsPitch,
                    onSelectPreferredVoice = chatViewModel::setPreferredVoiceName,
                    onToggleBargeIn = chatViewModel::setBargeInEnabled,
                    onToggleWakeWord = handleToggleWakeWord,
                    onOpenLiveAssistant = openLiveAssistant,
                    onGoogleSignIn = handleGoogleSignIn,
                    onSignOut = handleSignOut,
                    onExitGuestToWelcome = onExitGuestToWelcome,
                    onClearAllHistory = chatViewModel::clearAllHistory,
                )
            }

            // Always-visible floating microphone listening indicator when "Hey Nova" is active
            AnimatedVisibility(
                visible = isWakeListening,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.composerBackground.copy(alpha = 0.96f),
                    border = BorderStroke(1.dp, palette.liveStatusDot.copy(alpha = 0.65f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier.testTag("wake_word_listening_pill"),
                ) {
                    Row(
                        modifier = Modifier
                            .clickable(onClick = openLiveAssistant)
                            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(palette.liveStatusDot),
                        )
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = palette.liveStatusDot,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.wake_word_listening_banner),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { handleToggleWakeWord(false) }
                                .testTag("wake_word_stop_pill_button"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_stop),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp
        if (useRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = palette.drawerBackground,
                    modifier = Modifier.fillMaxHeight().statusBarsPadding(),
                    header = {
                        Spacer(Modifier.height(10.dp))
                        ShisLogoAvatar(size = 38.dp)
                        Spacer(Modifier.height(8.dp))
                    },
                ) {
                    PrimaryTabs.forEach { spec ->
                        val isSelected = selectedTab == spec.tab
                        NavigationRailItem(
                            selected = isSelected,
                            onClick = { selectedTab = spec.tab },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) spec.selectedIcon else spec.unselectedIcon,
                                    contentDescription = stringResource(spec.labelRes),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(spec.labelRes),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                )
                            },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.secondary,
                                selectedTextColor = MaterialTheme.colorScheme.secondary,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.testTag(spec.testTag),
                        )
                    }
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    modifier = Modifier.weight(1f),
                ) { inner ->
                    tabContent(Modifier.padding(inner), false)
                }
            }
        } else {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    Surface(
                        color = palette.drawerBackground.copy(alpha = if (palette.isDark) 0.96f else 0.98f),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        NavigationBar(
                            containerColor = Color.Transparent,
                            windowInsets = WindowInsets.navigationBars,
                            tonalElevation = 0.dp,
                        ) {
                            PrimaryTabs.forEach { spec ->
                                val isSelected = selectedTab == spec.tab
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { selectedTab = spec.tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (isSelected) spec.selectedIcon else spec.unselectedIcon,
                                            contentDescription = stringResource(spec.labelRes),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(spec.labelRes),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            maxLines = 1,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.secondary,
                                        selectedTextColor = MaterialTheme.colorScheme.secondary,
                                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag(spec.testTag),
                                )
                            }
                        }
                    }
                },
            ) { inner ->
                tabContent(Modifier.padding(inner), true)
            }
        }
    }
}
