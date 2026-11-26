# audy

A focused local-first audio player built around three core UI elements: a collapsible sidebar, a track list, and a transport player.

## Language

**Sidebar**:
The collapsible navigation panel for creating, reordering, renaming, deleting, and switching playlists.
_Avoid_: Drawer, library pane, menu

**Playlist**:
A named, ordered collection of tracks stored as a portable local list with optional custom track titles.
_Avoid_: Album, queue, folder

**Track**:
A single audio entry in a playlist, consisting of a file reference, a display title, and a duration.
_Avoid_: Song, item, clip

**Player**:
The transport bar that controls playback state, progress seeking, repeat, shuffle, and volume.
_Avoid_: Transport, footer, controls bar

**Bookmark**:
A persisted resume timestamp for a track that restores playback position and clears once the track finishes.
_Avoid_: Checkpoint, progress cache, saved time
