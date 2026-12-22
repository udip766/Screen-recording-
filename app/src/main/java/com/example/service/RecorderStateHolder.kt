package com.example.service

import android.net.Uri
import com.example.model.AudioSourceOption
import com.example.model.RecorderLiveState
import com.example.model.RecordingPhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared singleton state bridge synchronized between ScreenRecordService,
 * FloatingControlsOverlay, ScreenRecordTileService, and Compose UI.
 */
object RecorderStateHolder {

    private val _state = MutableStateFlow(RecorderLiveState())
    val state: StateFlow<RecorderLiveState> = _state.asStateFlow()

    fun updatePhase(phase: RecordingPhase) {
        _state.update {
            it.copy(
                phase = phase,
                errorMessage = if (phase != RecordingPhase.IDLE) null else it.errorMessage,
                countdownRemaining = if (phase != RecordingPhase.COUNTDOWN) 0 else it.countdownRemaining,
                elapsedMillis = if (phase == RecordingPhase.IDLE) 0L else it.elapsedMillis,
            )
        }
    }

    fun updateCountdown(seconds: Int) {
        _state.update { it.copy(phase = RecordingPhase.COUNTDOWN, countdownRemaining = seconds) }
    }

    fun updateElapsed(millis: Long) {
        _state.update { it.copy(elapsedMillis = millis) }
    }

    fun updateFloatingBar(visible: Boolean, compact: Boolean = _state.value.isFloatingBarCompact) {
        _state.update { it.copy(isFloatingBarVisible = visible, isFloatingBarCompact = compact) }
    }

    fun updateFloatingCompact(compact: Boolean) {
        _state.update { it.copy(isFloatingBarCompact = compact) }
    }

    fun updateDrawingActive(active: Boolean) {
        _state.update { it.copy(isDrawingActive = active) }
    }

    fun updateAudioSource(source: AudioSourceOption) {
        _state.update { it.copy(audioSource = source) }
    }

    fun markSaved(uri: Uri?, displayName: String?) {
        _state.update {
            it.copy(
                phase = RecordingPhase.IDLE,
                elapsedMillis = 0L,
                isDrawingActive = false,
                lastSavedUri = uri,
                lastSavedName = displayName,
                errorMessage = null,
            )
        }
    }

    fun setError(message: String?) {
        _state.update { it.copy(errorMessage = message) }
    }

    fun clearSavedBanner() {
        _state.update { it.copy(lastSavedUri = null, lastSavedName = null) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }
}
