package com.example.model

import android.net.Uri

enum class AudioSourceOption(val key: String) {
    NO_SOUND("none"),
    MEDIA("media"),
    MEDIA_AND_MIC("media_mic");

    companion object {
        fun fromKey(key: String?): AudioSourceOption =
            entries.firstOrNull { it.key == key } ?: MEDIA
    }
}

enum class VideoQuality(
    val key: String,
    val label: String,
    val shortSidePx: Int,
    val bitrateBps: Int,
) {
    FHD_1080P("1080p", "1080p (High)", 1080, 12_000_000),
    HD_720P("720p", "720p (Medium)", 720, 6_000_000),
    SD_480P("480p", "480p (Compact)", 480, 3_000_000);

    companion object {
        fun fromKey(key: String?): VideoQuality =
            entries.firstOrNull { it.key == key } ?: FHD_1080P
    }
}

enum class FrameRateOption(val fps: Int) {
    FPS_90(90),
    FPS_60(60),
    FPS_30(30);

    companion object {
        fun fromValue(fps: Int?): FrameRateOption =
            entries.firstOrNull { it.fps == fps } ?: FPS_60
    }
}

enum class RecordingPhase {
    IDLE,
    COUNTDOWN,
    RECORDING,
    PAUSED,
}

data class RecorderSettings(
    val audioSource: AudioSourceOption = AudioSourceOption.MEDIA,
    val videoQuality: VideoQuality = VideoQuality.FHD_1080P,
    val frameRate: FrameRateOption = FrameRateOption.FPS_60,
    val countdownSeconds: Int = 3,
    val autoShowFloatingBar: Boolean = true,
    val startFloatingBarCompact: Boolean = false,
    val persistentNotificationShortcut: Boolean = true,
    val hapticFeedback: Boolean = true,
)

data class RecorderLiveState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val elapsedMillis: Long = 0L,
    val countdownRemaining: Int = 0,
    val isFloatingBarVisible: Boolean = false,
    val isFloatingBarCompact: Boolean = false,
    val isDrawingActive: Boolean = false,
    val lastSavedUri: Uri? = null,
    val lastSavedName: String? = null,
    val errorMessage: String? = null,
    val audioSource: AudioSourceOption = AudioSourceOption.MEDIA,
) {
    val isActive: Boolean
        get() = phase == RecordingPhase.RECORDING || phase == RecordingPhase.PAUSED
}

data class SavedRecording(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val durationMillis: Long,
    val sizeBytes: Long,
    val dateAddedSeconds: Long,
    val width: Int,
    val height: Int,
)

fun formatDuration(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format("%.1f GB", gb)
        mb >= 1.0 -> String.format("%.1f MB", mb)
        else -> String.format("%.0f KB", kb)
    }
}
