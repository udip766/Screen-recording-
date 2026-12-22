package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.RecordingPhase
import com.example.model.formatDuration
import com.example.ui.theme.FloatingPillBg
import com.example.ui.theme.FloatingPillButtonBg
import com.example.ui.theme.FloatingPillStroke
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OneUiBlue
import com.example.ui.theme.PauseAmber
import com.example.ui.theme.RecordRed
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Interactive in-app preview of the exact draggable Samsung One UI floating control widget.
 * Users can drag the pill across the stage, test Pause/Resume/Stop/Draw/Collapse, or launch
 * the real system overlay over other apps.
 */
@Composable
fun FloatingWidgetPreviewCard(
    livePhase: RecordingPhase,
    liveElapsedMillis: Long,
    isSystemOverlayVisible: Boolean,
    onToggleSystemOverlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onToggleDraw: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLiveActive = livePhase == RecordingPhase.RECORDING || livePhase == RecordingPhase.PAUSED

    var previewPaused by remember { mutableStateOf(false) }
    var previewDrawing by remember { mutableStateOf(false) }
    var previewCompact by remember { mutableStateOf(false) }
    var previewSeconds by remember { mutableIntStateOf(18) }

    LaunchedEffect(isLiveActive, previewPaused) {
        if (!isLiveActive && !previewPaused) {
            while (true) {
                delay(1000L)
                previewSeconds = (previewSeconds + 1) % 3600
            }
        }
    }

    val effectivePaused = if (isLiveActive) livePhase == RecordingPhase.PAUSED else previewPaused
    val displayTimer = if (isLiveActive) {
        formatDuration(liveElapsedMillis)
    } else {
        formatDuration(previewSeconds * 1000L)
    }

    OneUiCard(modifier = modifier) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_widget_preview_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.home_widget_preview_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onToggleSystemOverlay,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.testTag("toggle_floating_overlay_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSystemOverlayVisible) "Hide" else "Launch",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Draggable interactive stage
            val dotColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            val gradTop = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            val gradBottom = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(gradTop, gradBottom)))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(20.dp),
                    ),
            ) {
                val density = LocalDensity.current
                val stageWidthPx = with(density) { maxWidth.toPx() }
                val stageHeightPx = with(density) { maxHeight.toPx() }

                var pillWidthPx by remember { mutableFloatStateOf(with(density) { 260.dp.toPx() }) }
                var pillHeightPx by remember { mutableFloatStateOf(with(density) { 52.dp.toPx() }) }
                var offsetX by remember { mutableFloatStateOf(-1f) }
                var offsetY by remember { mutableFloatStateOf(-1f) }

                LaunchedEffect(stageWidthPx, stageHeightPx, pillWidthPx, pillHeightPx) {
                    val margin = with(density) { 10.dp.toPx() }
                    val maxX = (stageWidthPx - pillWidthPx - margin).coerceAtLeast(margin)
                    val maxY = (stageHeightPx - pillHeightPx - margin).coerceAtLeast(margin)
                    if (offsetX < 0f || offsetY < 0f) {
                        offsetX = ((stageWidthPx - pillWidthPx) / 2f).coerceIn(margin, maxX)
                        offsetY = ((stageHeightPx - pillHeightPx) / 2f).coerceIn(margin, maxY)
                    } else {
                        offsetX = offsetX.coerceIn(margin, maxX)
                        offsetY = offsetY.coerceIn(margin, maxY)
                    }
                }

                // Subtle grid dots background
                Canvas(modifier = Modifier.matchParentSize()) {
                    val step = 22.dp.toPx()
                    var x = step
                    while (x < size.width) {
                        var y = step
                        while (y < size.height) {
                            drawCircle(color = dotColor, radius = 1.3.dp.toPx(), center = Offset(x, y))
                            y += step
                        }
                        x += step
                    }
                }

                val infiniteTransition = rememberInfiniteTransition(label = "rec_pulse")
                val pulseAlpha by infiniteTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 0.28f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 650),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "pulse_alpha",
                )
                val indicatorColor by animateColorAsState(
                    targetValue = if (effectivePaused) PauseAmber else RecordRed,
                    label = "indicator_color",
                )

                val marginPx = with(density) { 10.dp.toPx() }

                Surface(
                    modifier = Modifier
                        .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                        .onSizeChanged {
                            pillWidthPx = it.width.toFloat()
                            pillHeightPx = it.height.toFloat()
                        }
                        .shadow(10.dp, RoundedCornerShape(28.dp), ambientColor = Color.Black.copy(alpha = 0.25f))
                        .border(1.dp, FloatingPillStroke, RoundedCornerShape(28.dp))
                        .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                        .pointerInput(stageWidthPx, stageHeightPx, pillWidthPx, pillHeightPx) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val maxX = (stageWidthPx - pillWidthPx - marginPx).coerceAtLeast(marginPx)
                                val maxY = (stageHeightPx - pillHeightPx - marginPx).coerceAtLeast(marginPx)
                                offsetX = (offsetX + dragAmount.x).coerceIn(marginPx, maxX)
                                offsetY = (offsetY + dragAmount.y).coerceIn(marginPx, maxY)
                            }
                        }
                        .testTag("floating_widget_preview_pill"),
                    shape = RoundedCornerShape(28.dp),
                    color = FloatingPillBg,
                ) {
                    Row(
                        modifier = Modifier
                            .height(52.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Drag handle grip
                        Box(
                            modifier = Modifier
                                .padding(start = 4.dp, end = 6.dp)
                                .width(4.dp)
                                .height(20.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.4f)),
                        )

                        // Pulsing status dot + monospace timer
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { if (previewCompact) previewCompact = false }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .graphicsLayer { alpha = if (effectivePaused) 1f else pulseAlpha }
                                    .clip(CircleShape)
                                    .background(indicatorColor),
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = displayTimer,
                                color = Color.White,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                            )
                        }

                        if (previewCompact) {
                            IconButton(
                                onClick = { previewCompact = false },
                                modifier = Modifier.testTag("preview_pill_expand"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = stringResource(R.string.cd_floating_expand),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(Color.White.copy(alpha = 0.2f)),
                            )

                            IconButton(
                                onClick = {
                                    if (isLiveActive) onToggleDraw() else previewDrawing = !previewDrawing
                                },
                                modifier = Modifier.testTag("preview_pill_draw"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.cd_floating_draw),
                                    tint = if (previewDrawing) OneUiBlue else Color.White,
                                    modifier = Modifier.size(19.dp),
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (isLiveActive) {
                                        if (effectivePaused) onResume() else onPause()
                                    } else {
                                        previewPaused = !previewPaused
                                    }
                                },
                                modifier = Modifier.testTag("preview_pill_pause_resume"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(FloatingPillButtonBg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (effectivePaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                        contentDescription = stringResource(
                                            if (effectivePaused) R.string.cd_floating_resume else R.string.cd_floating_pause
                                        ),
                                        tint = if (effectivePaused) PauseAmber else Color.White,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }

                            IconButton(
                                onClick = {
                                    if (isLiveActive) {
                                        onStop()
                                    } else {
                                        previewPaused = false
                                        previewSeconds = 0
                                    }
                                },
                                modifier = Modifier.testTag("preview_pill_stop"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(RecordRed),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = stringResource(R.string.cd_floating_stop),
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            IconButton(
                                onClick = { previewCompact = true },
                                modifier = Modifier.testTag("preview_pill_collapse"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronLeft,
                                    contentDescription = stringResource(R.string.cd_floating_collapse),
                                    tint = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (effectivePaused) "Paused state preview" else "Live draggable preview",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (isSystemOverlayVisible) "Overlay active" else "Tap Launch for system overlay",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSystemOverlayVisible) OneUiBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
