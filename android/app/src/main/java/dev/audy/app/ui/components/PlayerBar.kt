package dev.audy.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.audy.app.model.PlaybackState
import dev.audy.app.model.PlayerSnapshot
import dev.audy.app.model.RepeatMode
import dev.audy.app.model.formatDuration
import dev.audy.app.ui.theme.LocalAudyColors
import dev.audy.design.AudyTokens
import kotlinx.coroutines.delay

@Composable
fun PlayerBar(
    player: PlayerSnapshot,
    hasTracks: Boolean,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onPlayAll: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAudyColors.current
    val active = player.currentUri != null
    val isPlaying = player.state == PlaybackState.PLAYING

    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var livePositionMs by remember(player.currentUri, player.positionMs) {
        mutableLongStateOf(player.positionMs)
    }
    var showVolumeRow by remember { mutableStateOf(false) }

    // Smooth UI progress interpolation only while actively playing
    LaunchedEffect(isPlaying, player.currentUri, player.positionMs, player.durationMs) {
        livePositionMs = player.positionMs
        if (!isPlaying) return@LaunchedEffect
        var lastTick = System.currentTimeMillis()
        while (true) {
            delay(250L)
            val now = System.currentTimeMillis()
            val delta = now - lastTick
            lastTick = now
            if (!dragging) {
                val maxDur = player.durationMs.coerceAtLeast(0L)
                livePositionMs = if (maxDur > 0L) (livePositionMs + delta).coerceAtMost(maxDur) else livePositionMs + delta
            }
        }
    }

    val durationMs = player.durationMs.coerceAtLeast(0L)
    val displayedMs = if (dragging && durationMs > 0L) {
        (dragFraction * durationMs).toLong()
    } else {
        livePositionMs
    }
    val sliderValue = when {
        dragging -> dragFraction
        durationMs > 0L -> (livePositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AudyTokens.Radius.Md))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outline.copy(alpha = 0.45f), RoundedCornerShape(AudyTokens.Radius.Md))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Now Playing title + origin
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = player.title ?: "Playback stopped",
                    color = colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val origin = player.originPlaylist
                if (!origin.isNullOrBlank()) {
                    Text(
                        text = origin,
                        color = colors.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = { showVolumeRow = !showVolumeRow },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Volume",
                    tint = if (showVolumeRow) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Progress Bar + Timestamps
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = formatDuration(displayedMs),
                color = colors.onSurfaceVariant,
                fontSize = 11.sp,
                modifier = Modifier.width(40.dp),
            )
            Slider(
                value = sliderValue,
                enabled = active && durationMs > 0L,
                onValueChange = { fraction ->
                    dragging = true
                    dragFraction = fraction
                },
                onValueChangeFinished = {
                    if (durationMs > 0L) {
                        val target = (dragFraction * durationMs).toLong()
                        livePositionMs = target
                        onSeekTo(target)
                    }
                    dragging = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = colors.primary,
                    activeTrackColor = colors.primary,
                    inactiveTrackColor = colors.surfaceContainerHigh,
                    disabledThumbColor = colors.onSurfaceVariant.copy(alpha = 0.4f),
                    disabledActiveTrackColor = colors.onSurfaceVariant.copy(alpha = 0.2f),
                    disabledInactiveTrackColor = colors.surfaceContainerHigh,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp),
            )
            Text(
                text = formatDuration(if (durationMs > 0L) durationMs else null),
                color = colors.onSurfaceVariant,
                fontSize = 11.sp,
            )
        }

        // Transport Controls Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
                    .background(
                        if (player.prefs.shuffle) colors.primary.copy(alpha = 0.16f)
                        else colors.surface.copy(alpha = 0f)
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (player.prefs.shuffle) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(
                onClick = onPrevious,
                enabled = active,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = if (active) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(24.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .clickable(enabled = active || hasTracks, onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = colors.onPrimary,
                    modifier = Modifier.size(26.dp),
                )
            }

            IconButton(
                onClick = onNext,
                enabled = active,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = if (active) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(24.dp),
                )
            }

            val repeatActive = player.prefs.repeat != RepeatMode.OFF
            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
                    .background(
                        if (repeatActive) colors.primary.copy(alpha = 0.16f)
                        else colors.surface.copy(alpha = 0f)
                    ),
            ) {
                Icon(
                    imageVector = if (player.prefs.repeat == RepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = "Repeat mode: ${player.prefs.repeat.label}",
                    tint = if (repeatActive) colors.primary else colors.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(
                onClick = onPlayAll,
                enabled = hasTracks,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = "Play all tracks in order",
                    tint = if (hasTracks) colors.onSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Expandable Volume Slider
        AnimatedVisibility(visible = showVolumeRow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Volume",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                )
                Slider(
                    value = player.prefs.volume.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { onVolumeChange(it.toInt()) },
                    colors = SliderDefaults.colors(
                        thumbColor = colors.primary,
                        activeTrackColor = colors.primary,
                        inactiveTrackColor = colors.surfaceContainerHigh,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                )
                Text(
                    text = "${player.prefs.volume}%",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.width(36.dp),
                )
            }
        }
    }
}
