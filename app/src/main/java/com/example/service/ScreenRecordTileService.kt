package com.example.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.example.ProjectionRequestActivity
import com.example.R
import com.example.model.RecordingPhase
import com.example.model.formatDuration

/**
 * Quick Settings Panel tile shortcut mirroring Samsung One UI's Screen recorder tile.
 */
class ScreenRecordTileService : TileService() {

    companion object {
        fun requestRefresh(context: Context) {
            try {
                requestListeningState(
                    context,
                    ComponentName(context, ScreenRecordTileService::class.java)
                )
            } catch (_: Exception) {
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val state = RecorderStateHolder.state.value
        if (state.isActive || state.phase == RecordingPhase.COUNTDOWN) {
            val stopIntent = Intent(this, ScreenRecordService::class.java).apply {
                action = if (state.phase == RecordingPhase.COUNTDOWN) {
                    ScreenRecordService.ACTION_CANCEL_COUNTDOWN
                } else {
                    ScreenRecordService.ACTION_STOP
                }
            }
            startService(stopIntent)
            updateTileState()
        } else {
            val launchIntent = Intent(this, ProjectionRequestActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    40,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(launchIntent)
            }
        }
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val liveState = RecorderStateHolder.state.value
        when (liveState.phase) {
            RecordingPhase.RECORDING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.tile_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = formatDuration(liveState.elapsedMillis)
                }
            }
            RecordingPhase.PAUSED -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.tile_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.home_pause)
                }
            }
            RecordingPhase.COUNTDOWN -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.tile_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "${liveState.countdownRemaining}s"
                }
            }
            RecordingPhase.IDLE -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.tile_label)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.notif_action_record)
                }
            }
        }
        tile.updateTile()
    }
}
