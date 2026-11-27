package dev.audy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.audy.app.model.Playlist
import dev.audy.app.ui.theme.LocalAudyColors
import dev.audy.design.AudyTokens

@Composable
fun SidebarPane(
    playlists: List<Playlist>,
    selectedPlaylist: String?,
    editingPlaylistName: Boolean,
    isCompact: Boolean,
    onSelectPlaylist: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
    onCollapse: () -> Unit,
    onStartRename: () -> Unit,
    onCommitRename: (String) -> Unit,
    onCancelRename: () -> Unit,
    onMovePlaylist: (Int, Int) -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAudyColors.current

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AudyTokens.Radius.Md))
            .background(colors.surfaceContainer)
            .border(1.dp, colors.outline.copy(alpha = 0.45f), RoundedCornerShape(AudyTokens.Radius.Md))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "LIBRARY",
                color = colors.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onCreatePlaylist,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New playlist",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onCollapse,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = "Collapse sidebar",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isCompact) Modifier.heightIn(max = 176.dp) else Modifier.weight(1f)),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(playlists, key = { _, item -> item.name }) { index, playlist ->
                val active = playlist.name == selectedPlaylist
                if (active && editingPlaylistName) {
                    InlinePlaylistRenameRow(
                        initialValue = playlist.name,
                        onCommit = onCommitRename,
                        onCancel = onCancelRename,
                    )
                } else {
                    PlaylistRow(
                        playlist = playlist,
                        active = active,
                        canMoveUp = index > 0,
                        canMoveDown = index < playlists.lastIndex,
                        canDelete = playlists.size > 1,
                        onSelect = { onSelectPlaylist(playlist.name) },
                        onRename = {
                            if (!active) onSelectPlaylist(playlist.name)
                            onStartRename()
                        },
                        onMoveUp = { onMovePlaylist(index, index - 1) },
                        onMoveDown = { onMovePlaylist(index, index + 1) },
                        onDelete = {
                            if (!active) onSelectPlaylist(playlist.name)
                            onRequestDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: Playlist,
    active: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canDelete: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalAudyColors.current
    var menuOpen by remember { mutableStateOf(false) }

    val rowBg = if (active) colors.primary.copy(alpha = 0.14f) else colors.surfaceContainerHigh.copy(alpha = 0.5f)
    val contentColor = if (active) colors.primary else colors.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
            .background(rowBg)
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.List,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = playlist.name,
            color = if (active) colors.primary else colors.onSurface,
            fontSize = 14.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = playlist.trackCount.toString(),
            color = contentColor,
            fontSize = 12.sp,
        )
        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Playlist options",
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
                        onRename()
                    },
                )
                if (canMoveUp) {
                    DropdownMenuItem(
                        text = { Text("Move up", color = colors.onSurface) },
                        leadingIcon = { Icon(Icons.Rounded.ArrowUpward, null, tint = colors.onSurfaceVariant) },
                        onClick = {
                            menuOpen = false
                            onMoveUp()
                        },
                    )
                }
                if (canMoveDown) {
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
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun InlinePlaylistRenameRow(
    initialValue: String,
    onCommit: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val colors = LocalAudyColors.current
    var text by remember(initialValue) { mutableStateOf(initialValue) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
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
