package com.example

import android.content.ComponentCallbacks2
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.GuestChatDatabase
import com.example.data.preferences.UserPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.ChatHistoryRepository
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.LocalGuestChatRepository
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.service.NovaWakeWordService
import com.example.ui.components.NovaSplashOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.NovaSuperAppShell
import com.example.ui.theme.ShisAiTheme
import com.example.ui.viewmodel.ChatViewModel
import com.example.util.AdaptivePerformanceRuntime
import com.example.util.LocalPerformanceConfig
import com.example.util.NetworkQualityMonitor
import com.example.util.NetworkTier
import com.example.util.PerformanceModePreference
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var pendingLiveLaunch by mutableStateOf<Pair<Long, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI, ViewModel,
        // or Firebase AI / Firestore operation runs.
        configureAppCheck(this, intent)
        captureLiveLaunchIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )

        setContent {
            ShisAiApp(
                pendingLiveLaunch = pendingLiveLaunch,
                onConsumeLiveLaunch = { pendingLiveLaunch = null },
                onDarkModeChanged = { isDark ->
                    val style = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureLiveLaunchIntent(intent)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        AdaptivePerformanceRuntime.onTrimMemory(this, level)
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        @Suppress("DEPRECATION")
        super.onLowMemory()
        @Suppress("DEPRECATION")
        AdaptivePerformanceRuntime.onTrimMemory(this, ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
    }

    private fun captureLiveLaunchIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(NovaWakeWordService.EXTRA_LAUNCH_LIVE, false) == true) {
            val initialCmd = intent.getStringExtra(NovaWakeWordService.EXTRA_INITIAL_COMMAND).orEmpty()
            pendingLiveLaunch = System.currentTimeMillis() to initialCmd
            intent.removeExtra(NovaWakeWordService.EXTRA_LAUNCH_LIVE)
            intent.removeExtra(NovaWakeWordService.EXTRA_INITIAL_COMMAND)
        }
    }
}

@Composable
fun ShisAiApp(
    pendingLiveLaunch: Pair<Long, String>?,
    onConsumeLiveLaunch: () -> Unit,
    onDarkModeChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferencesRepository = remember(context) { UserPreferencesRepository(context) }
    val preferences by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
        initialValue = UserPreferences(),
    )

    DisposableEffect(preferences.darkModeEnabled) {
        onDarkModeChanged(preferences.darkModeEnabled)
        onDispose {}
    }

    val perfPref = remember(preferences.performanceMode) {
        PerformanceModePreference.fromKey(preferences.performanceMode)
    }
    LaunchedEffect(context, perfPref) {
        AdaptivePerformanceRuntime.readSnapshot(context, perfPref)
    }
    LaunchedEffect(context) {
        withContext(Dispatchers.IO) {
            AdaptivePerformanceRuntime.pruneStaleShareFiles(context)
        }
    }
    val performanceConfig by AdaptivePerformanceRuntime.config.collectAsStateWithLifecycle()

    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        val initialSnapshot = AdaptivePerformanceRuntime.readSnapshot(context, perfPref)
        val splashMs = com.example.util.PerformanceConfig.forTier(initialSnapshot.activeTier).splashDurationMs
        delay(splashMs)
        showSplash = false
    }

    CompositionLocalProvider(LocalPerformanceConfig provides performanceConfig) {
    ShisAiTheme(darkTheme = preferences.darkModeEnabled) {
        Box(modifier = Modifier.fillMaxSize()) {
        val user = currentUser
        when {
            user != null -> {
                // Authenticated Google user: Cloud Firestore synced chat history (named DB only).
                val uid = user.uid
                val scopeKey = "auth_$uid"
                key(scopeKey) {
                    val chatViewModel: ChatViewModel = viewModel(
                        key = scopeKey,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                    "APPLICATION_KEY missing from CreationExtras"
                                }
                                val databaseId = app.getString(R.string.firestore_database_id)
                                val db = FirebaseFirestore.getInstance(databaseId)
                                ChatViewModel(
                                    chatStore = ChatHistoryRepository(db),
                                    aiService = GeminiAiRepository(
                                        isSlowNetwork = {
                                            NetworkQualityMonitor.currentTier(app) == NetworkTier.SLOW_OR_METERED
                                        },
                                    ),
                                    preferencesRepository = UserPreferencesRepository(app),
                                    currentUserId = uid,
                                    isGuestMode = false,
                                    isOnlineCheck = { NetworkQualityMonitor.isOnline(app) },
                                )
                            }
                        },
                    )
                    NovaSuperAppShell(
                        chatViewModel = chatViewModel,
                        userDisplayName = user.displayName.orEmpty(),
                        userEmail = user.email.orEmpty(),
                        onSignedOut = {
                            scope.launch { preferencesRepository.setGuestMode(false) }
                        },
                        onExitGuestToWelcome = {
                            scope.launch { preferencesRepository.setGuestMode(false) }
                        },
                        pendingLiveLaunch = pendingLiveLaunch,
                        onConsumeLiveLaunch = onConsumeLiveLaunch,
                    )
                }
            }

            preferences.guestModeEnabled -> {
                // Guest mode: Strictly local Room chat history + real Firebase AI Logic Gemini responses.
                // Zero Firestore queries or listeners are instantiated in Guest Mode.
                val guestKey = LocalGuestChatRepository.GUEST_USER_ID
                key(guestKey) {
                    val guestViewModel: ChatViewModel = viewModel(
                        key = guestKey,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                    "APPLICATION_KEY missing from CreationExtras"
                                }
                                val dao = GuestChatDatabase.getInstance(app).guestChatDao()
                                ChatViewModel(
                                    chatStore = LocalGuestChatRepository(dao),
                                    aiService = GeminiAiRepository(
                                        isSlowNetwork = {
                                            NetworkQualityMonitor.currentTier(app) == NetworkTier.SLOW_OR_METERED
                                        },
                                    ),
                                    preferencesRepository = UserPreferencesRepository(app),
                                    currentUserId = guestKey,
                                    isGuestMode = true,
                                    isOnlineCheck = { NetworkQualityMonitor.isOnline(app) },
                                )
                            }
                        },
                    )
                    NovaSuperAppShell(
                        chatViewModel = guestViewModel,
                        userDisplayName = "",
                        userEmail = "",
                        onSignedOut = {
                            scope.launch { preferencesRepository.setGuestMode(false) }
                        },
                        onExitGuestToWelcome = {
                            scope.launch { preferencesRepository.setGuestMode(false) }
                        },
                        pendingLiveLaunch = pendingLiveLaunch,
                        onConsumeLiveLaunch = onConsumeLiveLaunch,
                    )
                }
            }

            else -> {
                AuthScreen(
                    darkModeEnabled = preferences.darkModeEnabled,
                    onToggleDarkMode = { enabled ->
                        scope.launch { preferencesRepository.setDarkMode(enabled) }
                    },
                    onContinueAsGuest = {
                        scope.launch { preferencesRepository.setGuestMode(true) }
                    },
                    onAuthSuccess = {
                        scope.launch { preferencesRepository.setGuestMode(false) }
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(durationMillis = if (performanceConfig.enableAuroraGlow) 300 else 160)),
        ) {
            NovaSplashOverlay()
        }
        }
    }
    }
}
