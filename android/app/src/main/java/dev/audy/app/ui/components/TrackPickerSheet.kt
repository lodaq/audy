package dev.audy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.audy.app.data.PickerEntry
import dev.audy.app.ui.PickerUiState
import dev.audy.app.ui.theme.LocalAudyColors
import dev.audy.design.AudyTokens

@Composable
fun TrackPickerSheet(
    playlistName: String,
    picker: PickerUiState,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onLaunchSystemPicker: () -> Unit,
    onNavigateUp: () -> Unit,
    onNavigatePath: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleSelect: (String) -> Unit,
    onClearSelection: () -> Unit,
    onCancel: () -> Unit,
    onAddSelected: () -> Unit,
) {
    val colors = LocalAudyColors.current
    var pathDraft by remember(picker.currentDir) { mutableStateOf(picker.currentDir) }

    val filtered = remember(picker.entries, picker.query) {
        val q = picker.query.trim()
        if (q.isEmpty()) picker.entries
        else picker.entries.filter { it.name.contains(q, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
                    .background(colors.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Add tracks",
                    color = colors.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Playlist: $playlistName",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onLaunchSystemPicker,
                shape = RoundedCornerShape(AudyTokens.Radius.Sm),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp),
            ) {
                Icon(Icons.Rounded.FolderOpen, null, tint = colors.primary, modifier = Modifier.size(16.dp))
                Text(" System files", color = colors.onSurface, fontSize = 12.sp)
            }
            IconButton(onClick = onCancel, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Close, "Close", tint = colors.onSurfaceVariant)
            }
        }

        if (!hasAudioPermission) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AudyTokens.Radius.Md))
                    .background(colors.primary.copy(alpha = 0.12f))
                    .border(1.dp, colors.primary.copy(alpha = 0.35f), RoundedCornerShape(AudyTokens.Radius.Md))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Allow audio permission to browse device folders directly.",
                    color = colors.onSurface,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = onRequestPermission,
                    shape = RoundedCornerShape(AudyTokens.Radius.Sm),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Text("Allow", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Main Browser Container
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(AudyTokens.Radius.Lg))
                .background(colors.surfaceContainer)
                .border(1.dp, colors.primary.copy(alpha = 0.22f), RoundedCornerShape(AudyTokens.Radius.Lg))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Path Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = onNavigateUp,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
                        .background(colors.surfaceContainerHigh),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowUpward,
                        contentDescription = "Go to parent folder",
                        tint = colors.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
                        .background(colors.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    BasicTextField(
                        value = pathDraft,
                        onValueChange = { pathDraft = it },
                        singleLine = true,
                        textStyle = TextStyle(color = colors.onSurface, fontSize = 13.sp),
                        cursorBrush = SolidColor(colors.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { onNavigatePath(pathDraft) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Live Filter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
                    .background(colors.surfaceContainerHigh)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (picker.query.isEmpty()) {
                        Text(
                            text = "Filter this folder",
                            color = colors.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    BasicTextField(
                        value = picker.query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = colors.onSurface, fontSize = 13.sp),
                        cursorBrush = SolidColor(colors.primary),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (picker.query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(22.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear filter",
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            // Entries
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    picker.loading -> {
                        CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(28.dp))
                    }
                    picker.error != null -> {
                        Text(text = picker.error, color = colors.error, fontSize = 13.sp)
                    }
                    filtered.isEmpty() -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicOff,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = if (picker.query.isNotBlank()) {
                                    "No files match this filter."
                                } else {
                                    "No audio files or folders in this location."
                                },
                                color = colors.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(filtered, key = { it.path }) { entry ->
                                PickerRow(
                                    entry = entry,
                                    selected = entry.uri in picker.selectedUris,
                                    onClick = {
                                        if (entry.isDir) onNavigatePath(entry.path)
                                        else onToggleSelect(entry.uri)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = colors.outline.copy(alpha = 0.35f))

            // Footer Actions
            val count = picker.selectedUris.size
            val noun = if (count == 1) "track" else "tracks"
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (count == 0) "No tracks selected" else "$count $noun selected",
                    color = if (count > 0) colors.primary else colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onClearSelection,
                    enabled = count > 0,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text("Clear", color = if (count > 0) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.4f))
                }
                TextButton(
                    onClick = onCancel,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Text("Cancel", color = colors.onSurfaceVariant)
                }
                Button(
                    onClick = onAddSelected,
                    enabled = count > 0,
                    shape = RoundedCornerShape(AudyTokens.Radius.Sm),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (count == 0) " Add" else " Add $count",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun PickerRow(
    entry: PickerEntry,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalAudyColors.current
    val bg = if (!entry.isDir && selected) {
        colors.primary.copy(alpha = 0.16f)
    } else {
        colors.surfaceContainerHigh
    }
    val fg = if (!entry.isDir && selected) colors.primary else colors.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(AudyTokens.Radius.Sm))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = if (entry.isDir) Icons.Rounded.Folder else Icons.Rounded.AudioFile,
            contentDescription = null,
            tint = if (entry.isDir || selected) colors.primary else colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = entry.name,
            color = fg,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (entry.isDir) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
