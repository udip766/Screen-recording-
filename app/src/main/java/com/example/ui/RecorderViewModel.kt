package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RecordingsRepository
import com.example.data.SettingsRepository
import com.example.model.AudioSourceOption
import com.example.model.FrameRateOption
import com.example.model.RecorderLiveState
import com.example.model.RecorderSettings
import com.example.model.SavedRecording
import com.example.model.VideoQuality
import com.example.service.RecorderStateHolder
import com.example.service.ScreenRecordNotificationHelper
import com.example.service.ScreenRecordService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecorderViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application)
    private val recordingsRepository = RecordingsRepository(application)

    val liveState: StateFlow<RecorderLiveState> = RecorderStateHolder.state

    val settings: StateFlow<RecorderSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RecorderSettings(),
    )

    private val _recordings = MutableStateFlow<List<SavedRecording>>(emptyList())
    val recordings: StateFlow<List<SavedRecording>> = _recordings.asStateFlow()

    private val _isLoadingRecordings = MutableStateFlow(false)
    val isLoadingRecordings: StateFlow<Boolean> = _isLoadingRecordings.asStateFlow()

    private val _thumbnails = MutableStateFlow<Map<Long, Bitmap>>(emptyMap())
    val thumbnails: StateFlow<Map<Long, Bitmap>> = _thumbnails.asStateFlow()

    private val _canDrawOverlays = MutableStateFlow(checkOverlayPermission())
    val canDrawOverlays: StateFlow<Boolean> = _canDrawOverlays.asStateFlow()

    init {
        refreshRecordings()
        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { s ->
                syncShortcutNotification(s.persistentNotificationShortcut)
            }
        }
        viewModelScope.launch {
            liveState.collect { state ->
                if (state.lastSavedUri != null) {
                    refreshRecordings()
                }
            }
        }
    }

    fun refreshPermissions() {
        _canDrawOverlays.value = checkOverlayPermission()
    }

    private fun checkOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(getApplication())
        } else {
            true
        }
    }

    fun refreshRecordings() {
        viewModelScope.launch {
            _isLoadingRecordings.value = true
            val list = recordingsRepository.loadRecordings()
            _recordings.value = list
            _isLoadingRecordings.value = false

            // Load thumbnails asynchronously
            val map = _thumbnails.value.toMutableMap()
            val validIds = list.map { it.id }.toSet()
            map.keys.retainAll(validIds)
            list.forEach { rec ->
                if (!map.containsKey(rec.id)) {
                    val bmp = recordingsRepository.loadThumbnail(rec.uri)
                    if (bmp != null) {
                        map[rec.id] = bmp
                        _thumbnails.value = map.toMap()
                    }
                }
            }
            _thumbnails.value = map.toMap()
        }
    }

    fun deleteRecording(recording: SavedRecording) {
        viewModelScope.launch {
            if (recordingsRepository.deleteRecording(recording)) {
                _recordings.value = _recordings.value.filterNot { it.id == recording.id }
                _thumbnails.value = _thumbnails.value - recording.id
            }
        }
    }

    fun playRecording(uri: Uri) {
        try {
            getApplication<Application>().startActivity(recordingsRepository.createPlayIntent(uri))
        } catch (_: Exception) {
            RecorderStateHolder.setError("No video player app found on this device.")
        }
    }

    fun shareRecording(uri: Uri) {
        try {
            getApplication<Application>().startActivity(recordingsRepository.createShareIntent(uri))
        } catch (_: Exception) {
            RecorderStateHolder.setError("Unable to open share sheet.")
        }
    }

    fun setAudioSource(source: AudioSourceOption) {
        viewModelScope.launch { settingsRepository.setAudioSource(source) }
    }

    fun setVideoQuality(quality: VideoQuality) {
        viewModelScope.launch { settingsRepository.setVideoQuality(quality) }
    }

    fun setFrameRate(frameRate: FrameRateOption) {
        viewModelScope.launch { settingsRepository.setFrameRate(frameRate) }
    }

    fun setCountdownSeconds(seconds: Int) {
        viewModelScope.launch { settingsRepository.setCountdownSeconds(seconds) }
    }

    fun setAutoShowFloatingBar(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoShowFloatingBar(enabled) }
    }

    fun setStartCompact(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setStartCompact(enabled) }
    }

    fun setPersistentNotificationShortcut(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setPersistentNotificationShortcut(enabled)
            syncShortcutNotification(enabled)
        }
    }

    fun setHapticFeedback(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHapticFeedback(enabled) }
    }

    private fun syncShortcutNotification(enabled: Boolean) {
        val app = getApplication<Application>()
        if (enabled) {
            ScreenRecordNotificationHelper.showShortcutNotification(app)
        } else {
            ScreenRecordNotificationHelper.hideShortcutNotification(app)
        }
    }

    fun sendServiceAction(action: String) {
        val app = getApplication<Application>()
        val intent = Intent(app, ScreenRecordService::class.java).apply {
            this.action = action
        }
        try {
            app.startService(intent)
        } catch (_: Exception) {
        }
    }

    fun clearSavedBanner() {
        RecorderStateHolder.clearSavedBanner()
    }

    fun clearError() {
        RecorderStateHolder.clearError()
    }
}
