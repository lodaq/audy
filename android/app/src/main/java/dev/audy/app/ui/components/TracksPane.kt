package dev.audy.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.audy.app.model.PlaybackState
import dev.audy.app.model.PlayerSnapshot
import dev.audy.app.model.Track
import dev.audy.app.model.formatDuration
import dev.audy.app.ui.AudyUiState
import dev.audy.app.ui.theme.LocalAudyColors
import dev.audy.design.AudyTokens
import kotlin.math.roundToInt

@Composable
fun TracksPane(
    uiState: AudyUiState,
    player: PlayerSnapshot,
    onExpandSidebar: () -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onAddTracks: () -> Unit,
    onStartRenamePlaylist: () -> Unit,
    onCommitRenamePlaylist: (String) -> Unit,
    onCancelRenamePlaylist: () -> Unit,
    onRequestDeletePlaylist: () -> Unit,
    onTrackClick: (String) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onStartRenameTrack: (String) -> Unit,
    onCommitRenameTrack: (String, String) -> Unit,
    onCancelRenameTrack: () -> Unit,
    onRemoveTrack: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAudyColors.current
    val selected = uiState.selectedPlaylist
    var playlistMenuOpen by remember { mutableStateOf(false) }
    var compactSwitcherOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AudyTokens.Radius.Lg))
            .background(colors.surface)
            .border(1.dp, colors.outline.copy(alpha = 0.45f), RoundedCornerShape(AudyTokens.Radius.Lg))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Minimal Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (uiState.sidebarCollapsed) {
                IconButton(
                    onClick = onExpandSidebar,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
                        .background(colors.surfaceContainer),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Expand sidebar",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (uiState.sidebarCollapsed && uiState.editingPlaylistName && selected != null) {
                InlineEditField(
                    initialValue = selected,
                    onCommit = onCommitRenamePlaylist,
                    onCancel = onCancelRenamePlaylist,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = selected ?: "Library",
                        color = colors.onSurface,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (uiState.sidebarCollapsed && uiState.playlists.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { compactSwitcherOpen = true },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Switch playlist",
                                    tint = colors.onSurfaceVariant,
                                )
                            }
                            DropdownMenu(
                                expanded = compactSwitcherOpen,
                                onDismissRequest = { compactSwitcherOpen = false },
                                containerColor = colors.surfaceContainerHigh,
                            ) {
                                uiState.playlists.forEach { pl ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${pl.name} (${pl.trackCount})",
                                                color = if (pl.name == selected) colors.primary else colors.onSurface,
                                                fontWeight = if (pl.name == selected) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            compactSwitcherOpen = false
                                            onSelectPlaylist(pl.name)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onAddTracks,
                enabled = selected != null,
                shape = RoundedCornerShape(AudyTokens.Radius.Sm),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    text = " Add tracks",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (selected != null) {
                Box {
                    IconButton(
                        onClick = { playlistMenuOpen = true },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Playlist options",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = playlistMenuOpen,
                        onDismissRequest = { playlistMenuOpen = false },
                        containerColor = colors.surfaceContainerHigh,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Rename", color = colors.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.onSurfaceVariant) },
                            onClick = {
                                playlistMenuOpen = false
                                onStartRenamePlaylist()
                            },
                        )
                        val canDelete = uiState.playlists.size > 1
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Delete playlist",
                                    color = if (canDelete) colors.error else colors.onSurfaceVariant.copy(alpha = 0.5f),
                                )
                            },
                            enabled = canDelete,
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    null,
                                    tint = if (canDelete) colors.error else colors.onSurfaceVariant.copy(alpha = 0.5f),
                                )
                            },
                            onClick = {
                                playlistMenuOpen = false
                                onRequestDeletePlaylist()
                            },
                        )
                    }
                }
            }
        }

        // Metadata line
        val count = uiState.tracks.size
        val noun = if (count == 1) "track" else "tracks"
        val totalStr = if (count == 0) "0:00" else formatDuration(uiState.totalDurationMs)
        Text(
            text = "$count $noun · $totalStr",
            color = colors.onSurfaceVariant,
            fontSize = 12.sp,
        )

        // Track list or empty state
        if (uiState.tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No tracks yet. Choose Add tracks to start this playlist.",
                    color = colors.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            }
        } else {
            val rowHeightPx = with(LocalDensity.current) { 52.dp.toPx() }
            var draggingIndex by remember { mutableIntStateOf(-1) }
            var dragOffsetY by remember { mutableFloatStateOf(0f) }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(uiState.tracks, key = { _, track -> track.uri }) { index, track ->
                    val active = player.currentUri == track.uri && player.originPlaylist == selected
                    val isDragging = draggingIndex == index

                    TrackRow(
                        index = index,
                        totalCount = uiState.tracks.size,
                        track = track,
                        active = active,
                        isPlaying = active && player.state == PlaybackState.PLAYING,
                        isEditing = uiState.editingTrackUri == track.uri,
                        dragTranslationY = if (isDragging) dragOffsetY else 0f,
                        isDragging = isDragging,
                        rowHeightPx = rowHeightPx,
                        onDragStart = {
                            draggingIndex = index
                            dragOffsetY = 0f
                        },
                        onDragDelta = { delta ->
                            dragOffsetY += delta
                            val targetShift = (dragOffsetY / rowHeightPx).roundToInt()
                            val currentIdx = draggingIndex
                            if (targetShift != 0 && currentIdx in uiState.tracks.indices) {
                                val nextIdx = (currentIdx + targetShift).coerceIn(0, uiState.tracks.lastIndex)
                                if (nextIdx != currentIdx) {
                                    onMoveTrack(currentIdx, nextIdx)
                                    draggingIndex = nextIdx
                                    dragOffsetY -= (nextIdx - currentIdx) * rowHeightPx
                                }
                            }
                        },
                        onDragEnd = {
                            draggingIndex = -1
                            dragOffsetY = 0f
                        },
                        onClick = { onTrackClick(track.uri) },
                        onMoveUp = { onMoveTrack(index, index - 1) },
                        onMoveDown = { onMoveTrack(index, index + 1) },
                        onStartRename = { onStartRenameTrack(track.uri) },
                        onCommitRename = { newTitle -> onCommitRenameTrack(track.uri, newTitle) },
                        onCancelRename = onCancelRenameTrack,
                        onRemove = { onRemoveTrack(track.uri) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    index: Int,
    totalCount: Int,
    track: Track,
    active: Boolean,
    isPlaying: Boolean,
    isEditing: Boolean,
    dragTranslationY: Float,
    isDragging: Boolean,
    rowHeightPx: Float,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onClick: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onStartRename: () -> Unit,
    onCommitRename: (String) -> Unit,
    onCancelRename: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = LocalAudyColors.current
    var menuOpen by remember { mutableStateOf(false) }

    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    val rowBg = when {
        isDragging -> colors.surfaceContainerHigh
        active -> colors.primary.copy(alpha = 0.14f)
        else -> colors.surfaceContainer.copy(alpha = 0.55f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer { translationY = dragTranslationY }
            .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
            .background(rowBg)
            .clickable(enabled = !isEditing, onClick = onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Drag grip handle
        Icon(
            imageVector = Icons.Rounded.DragIndicator,
            contentDescription = "Reorder track",
            tint = colors.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier
                .size(28.dp)
                .padding(4.dp)
                .pointerInput(rowHeightPx) {
                    detectVerticalDragGestures(
                        onDragStart = { currentOnDragStart() },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            currentOnDragDelta(dragAmount)
                        },
                        onDragEnd = { currentOnDragEnd() },
                        onDragCancel = { currentOnDragEnd() },
                    )
                },
        )

        // Track number or Equalizer indicator
        Box(
            modifier = Modifier.width(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (active) {
                EqualizerBars(animating = isPlaying)
            } else {
                Text(
                    text = "${index + 1}",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }

        // Title or inline edit
        if (isEditing) {
            InlineEditField(
                initialValue = track.title,
                onCommit = onCommitRename,
                onCancel = onCancelRename,
                modifier = Modifier.weight(1f),
            )
        } else {
            Text(
                text = track.title,
                color = when {
                    !track.isAvailable -> colors.onSurfaceVariant.copy(alpha = 0.6f)
                    active -> colors.primary
                    else -> colors.onSurface
                },
                fontSize = 14.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        // Duration
        Text(
            text = formatDuration(track.durationMs),
            color = colors.onSurfaceVariant,
            fontSize = 12.sp,
        )

        // Track Menu
        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                containerColor = colors.surfaceContainerHigh,
            ) {
                DropdownMenuItem(
                    text = { Text("Rename", color = colors.onSurface) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = colors.onSurfaceVariant) },
                    onClick = {
                        menuOpen = false
                        onStartRename()
                    },
                )
                if (index > 0) {
                    DropdownMenuItem(
                        text = { Text("Move up", color = colors.onSurface) },
                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null, tint = colors.onSurfaceVariant) },
                        onClick = {
                            menuOpen = false
                            onMoveUp()
                        },
                    )
                }
                if (index < totalCount - 1) {
                    DropdownMenuItem(
                        text = { Text("Move down", color = colors.onSurface) },
                        leadingIcon = { Icon(Icons.Rounded.ArrowDownward, null, tint = colors.onSurfaceVariant) },
                        onClick = {
                            menuOpen = false
                            onMoveDown()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Remove from playlist", color = colors.error) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = colors.error) },
                    onClick = {
                        menuOpen = false
                        onRemove()
                    },
                )
            }
        }
    }
}

@Composable
private fun EqualizerBars(animating: Boolean) {
    val colors = LocalAudyColors.current
    val transition = rememberInfiniteTransition(label = "eq")
    val bar1 by if (animating) {
        transition.animateFloat(
            initialValue = 4f,
            targetValue = 14f,
            animationSpec = infiniteRepeatable(tween(380, easing = LinearEasing), AnimRepeatMode.Reverse),
            label = "b1",
        )
    } else remember { mutableFloatStateOf(7f) }
    val bar2 by if (animating) {
        transition.animateFloat(
            initialValue = 14f,
            targetValue = 5f,
            animationSpec = infiniteRepeatable(tween(460, easing = LinearEasing), AnimRepeatMode.Reverse),
            label = "b2",
        )
    } else remember { mutableFloatStateOf(12f) }
    val bar3 by if (animating) {
        transition.animateFloat(
            initialValue = 6f,
            targetValue = 13f,
            animationSpec = infiniteRepeatable(tween(320, easing = LinearEasing), AnimRepeatMode.Reverse),
            label = "b3",
        )
    } else remember { mutableFloatStateOf(9f) }

    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(16.dp),
    ) {
        Box(Modifier.width(3.dp).height(bar1.dp).clip(RoundedCornerShape(1.5.dp)).background(colors.primary))
        Box(Modifier.width(3.dp).height(bar2.dp).clip(RoundedCornerShape(1.5.dp)).background(colors.primary))
        Box(Modifier.width(3.dp).height(bar3.dp).clip(RoundedCornerShape(1.5.dp)).background(colors.primary))
    }
}

@Composable
fun InlineEditField(
    initialValue: String,
    onCommit: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAudyColors.current
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
            .background(colors.surfaceContainerHigh)
            .border(1.dp, colors.primary, RoundedCornerShape(AudyTokens.Radius.Sm))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = TextStyle(color = colors.onSurface, fontSize = 14.sp),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onCommit(text) }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
        )
        IconButton(onClick = { onCommit(text) }, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Rounded.Check, "Save name", tint = colors.primary, modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onCancel, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Rounded.Close, "Cancel rename", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}
