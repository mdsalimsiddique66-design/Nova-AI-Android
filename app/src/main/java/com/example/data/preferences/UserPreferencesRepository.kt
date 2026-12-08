package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.shisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "shis_ai_preferences",
)

data class UserPreferences(
    val darkModeEnabled: Boolean = true,
    val guestModeEnabled: Boolean = false,
    val autoSpeakVoice: Boolean = true,
    val ttsSpeed: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val preferredVoiceName: String = "",
    val wakeWordEnabled: Boolean = false,
    val bargeInEnabled: Boolean = true,
    val performanceMode: String = "auto",
)

class UserPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.shisDataStore

    val preferencesFlow: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            UserPreferences(
                darkModeEnabled = prefs[KEY_DARK_MODE] ?: true,
                guestModeEnabled = prefs[KEY_GUEST_MODE] ?: false,
                autoSpeakVoice = prefs[KEY_AUTO_SPEAK_VOICE] ?: true,
                ttsSpeed = (prefs[KEY_TTS_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
                ttsPitch = (prefs[KEY_TTS_PITCH] ?: 1.0f).coerceIn(0.5f, 1.5f),
                preferredVoiceName = prefs[KEY_PREFERRED_VOICE] ?: "",
                wakeWordEnabled = prefs[KEY_WAKE_WORD_ENABLED] ?: false,
                bargeInEnabled = prefs[KEY_BARGE_IN_ENABLED] ?: true,
                performanceMode = prefs[KEY_PERFORMANCE_MODE] ?: "auto",
            )
        }

    suspend fun setDarkMode(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_DARK_MODE] = enabled }
    }

    suspend fun setGuestMode(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_GUEST_MODE] = enabled }
    }

    suspend fun setAutoSpeakVoice(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_AUTO_SPEAK_VOICE] = enabled }
    }

    suspend fun setTtsSpeed(speed: Float) {
        dataStore.edit { prefs -> prefs[KEY_TTS_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setTtsPitch(pitch: Float) {
        dataStore.edit { prefs -> prefs[KEY_TTS_PITCH] = pitch.coerceIn(0.5f, 1.5f) }
    }

    suspend fun setPreferredVoiceName(voiceName: String) {
        dataStore.edit { prefs -> prefs[KEY_PREFERRED_VOICE] = voiceName.trim() }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setBargeInEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[KEY_BARGE_IN_ENABLED] = enabled }
    }

    suspend fun setPerformanceMode(modeKey: String) {
        val safe = when (modeKey.trim().lowercase()) {
            "low", "balanced", "high" -> modeKey.trim().lowercase()
            else -> "auto"
        }
        dataStore.edit { prefs -> prefs[KEY_PERFORMANCE_MODE] = safe }
    }

    private companion object {
        val KEY_DARK_MODE = booleanPreferencesKey("dark_mode_enabled")
        val KEY_GUEST_MODE = booleanPreferencesKey("guest_mode_enabled")
        val KEY_AUTO_SPEAK_VOICE = booleanPreferencesKey("auto_speak_voice")
        val KEY_TTS_SPEED = floatPreferencesKey("tts_speed")
        val KEY_TTS_PITCH = floatPreferencesKey("tts_pitch")
        val KEY_PREFERRED_VOICE = stringPreferencesKey("preferred_voice_name")
        val KEY_WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val KEY_BARGE_IN_ENABLED = booleanPreferencesKey("barge_in_enabled")
        val KEY_PERFORMANCE_MODE = stringPreferencesKey("performance_mode")
    }
}
