package dev.audy.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.audy.app.ui.components.PlayerBar
import dev.audy.app.ui.components.SidebarPane
import dev.audy.app.ui.components.TrackPickerSheet
import dev.audy.app.ui.components.TracksPane
import dev.audy.app.ui.theme.LocalAudyColors
import dev.audy.design.AudyTokens

@Composable
fun AudyScreen(
    viewModel: AudyViewModel,
    hasAudioPermission: () -> Boolean,
    onRequestAudioPermission: () -> Unit,
    onLaunchSystemPicker: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val player by viewModel.playerSnapshot.collectAsState()
    val colors = LocalAudyColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.errorMessage) {
        val msg = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearError()
    }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(innerPadding)
        ) {
            val picker = uiState.picker
            if (picker != null) {
                TrackPickerSheet(
                    playlistName = uiState.selectedPlaylist ?: "Library",
                    picker = picker,
                    hasAudioPermission = hasAudioPermission(),
                    onRequestPermission = onRequestAudioPermission,
                    onLaunchSystemPicker = onLaunchSystemPicker,
                    onNavigateUp = viewModel::navigatePickerUp,
                    onNavigatePath = viewModel::navigatePicker,
                    onQueryChange = viewModel::updatePickerQuery,
                    onToggleSelect = viewModel::togglePickerSelection,
                    onClearSelection = viewModel::clearPickerSelection,
                    onCancel = viewModel::closePicker,
                    onAddSelected = viewModel::addPickedTracks,
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Minimal top header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "audy",
                            color = colors.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (uiState.sidebarCollapsed) {
                            IconButton(
                                onClick = viewModel::toggleSidebar,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Menu,
                                    contentDescription = "Expand sidebar",
                                    tint = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Main Workspace: Sidebar + Tracks
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        val isWide = maxWidth >= 600.dp
                        if (isWide) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AnimatedVisibility(visible = !uiState.sidebarCollapsed) {
                                    SidebarPane(
                                        playlists = uiState.playlists,
                                        selectedPlaylist = uiState.selectedPlaylist,
                                        editingPlaylistName = uiState.editingPlaylistName,
                                        isCompact = false,
                                        onSelectPlaylist = viewModel::selectPlaylist,
                                        onCreatePlaylist = viewModel::createPlaylist,
                                        onCollapse = viewModel::toggleSidebar,
                                        onStartRename = viewModel::startRenamePlaylist,
                                        onCommitRename = viewModel::commitRenamePlaylist,
                                        onCancelRename = viewModel::cancelRenamePlaylist,
                                        onMovePlaylist = viewModel::movePlaylist,
                                        onRequestDelete = viewModel::requestDeletePlaylist,
                                        modifier = Modifier
                                            .width(220.dp)
                                            .fillMaxHeight(),
                                    )
                                }
                                TracksPane(
                                    uiState = uiState,
                                    player = player,
                                    onExpandSidebar = viewModel::toggleSidebar,
                                    onSelectPlaylist = viewModel::selectPlaylist,
                                    onAddTracks = viewModel::openPicker,
                                    onStartRenamePlaylist = viewModel::startRenamePlaylist,
                                    onCommitRenamePlaylist = viewModel::commitRenamePlaylist,
                                    onCancelRenamePlaylist = viewModel::cancelRenamePlaylist,
                                    onRequestDeletePlaylist = viewModel::requestDeletePlaylist,
                                    onTrackClick = viewModel::playOrToggleTrack,
                                    onMoveTrack = viewModel::moveTrack,
                                    onStartRenameTrack = viewModel::startRenameTrack,
                                    onCommitRenameTrack = viewModel::commitRenameTrack,
                                    onCancelRenameTrack = viewModel::cancelRenameTrack,
                                    onRemoveTrack = viewModel::removeTrack,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AnimatedVisibility(visible = !uiState.sidebarCollapsed) {
                                    SidebarPane(
                                        playlists = uiState.playlists,
                                        selectedPlaylist = uiState.selectedPlaylist,
                                        editingPlaylistName = uiState.editingPlaylistName,
                                        isCompact = true,
                                        onSelectPlaylist = viewModel::selectPlaylist,
                                        onCreatePlaylist = viewModel::createPlaylist,
                                        onCollapse = viewModel::toggleSidebar,
                                        onStartRename = viewModel::startRenamePlaylist,
                                        onCommitRename = viewModel::commitRenamePlaylist,
                                        onCancelRename = viewModel::cancelRenamePlaylist,
                                        onMovePlaylist = viewModel::movePlaylist,
                                        onRequestDelete = viewModel::requestDeletePlaylist,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                TracksPane(
                                    uiState = uiState,
                                    player = player,
                                    onExpandSidebar = viewModel::toggleSidebar,
                                    onSelectPlaylist = viewModel::selectPlaylist,
                                    onAddTracks = viewModel::openPicker,
                                    onStartRenamePlaylist = viewModel::startRenamePlaylist,
                                    onCommitRenamePlaylist = viewModel::commitRenamePlaylist,
                                    onCancelRenamePlaylist = viewModel::cancelRenamePlaylist,
                                    onRequestDeletePlaylist = viewModel::requestDeletePlaylist,
                                    onTrackClick = viewModel::playOrToggleTrack,
                                    onMoveTrack = viewModel::moveTrack,
                                    onStartRenameTrack = viewModel::startRenameTrack,
                                    onCommitRenameTrack = viewModel::commitRenameTrack,
                                    onCancelRenameTrack = viewModel::cancelRenameTrack,
                                    onRemoveTrack = viewModel::removeTrack,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                )
                            }
                        }
                    }

                    // Bottom Player Bar
                    PlayerBar(
                        player = player,
                        hasTracks = uiState.tracks.isNotEmpty(),
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onPrevious = viewModel::previous,
                        onNext = viewModel::next,
                        onSeekTo = viewModel::seekTo,
                        onToggleShuffle = viewModel::toggleShuffle,
                        onCycleRepeat = viewModel::cycleRepeat,
                        onPlayAll = viewModel::playAll,
                        onVolumeChange = viewModel::setVolume,
                    )
                }
            }
        }
    }

    val deleteTarget = uiState.pendingDeletePlaylist
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDeletePlaylist,
            containerColor = colors.surfaceContainer,
            title = {
                Text(
                    text = "Delete playlist?",
                    color = colors.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = deleteTarget,
                        color = colors.onSurface,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Audio files are not touched.",
                        color = colors.onSurfaceVariant,
                        fontSize = 13.sp,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmDeletePlaylist,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissDeletePlaylist,
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}
