package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.RecordVoiceOver
import android.os.Build
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.audio.NovaTtsController
import com.example.audio.TtsStatus
import com.example.service.WakeWordServiceStatus
import com.example.ui.components.ShisAuroraBackground
import com.example.ui.components.ShisLogoAvatar
import com.example.ui.screens.tools.VoicePickerDialog
import com.example.ui.theme.LocalShisColors
import com.example.util.AdaptivePerformanceRuntime
import com.example.util.LocalPerformanceConfig
import com.example.util.MediaAndExportUtils
import com.example.util.NetworkQualityMonitor
import com.example.util.NetworkTier
import com.example.util.PerformanceModePreference
import com.example.util.PerformanceTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun SettingsScreen(
    isGuestMode: Boolean,
    userDisplayName: String,
    userEmail: String,
    darkModeEnabled: Boolean,
    autoSpeakVoice: Boolean,
    performanceMode: String = "auto",
    ttsSpeed: Float = 1.0f,
    ttsPitch: Float = 1.0f,
    preferredVoiceName: String = "",
    bargeInEnabled: Boolean = true,
    wakeWordEnabled: Boolean = false,
    wakeWordStatus: WakeWordServiceStatus = WakeWordServiceStatus.Stopped,
    ttsController: NovaTtsController? = null,
    chatCount: Int,
    isSigningInWithGoogle: Boolean,
    isBusyClearing: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleAutoSpeakVoice: (Boolean) -> Unit,
    onPerformanceModeChange: (String) -> Unit = {},
    onFreeUnusedMemory: () -> Unit = {},
    onTtsSpeedChange: (Float) -> Unit = {},
    onTtsPitchChange: (Float) -> Unit = {},
    onSelectPreferredVoice: (String) -> Unit = {},
    onToggleBargeIn: (Boolean) -> Unit = {},
    onToggleWakeWord: (Boolean) -> Unit = {},
    onOpenLiveAssistant: () -> Unit = {},
    onGoogleSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onExitGuestToWelcome: () -> Unit,
    onClearAllHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shisColors = LocalShisColors.current
    val perfConfig = LocalPerformanceConfig.current
    val selectedPerfPref = remember(performanceMode) {
        PerformanceModePreference.fromKey(performanceMode)
    }
    var showClearDialog by remember { mutableStateOf(false) }
    var showVoicePicker by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableLongStateOf(0L) }
    var tempCacheBytes by remember { mutableLongStateOf(0L) }

    val hardwareSnapshot = remember(context, selectedPerfPref, refreshTick) {
        AdaptivePerformanceRuntime.readSnapshot(context, selectedPerfPref)
    }
    val networkTier = remember(context, refreshTick) {
        NetworkQualityMonitor.currentTier(context)
    }

    LaunchedEffect(context, refreshTick) {
        tempCacheBytes = withContext(Dispatchers.IO) {
            AdaptivePerformanceRuntime.calculateTempCacheBytes(context)
        }
    }

    LaunchedEffect(ttsController, perfConfig.lazyInitTtsInSettings) {
        if (!perfConfig.lazyInitTtsInSettings) {
            ttsController?.ensureInitialized()
        }
    }
    val availableVoices = if (ttsController != null) {
        ttsController.availableVoices.collectAsStateWithLifecycle().value
    } else {
        emptyList()
    }
    val ttsState = if (ttsController != null) {
        ttsController.state.collectAsStateWithLifecycle().value
    } else {
        null
    }
    val isTestingVoice = ttsState?.activeItemId == "settings_test_voice" &&
        (ttsState.status == TtsStatus.PLAYING || ttsState.status == TtsStatus.PREPARING)

    ShisAuroraBackground(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                ) {
                    Text(
                        text = stringResource(R.string.nav_settings),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Account, appearance, privacy & Firebase security",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Account / Guest Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = shisColors.cardGlassBackground,
                    border = BorderStroke(1.dp, shisColors.aiBubbleBorder.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(shisColors.accentBrush),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isGuestMode) {
                                    Icon(
                                        Icons.Outlined.PersonOutline,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp),
                                    )
                                } else {
                                    Text(
                                        text = (userDisplayName.firstOrNull() ?: userEmail.firstOrNull() ?: 'N')
                                            .uppercase(),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isGuestMode) {
                                        stringResource(R.string.guest_mode_label)
                                    } else {
                                        userDisplayName.ifBlank { "Google Account" }
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (isGuestMode) {
                                        "Private local chats · Optional Google sync"
                                    } else {
                                        userEmail.ifBlank { "Cloud history synced via Firebase" }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (isGuestMode) {
                            Button(
                                onClick = onGoogleSignIn,
                                enabled = !isSigningInWithGoogle,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (shisColors.isDark) Color.White else MaterialTheme.colorScheme.primary,
                                    contentColor = if (shisColors.isDark) Color(0xFF04091D) else Color.White,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("settings_google_sign_in"),
                            ) {
                                if (isSigningInWithGoogle) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF2563EB),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = stringResource(R.string.sign_in_with_google),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            TextButton(
                                onClick = onExitGuestToWelcome,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .testTag("settings_exit_guest"),
                            ) {
                                Text("Return to Welcome screen")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onSignOut,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("settings_sign_out"),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_sign_out))
                            }
                        }
                    }
                }
            }

            // Preferences
            item {
                SettingsSectionCard(title = "Preferences") {
                    SettingsToggleRow(
                        icon = Icons.Outlined.DarkMode,
                        title = stringResource(R.string.dark_mode),
                        subtitle = "Dark navy, obsidian black, electric blue & purple theme",
                        checked = darkModeEnabled,
                        onCheckedChange = onToggleDarkMode,
                        tag = "settings_dark_mode_switch",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsToggleRow(
                        icon = Icons.Outlined.RecordVoiceOver,
                        title = stringResource(R.string.auto_speak_voice),
                        subtitle = "Speak Gemini responses aloud inside AI Voice Assistant",
                        checked = autoSpeakVoice,
                        onCheckedChange = onToggleAutoSpeakVoice,
                        tag = "settings_auto_speak_switch",
                    )
                }
            }

            // Adaptive Device Performance & Memory Optimization
            item {
                SettingsSectionCard(title = stringResource(R.string.perf_section_title)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.perf_mode_label),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Active: ${hardwareSnapshot.activeTier.displayName}" +
                                    if (selectedPerfPref == PerformanceModePreference.AUTO) " (Auto-detected)" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = when (networkTier) {
                                NetworkTier.FAST -> shisColors.liveStatusDot.copy(alpha = 0.16f)
                                NetworkTier.SLOW_OR_METERED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                NetworkTier.OFFLINE -> MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                            },
                        ) {
                            Text(
                                text = networkTier.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = when (networkTier) {
                                    NetworkTier.FAST -> shisColors.liveStatusDot
                                    NetworkTier.SLOW_OR_METERED -> MaterialTheme.colorScheme.primary
                                    NetworkTier.OFFLINE -> MaterialTheme.colorScheme.error
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    // Auto / Low / Balanced / High selector chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PerformanceModePreference.entries.forEach { option ->
                            val isSelected = selectedPerfPref == option
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.secondary else shisColors.aiBubbleBorder.copy(alpha = 0.4f),
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onPerformanceModeChange(option.storageKey)
                                        refreshTick++
                                    }
                                    .testTag("settings_perf_mode_${option.storageKey}"),
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    // Live RAM & CPU telemetry readout
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Memory,
                                    contentDescription = null,
                                    tint = shisColors.subtleText,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "${hardwareSnapshot.totalRamGbLabel} RAM · ${hardwareSnapshot.cpuCores} CPU cores",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Text(
                                text = "${hardwareSnapshot.availableRamGbLabel} free",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hardwareSnapshot.isSystemLowMemory) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        LinearProgressIndicator(
                            progress = { hardwareSnapshot.ramUsedFraction },
                            color = if (hardwareSnapshot.ramUsedFraction > 0.85f) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                        )
                        Text(
                            text = "App heap: ${hardwareSnapshot.jvmUsedMb}/${hardwareSnapshot.jvmMaxMb} MB · ${perfConfig.summaryLine()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = shisColors.subtleText,
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable {
                                onFreeUnusedMemory()
                                refreshTick++
                            }
                            .testTag("settings_free_memory_button")
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CleaningServices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.perf_clear_cache_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Temp previews & image cache: ${MediaAndExportUtils.formatFileSize(tempCacheBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = stringResource(R.string.perf_clear_cache_action),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }

                    Text(
                        text = stringResource(R.string.perf_mode_note),
                        style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                        color = shisColors.subtleText,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }

            // Voice, Text-to-Speech & Live AI
            item {
                SettingsSectionCard(title = "Voice, Speech & Live AI") {
                    // Hey Nova Wake Word Toggle
                    SettingsToggleRow(
                        icon = Icons.Outlined.Hearing,
                        title = stringResource(R.string.wake_word_title),
                        subtitle = stringResource(R.string.wake_word_subtitle),
                        checked = wakeWordEnabled,
                        onCheckedChange = onToggleWakeWord,
                        tag = "settings_wake_word_switch",
                    )
                    val statusChipText = when (wakeWordStatus) {
                        is WakeWordServiceStatus.Listening -> if (wakeWordStatus.isOnDevice) {
                            "Active · On-device speech recognition"
                        } else {
                            "Active · System speech recognizer"
                        }
                        WakeWordServiceStatus.PausedForLive -> "Paused while Nova Live is active"
                        is WakeWordServiceStatus.Unavailable -> wakeWordStatus.reason
                        WakeWordServiceStatus.Stopped -> if (wakeWordEnabled) "Starting microphone service…" else "Off · Use tap-to-activate Live AI anytime"
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when (wakeWordStatus) {
                            is WakeWordServiceStatus.Listening -> shisColors.liveStatusDot.copy(alpha = 0.14f)
                            is WakeWordServiceStatus.Unavailable -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        Text(
                            text = statusChipText,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (wakeWordStatus) {
                                is WakeWordServiceStatus.Listening -> shisColors.liveStatusDot
                                is WakeWordServiceStatus.Unavailable -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    if (perfConfig.tier == PerformanceTier.LOW) {
                        Text(
                            text = stringResource(R.string.perf_low_ram_wake_tip),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.wake_word_privacy_note),
                        style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                        color = shisColors.subtleText,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Instant Voice Interrupt (Barge-in)
                    SettingsToggleRow(
                        icon = Icons.Outlined.GraphicEq,
                        title = stringResource(R.string.live_barge_in_title),
                        subtitle = stringResource(R.string.live_barge_in_sub),
                        checked = bargeInEnabled,
                        onCheckedChange = onToggleBargeIn,
                        tag = "settings_barge_in_switch",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Voice Speed Slider
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.tts_speed_label),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = String.format(Locale.US, "%.2fx", ttsSpeed),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            if (ttsSpeed != 1.0f) {
                                TextButton(
                                    onClick = { onTtsSpeedChange(1.0f) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Slider(
                            value = ttsSpeed,
                            onValueChange = { onTtsSpeedChange((it * 20f).toInt() / 20f) },
                            valueRange = 0.5f..2.0f,
                            modifier = Modifier.testTag("settings_tts_speed_slider"),
                        )
                    }

                    // Voice Pitch Slider
                    Column(modifier = Modifier.padding(bottom = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.tts_pitch_label),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = String.format(Locale.US, "%.2fx", ttsPitch),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (ttsPitch != 1.0f) {
                                TextButton(
                                    onClick = { onTtsPitchChange(1.0f) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                ) {
                                    Text("Reset", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Slider(
                            value = ttsPitch,
                            onValueChange = { onTtsPitchChange((it * 20f).toInt() / 20f) },
                            valueRange = 0.5f..1.5f,
                            modifier = Modifier.testTag("settings_tts_pitch_slider"),
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Preferred Voice Picker Row
                    val currentVoiceLabel = availableVoices
                        .firstOrNull { it.name == preferredVoiceName }
                        ?.displayLabel
                        ?: stringResource(R.string.tts_voice_auto)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable {
                                ttsController?.ensureInitialized()
                                showVoicePicker = true
                            }
                            .testTag("settings_voice_picker_row")
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tts_voice_label),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = currentVoiceLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Test Voice & Launch Live buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (isTestingVoice) {
                                    ttsController?.stop()
                                } else {
                                    ttsController?.speakText(
                                        itemId = "settings_test_voice",
                                        rawText = "Hello! I am Nova AI, your intelligent voice companion. Ready to read answers aloud clearly.",
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("settings_test_voice_button"),
                        ) {
                            Icon(
                                imageVector = if (isTestingVoice) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isTestingVoice) stringResource(R.string.action_stop) else stringResource(R.string.tts_test_voice))
                        }
                        OutlinedButton(
                            onClick = onOpenLiveAssistant,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("settings_open_live_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.live_title))
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Download / Manage Device Voices row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable { NovaTtsController.openInstallTtsData(context) }
                            .testTag("settings_install_voices_row")
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tts_manage_voices),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.tts_manage_voices_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Privacy & Data Controls
            item {
                SettingsSectionCard(title = "Privacy & Storage") {
                    SettingsInfoRow(
                        icon = if (isGuestMode) Icons.Outlined.PhoneAndroid else Icons.Outlined.CloudDone,
                        title = if (isGuestMode) "Local Device Storage (Room)" else "Cloud Sync (Firestore)",
                        subtitle = "$chatCount saved conversation${if (chatCount == 1) "" else "s"} · " +
                            if (isGuestMode) {
                                "Stored strictly on this device; zero cloud database writes."
                            } else {
                                "Protected by per-user zero-trust Firestore security rules."
                            },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsInfoRow(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "Firebase AI Logic & App Check",
                        subtitle = "App attestation active. Zero API keys embedded in source code or APK.",
                        iconTint = shisColors.liveStatusDot,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsInfoRow(
                        icon = Icons.Outlined.Lock,
                        title = "Media Permissions",
                        subtitle = "Uses zero-permission Android Photo Picker & SAF. Microphone is requested only when using Voice Assistant.",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 56.dp)
                            .clickable(enabled = chatCount > 0 && !isBusyClearing) { showClearDialog = true }
                            .testTag("settings_clear_history")
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = null,
                            tint = if (chatCount > 0) MaterialTheme.colorScheme.error else shisColors.subtleText,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Clear All Chat History",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (chatCount > 0) MaterialTheme.colorScheme.error else shisColors.subtleText,
                            )
                            Text(
                                text = if (isGuestMode) {
                                    "Delete all local guest conversations on this device"
                                } else {
                                    "Delete all synced conversations from your Google account"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // APK & Play Store Release Info (honest metadata — no fake in-app APK builder)
            item {
                SettingsSectionCard(title = stringResource(R.string.build_section_title)) {
                    SettingsInfoRow(
                        icon = Icons.Outlined.Build,
                        title = stringResource(R.string.build_howto_title),
                        subtitle = stringResource(R.string.build_howto_body),
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsInfoRow(
                        icon = Icons.Outlined.PhoneAndroid,
                        title = "Installed Build Profile",
                        subtitle = "Package: ${BuildConfig.APPLICATION_ID}\n" +
                            "Version: ${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE}) · ${BuildConfig.BUILD_TYPE}\n" +
                            "Device: Android ${Build.VERSION.RELEASE} (API ${hardwareSnapshot.sdkInt}) · ${hardwareSnapshot.primaryAbi}\n" +
                            "Supported OS: Android 7.0+ (API 24) · Cloud-hosted Gemini AI",
                    )
                }
            }

            // About Nova AI
            item {
                SettingsSectionCard(title = "About") {
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ShisLogoAvatar(size = 44.dp, useHeroOrb = true)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.app_tagline),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} · ${BuildConfig.APPLICATION_ID}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = shisColors.subtleText,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = shisColors.subtleText,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.clear_history_dialog_title)) },
            text = {
                Text(
                    stringResource(
                        if (isGuestMode) {
                            R.string.clear_history_guest_body
                        } else {
                            R.string.clear_history_cloud_body
                        },
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearAllHistory()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.clear_all_history))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showVoicePicker) {
        VoicePickerDialog(
            availableVoices = availableVoices,
            selectedVoiceName = preferredVoiceName,
            onSelect = { selected ->
                onSelectPreferredVoice(selected)
                showVoicePicker = false
            },
            onDismiss = { showVoicePicker = false },
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val shisColors = LocalShisColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            ),
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(start = 6.dp),
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = shisColors.cardGlassBackground,
            border = BorderStroke(1.dp, shisColors.aiBubbleBorder.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
private fun SettingsInfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color = MaterialTheme.colorScheme.secondary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier
                .size(22.dp)
                .padding(top = 2.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
