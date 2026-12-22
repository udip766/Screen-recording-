package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FrameRateOption
import com.example.model.RecorderSettings
import com.example.model.VideoQuality
import com.example.ui.components.OneUiActionRow
import com.example.ui.components.OneUiCard
import com.example.ui.components.OneUiDivider
import com.example.ui.components.OneUiSectionHeader
import com.example.ui.components.OneUiSwitchRow
import com.example.ui.theme.JetBrainsMono

@Composable
fun SettingsScreen(
    settings: RecorderSettings,
    activeRefreshHz: Int,
    onQualitySelected: (VideoQuality) -> Unit,
    onFrameRateSelected: (FrameRateOption) -> Unit,
    onCountdownSelected: (Int) -> Unit,
    onAutoFloatingChanged: (Boolean) -> Unit,
    onStartCompactChanged: (Boolean) -> Unit,
    onNotifShortcutChanged: (Boolean) -> Unit,
    onHapticsChanged: (Boolean) -> Unit,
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
            item {
                Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Customize video, controls, and shortcuts",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Video section
            item {
                Column {
                    OneUiSectionHeader(title = stringResource(R.string.settings_section_video))
                    OneUiCard {
                        ChipSelectorBlock(
                            icon = Icons.Rounded.HighQuality,
                            title = stringResource(R.string.settings_quality),
                            options = VideoQuality.entries.map { it to it.key.uppercase() },
                            selected = settings.videoQuality,
                            onSelected = onQualitySelected,
                            tagPrefix = "quality_chip",
                        )
                        OneUiDivider()
                        ChipSelectorBlock(
                            icon = Icons.Rounded.Speed,
                            title = stringResource(R.string.settings_fps),
                            options = FrameRateOption.entries.map { it to "${it.fps} fps" },
                            selected = settings.frameRate,
                            onSelected = onFrameRateSelected,
                            tagPrefix = "fps_chip",
                        )
                        OneUiDivider()
                        ChipSelectorBlock(
                            icon = Icons.Rounded.Timer,
                            title = stringResource(R.string.settings_countdown),
                            options = listOf(
                                0 to stringResource(R.string.settings_countdown_off),
                                3 to "3s",
                                5 to "5s",
                            ),
                            selected = settings.countdownSeconds,
                            onSelected = onCountdownSelected,
                            tagPrefix = "countdown_chip",
                        )
                    }
                }
            }

            // Controls & shortcuts section
            item {
                Column {
                    OneUiSectionHeader(title = stringResource(R.string.settings_section_controls))
                    OneUiCard {
                        OneUiSwitchRow(
                            icon = Icons.Rounded.Layers,
                            title = stringResource(R.string.settings_auto_floating),
                            subtitle = stringResource(R.string.settings_auto_floating_desc),
                            checked = settings.autoShowFloatingBar,
                            onCheckedChange = onAutoFloatingChanged,
                            testTag = "switch_auto_floating",
                        )
                        OneUiDivider()
                        OneUiSwitchRow(
                            icon = Icons.Rounded.Minimize,
                            title = stringResource(R.string.settings_collapse_idle),
                            subtitle = stringResource(R.string.settings_collapse_idle_desc),
                            checked = settings.startFloatingBarCompact,
                            onCheckedChange = onStartCompactChanged,
                            testTag = "switch_start_compact",
                        )
                        OneUiDivider()
                        OneUiSwitchRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = stringResource(R.string.settings_notif_shortcut),
                            subtitle = stringResource(R.string.settings_notif_shortcut_desc),
                            checked = settings.persistentNotificationShortcut,
                            onCheckedChange = onNotifShortcutChanged,
                            testTag = "switch_settings_notif_shortcut",
                        )
                        OneUiDivider()
                        OneUiSwitchRow(
                            icon = Icons.Rounded.Vibration,
                            title = stringResource(R.string.settings_haptics),
                            subtitle = stringResource(R.string.settings_haptics_desc),
                            checked = settings.hapticFeedback,
                            onCheckedChange = onHapticsChanged,
                            testTag = "switch_haptics",
                        )
                    }
                }
            }

            // Display refresh rate section
            item {
                Column {
                    OneUiSectionHeader(title = stringResource(R.string.settings_section_about))
                    OneUiCard {
                        OneUiActionRow(
                            icon = Icons.Rounded.Speed,
                            title = stringResource(R.string.settings_display_rate),
                            subtitle = "Targeting 90 Hz for fluid UI motion",
                            trailing = {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "${activeRefreshHz} Hz",
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            },
                            onClick = {},
                            testTag = "row_display_rate",
                        )
                    }
                }
            }

            // Touch & display section
            item {
                Column {
                    OneUiSectionHeader(title = stringResource(R.string.settings_section_interaction))
                    OneUiCard {
                        OneUiActionRow(
                            icon = Icons.Rounded.TouchApp,
                            title = stringResource(R.string.settings_show_taps),
                            subtitle = stringResource(R.string.settings_show_taps_desc),
                            trailing = {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            onClick = {
                                val devIntent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                                try {
                                    context.startActivity(devIntent)
                                } catch (_: Exception) {
                                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                                }
                            },
                            testTag = "row_show_taps",
                        )
                    }
                }
            }

            // Storage section
            item {
                Column {
                    OneUiSectionHeader(title = stringResource(R.string.settings_section_storage))
                    OneUiCard {
                        OneUiActionRow(
                            icon = Icons.Rounded.Folder,
                            title = stringResource(R.string.settings_save_location),
                            subtitle = stringResource(R.string.settings_save_location_value),
                            trailing = {},
                            onClick = {},
                            testTag = "row_save_location",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> ChipSelectorBlock(
    icon: ImageVector,
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    tagPrefix: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelected(value) },
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_${label.lowercase().replace(" ", "_")}"),
                )
            }
        }
    }
}
