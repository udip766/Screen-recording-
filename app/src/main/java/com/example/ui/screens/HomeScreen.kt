package com.example.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.AudioSourceOption
import com.example.model.RecorderLiveState
import com.example.model.RecorderSettings
import com.example.model.RecordingPhase
import com.example.model.formatDuration
import com.example.service.ScreenRecordTileService
import com.example.ui.components.FloatingWidgetPreviewCard
import com.example.ui.components.OneUiActionRow
import com.example.ui.components.OneUiCard
import com.example.ui.components.OneUiDivider
import com.example.ui.components.OneUiRadioOptionRow
import com.example.ui.components.OneUiSectionHeader
import com.example.ui.components.OneUiSwitchRow
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PauseAmber
import com.example.ui.theme.RecordRed
import com.example.ui.theme.SuccessGreen

@Composable
fun HomeScreen(
    liveState: RecorderLiveState,
    settings: RecorderSettings,
    canDrawOverlays: Boolean,
    hasNotificationPermission: Boolean,
    hasMicPermission: Boolean,
    onStartRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelCountdown: () -> Unit,
    onToggleFloatingBar: () -> Unit,
    onToggleDrawOverlay: () -> Unit,
    onAudioSourceSelected: (AudioSourceOption) -> Unit,
    onNotificationShortcutChanged: (Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestMicPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Large One UI Header
            item {
                Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${settings.videoQuality.label}  •  ${settings.frameRate.fps} fps",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StatusBadgePill(phase = liveState.phase)
                    }
                }
            }

            // Primary Capture Control Hero Card
            item {
                HeroCaptureCard(
                    liveState = liveState,
                    onStart = onStartRecording,
                    onPause = onPauseRecording,
                    onResume = onResumeRecording,
                    onStop = onStopRecording,
                    onCancelCountdown = onCancelCountdown,
                    onToggleFloatingBar = onToggleFloatingBar,
                )
            }

            // Interactive Draggable Floating Control Widget Preview
            item {
                FloatingWidgetPreviewCard(
                    livePhase = liveState.phase,
                    liveElapsedMillis = liveState.elapsedMillis,
                    isSystemOverlayVisible = liveState.isFloatingBarVisible,
                    onToggleSystemOverlay = {
                        if (canDrawOverlays) {
                            onToggleFloatingBar()
                        } else {
                            onRequestOverlayPermission()
                        }
                    },
                    onPause = onPauseRecording,
                    onResume = onResumeRecording,
                    onStop = onStopRecording,
                    onToggleDraw = onToggleDrawOverlay,
                )
            }

            // Permissions checklist (compact, only shows missing ones cleanly)
            if (!canDrawOverlays || !hasNotificationPermission ||
                (settings.audioSource != AudioSourceOption.NO_SOUND && !hasMicPermission)
            ) {
                item {
                    Column {
                        OneUiSectionHeader(title = "Permissions")
                        OneUiCard {
                            var added = false
                            if (!canDrawOverlays) {
                                OneUiActionRow(
                                    icon = Icons.Rounded.Layers,
                                    title = stringResource(R.string.home_permission_overlay_title),
                                    subtitle = stringResource(R.string.home_permission_overlay_desc),
                                    trailing = {
                                        FilledTonalButton(
                                            onClick = onRequestOverlayPermission,
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier.testTag("grant_overlay_button"),
                                        ) {
                                            Text(stringResource(R.string.home_grant))
                                        }
                                    },
                                    onClick = onRequestOverlayPermission,
                                    testTag = "permission_overlay_row",
                                )
                                added = true
                            }
                            if (!hasNotificationPermission) {
                                if (added) OneUiDivider()
                                OneUiActionRow(
                                    icon = Icons.Rounded.NotificationsActive,
                                    title = stringResource(R.string.home_permission_notif_title),
                                    subtitle = stringResource(R.string.home_permission_notif_desc),
                                    trailing = {
                                        FilledTonalButton(
                                            onClick = onRequestNotificationPermission,
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier.testTag("grant_notif_button"),
                                        ) {
                                            Text(stringResource(R.string.home_grant))
                                        }
                                    },
                                    onClick = onRequestNotificationPermission,
                                    testTag = "permission_notif_row",
                                )
                                added = true
                            }
                            if (settings.audioSource != AudioSourceOption.NO_SOUND && !hasMicPermission) {
                                if (added) OneUiDivider()
                                OneUiActionRow(
                                    icon = Icons.Rounded.Mic,
                                    title = stringResource(R.string.home_permission_mic_title),
                                    subtitle = stringResource(R.string.home_permission_mic_desc),
                                    trailing = {
                                        FilledTonalButton(
                                            onClick = onRequestMicPermission,
                                            shape = RoundedCornerShape(18.dp),
                                            modifier = Modifier.testTag("grant_mic_button"),
                                        ) {
                                            Text(stringResource(R.string.home_grant))
                                        }
                                    },
                                    onClick = onRequestMicPermission,
                                    testTag = "permission_mic_row",
                                )
                            }
                        }
                    }
                }
            }

            // Authentic One UI Sound Settings Card
            item {
                Column {
                    OneUiSectionHeader(title = stringResource(R.string.home_sound_settings))
                    OneUiCard {
                        OneUiRadioOptionRow(
                            icon = Icons.Rounded.VolumeOff,
                            title = stringResource(R.string.audio_none),
                            subtitle = stringResource(R.string.audio_none_desc),
                            selected = settings.audioSource == AudioSourceOption.NO_SOUND,
                            onClick = { onAudioSourceSelected(AudioSourceOption.NO_SOUND) },
                            testTag = "audio_option_none",
                        )
                        OneUiDivider()
                        OneUiRadioOptionRow(
                            icon = Icons.Rounded.GraphicEq,
                            title = stringResource(R.string.audio_media),
                            subtitle = stringResource(R.string.audio_media_desc),
                            selected = settings.audioSource == AudioSourceOption.MEDIA,
                            onClick = { onAudioSourceSelected(AudioSourceOption.MEDIA) },
                            testTag = "audio_option_media",
                        )
                        OneUiDivider()
                        OneUiRadioOptionRow(
                            icon = Icons.Rounded.Mic,
                            title = stringResource(R.string.audio_media_mic),
                            subtitle = stringResource(R.string.audio_media_mic_desc),
                            selected = settings.audioSource == AudioSourceOption.MEDIA_AND_MIC,
                            onClick = { onAudioSourceSelected(AudioSourceOption.MEDIA_AND_MIC) },
                            testTag = "audio_option_media_mic",
                        )
                    }
                    Text(
                        text = stringResource(R.string.home_media_capture_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    )
                }
            }

            // Shortcuts: Notification Bar & Quick Settings Tile
            item {
                Column {
                    OneUiSectionHeader(title = stringResource(R.string.settings_section_controls))
                    OneUiCard {
                        OneUiSwitchRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = stringResource(R.string.home_show_shortcut_notif),
                            subtitle = stringResource(R.string.home_show_shortcut_notif_desc),
                            checked = settings.persistentNotificationShortcut,
                            onCheckedChange = onNotificationShortcutChanged,
                            testTag = "switch_notification_shortcut",
                        )
                        OneUiDivider()
                        val requestTile: () -> Unit = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val sbm = context.getSystemService(StatusBarManager::class.java)
                                sbm?.requestAddTileService(
                                    ComponentName(context, ScreenRecordTileService::class.java),
                                    context.getString(R.string.tile_label),
                                    Icon.createWithResource(context, R.drawable.ic_notif_record),
                                    ContextCompat.getMainExecutor(context),
                                ) { resultCode ->
                                    if (resultCode == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.home_quick_tile_added),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            } else {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.home_quick_tile_tip),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                        OneUiActionRow(
                            icon = Icons.Rounded.DashboardCustomize,
                            title = stringResource(R.string.home_quick_tile_title),
                            subtitle = stringResource(R.string.home_quick_tile_desc),
                            trailing = {
                                FilledTonalButton(
                                    onClick = requestTile,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.testTag("add_quick_tile_button"),
                                ) {
                                    Text(stringResource(R.string.home_quick_tile_add))
                                }
                            },
                            onClick = requestTile,
                            testTag = "quick_tile_row",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCaptureCard(
    liveState: RecorderLiveState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onCancelCountdown: () -> Unit,
    onToggleFloatingBar: () -> Unit,
) {
    val isRecording = liveState.phase == RecordingPhase.RECORDING
    val isPaused = liveState.phase == RecordingPhase.PAUSED
    val isActive = liveState.isActive
    val isCountdown = liveState.phase == RecordingPhase.COUNTDOWN

    val accentColor by animateColorAsState(
        targetValue = when (liveState.phase) {
            RecordingPhase.RECORDING -> RecordRed
            RecordingPhase.PAUSED -> PauseAmber
            RecordingPhase.COUNTDOWN -> MaterialTheme.colorScheme.primary
            RecordingPhase.IDLE -> MaterialTheme.colorScheme.primary
        },
        label = "hero_accent",
    )

    val infiniteTransition = rememberInfiniteTransition(label = "hero_dot")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.28f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "hero_pulse",
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.08f),
                            Color.Transparent,
                        )
                    )
                )
                .padding(22.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Status ring / timer readout
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isCountdown) {
                            Text(
                                text = liveState.countdownRemaining.toString(),
                                color = Color.White,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 28.sp,
                            )
                        } else {
                            Icon(
                                imageVector = when {
                                    isPaused -> Icons.Rounded.Pause
                                    isRecording -> Icons.Rounded.FiberManualRecord
                                    else -> Icons.Rounded.FiberManualRecord
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .size(30.dp)
                                    .graphicsLayer { alpha = if (isRecording) pulseAlpha else 1f },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = when {
                        isActive -> formatDuration(liveState.elapsedMillis)
                        isCountdown -> stringResource(
                            R.string.home_status_countdown,
                            liveState.countdownRemaining
                        )
                        else -> stringResource(R.string.home_status_ready)
                    },
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = if (isActive) JetBrainsMono else MaterialTheme.typography.headlineMedium.fontFamily
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = when (liveState.phase) {
                        RecordingPhase.RECORDING -> stringResource(R.string.home_status_recording)
                        RecordingPhase.PAUSED -> stringResource(R.string.home_status_paused)
                        RecordingPhase.COUNTDOWN -> "Get ready to capture your screen"
                        RecordingPhase.IDLE -> "Capture apps, games, and tutorials smoothly"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(20.dp))

                AnimatedVisibility(visible = !isActive && !isCountdown) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onStart,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("start_recording_button"),
                            shape = RoundedCornerShape(27.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FiberManualRecord,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.home_start_recording),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        FilledTonalButton(
                            onClick = onToggleFloatingBar,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("hero_floating_bar_button"),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (liveState.isFloatingBarVisible) {
                                        R.string.home_close_floating_bar
                                    } else {
                                        R.string.home_open_floating_bar
                                    }
                                ),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = isCountdown) {
                    FilledTonalButton(
                        onClick = onCancelCountdown,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("cancel_countdown_button"),
                        shape = RoundedCornerShape(25.dp),
                    ) {
                        Text(stringResource(R.string.home_countdown_cancel))
                    }
                }

                AnimatedVisibility(visible = isActive) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FilledTonalButton(
                            onClick = if (isPaused) onResume else onPause,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("pause_resume_button"),
                            shape = RoundedCornerShape(26.dp),
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (isPaused) R.string.home_resume else R.string.home_pause
                                ),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        Button(
                            onClick = onStop,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("stop_recording_button"),
                            shape = RoundedCornerShape(26.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RecordRed,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.home_stop),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBadgePill(phase: RecordingPhase) {
    val (label, color) = when (phase) {
        RecordingPhase.RECORDING -> "REC" to RecordRed
        RecordingPhase.PAUSED -> "PAUSED" to PauseAmber
        RecordingPhase.COUNTDOWN -> "READY" to MaterialTheme.colorScheme.primary
        RecordingPhase.IDLE -> "IDLE" to SuccessGreen
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = color.copy(alpha = 0.14f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (phase == RecordingPhase.IDLE) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(13.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(color),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
