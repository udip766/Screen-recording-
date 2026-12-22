package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioSourceOption
import com.example.model.FrameRateOption
import com.example.model.RecorderSettings
import com.example.model.VideoQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.recorderDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "screen_recorder_prefs"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val FRAME_RATE = intPreferencesKey("frame_rate")
        val COUNTDOWN_SECONDS = intPreferencesKey("countdown_seconds")
        val AUTO_FLOATING_BAR = booleanPreferencesKey("auto_floating_bar")
        val START_COMPACT = booleanPreferencesKey("start_compact")
        val NOTIF_SHORTCUT = booleanPreferencesKey("notif_shortcut")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
    }

    val settingsFlow: Flow<RecorderSettings> = context.recorderDataStore.data.map { prefs ->
        RecorderSettings(
            audioSource = AudioSourceOption.fromKey(prefs[Keys.AUDIO_SOURCE]),
            videoQuality = VideoQuality.fromKey(prefs[Keys.VIDEO_QUALITY]),
            frameRate = FrameRateOption.fromValue(prefs[Keys.FRAME_RATE]),
            countdownSeconds = prefs[Keys.COUNTDOWN_SECONDS] ?: 3,
            autoShowFloatingBar = prefs[Keys.AUTO_FLOATING_BAR] ?: true,
            startFloatingBarCompact = prefs[Keys.START_COMPACT] ?: false,
            persistentNotificationShortcut = prefs[Keys.NOTIF_SHORTCUT] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
        )
    }

    suspend fun getCurrentSettings(): RecorderSettings = settingsFlow.first()

    suspend fun setAudioSource(source: AudioSourceOption) {
        context.recorderDataStore.edit { it[Keys.AUDIO_SOURCE] = source.key }
    }

    suspend fun setVideoQuality(quality: VideoQuality) {
        context.recorderDataStore.edit { it[Keys.VIDEO_QUALITY] = quality.key }
    }

    suspend fun setFrameRate(frameRate: FrameRateOption) {
        context.recorderDataStore.edit { it[Keys.FRAME_RATE] = frameRate.fps }
    }

    suspend fun setCountdownSeconds(seconds: Int) {
        context.recorderDataStore.edit { it[Keys.COUNTDOWN_SECONDS] = seconds.coerceIn(0, 5) }
    }

    suspend fun setAutoShowFloatingBar(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.AUTO_FLOATING_BAR] = enabled }
    }

    suspend fun setStartCompact(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.START_COMPACT] = enabled }
    }

    suspend fun setPersistentNotificationShortcut(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.NOTIF_SHORTCUT] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.recorderDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }
}
