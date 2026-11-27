# audy — Feature Specification

> **Living Document**: Update this file whenever a feature is added, moved, changed, or removed in any `audy` target (Noctalia plugin, desktop, mobile, or web).
>
> **Status legend**: `[x]` Implemented in Noctalia plugin · `[~]` Changed for app target · `[ ]` Planned

---

## Why `audy` Instead of VLC or mpv

`mpv` is a minimal CLI/windowed media player with no built-in playlist library UI, and `VLC` is a heavy, video-first Swiss-army knife. `audy` uses `mpv`'s playback performance under the hood while delivering a focused audio-only experience:

1. **Focused 3-part audio UX**: Only **Collapsible Sidebar**, **Tracks**, and **Player** — zero video chrome, nested menus, or window clutter.
2. **Automatic per-track resume bookmarks**: Saves your exact playback position (`time-pos`) in long mixes, podcasts, lectures, or audiobooks, and clears it only when the track finishes.
3. **Live, non-destructive M3U curation**: Create, rename, reorder, and custom-title playlists and tracks without ever moving, renaming, or modifying your audio files on disk.
4. **Smart playback ergonomics**: Non-repeating shuffle cycles, instant end-of-track advance, and persisted transport state (`volume`, `repeat`, `shuffle`, last active playlist).

---

## 1. Collapsible Sidebar (`Library`)

- `[x]` **Playlist list**: Displays all `.m3u` playlists from `~/.local/share/audio-playlists` with list icon, name, and live track count badge.
- `[x]` **Create playlist (`+`)**: Auto-creates `new playlist` (incrementing `new playlist 2`, etc.) and immediately enters inline rename mode.
- `[x]` **Switch & remember**: Clicking a playlist loads its tracks and persists the last opened playlist (`.shown`) across sessions.
- `[~]` **Collapsible sidebar**: Adapts between an expanded sidebar and a collapsed state; when collapsed, shows a compact playlist selector next to the active playlist title in **Tracks** for 1-click switching.
- `[~]` **Playlist metadata & menu (`...`)** *(moved from Tracks area)*:
  - Shows playlist track count and total duration (probed asynchronously via `ffprobe`).
  - **Rename**: Inline playlist rename (updates active playback `origin` if currently playing).
  - **Delete playlist**: Confirmation prompt (`"Audio files are not touched."`), disabled when only 1 playlist remains.
- `[~]` **Reorder playlists**: Drag-and-drop and keyboard reordering of playlists in the sidebar (supported via Move up/down in Android's Sidebar), persisted in a `.order.json` sidecar file so `.m3u` filenames stay untouched.

---

## 2. Tracks (Main Area + Track Picker)

### Track List
- `[~]` **Minimal header**: Shows only the active playlist title and the `+ Add tracks` button (playlist metadata and Rename/Delete live in the Collapsible Sidebar).
- `[x]` **Reorder tracks**: Drag-and-drop grip handle *or* click grip + `Up` / `Down` arrow keys.
- `[x]` **Playing indicator**: Track number when idle; animated 3-bar equalizer on the currently playing track.
- `[x]` **Title & click-to-play**: Shows custom `#EXTINF` title (or filename stem) with full-title tooltip; clicking a row plays or pauses that track (resuming from its saved bookmark when starting).
- `[x]` **Duration**: Per-track duration formatted as `m:ss` (probed asynchronously via `ffprobe`).
- `[x]` **Unique tracks & non-destructive missing files**: Each track path appears at most once per playlist; missing/moved files on disk remain in the playlist (showing `–` duration) rather than being silently deleted.
- `[x]` **Track menu (`...`)**:
  - **Rename**: Inline edit of custom `#EXTINF` display title without renaming the audio file on disk.
  - **Remove from playlist**: Removes the entry from the `.m3u` file and stops playback if that track was active; leaves the audio file untouched.

### Add-Tracks File Picker
- `[x]` **Folder navigation**: Starts at `~/music` with parent-folder (`Up`) button, editable path bar, and clickable subfolders (`~/Music` / MediaStore folder browser + system document picker on Android).
- `[x]` **Live filter**: Case-insensitive filename search box with clear (`x`) button.
- `[x]` **Multi-select audio files**: Supports 10 formats (`mp3`, `flac`, `ogg`, `opus`, `wav`, `m4a`, `aac`, `wma`, `aiff`, `alac`), skips hidden dotfiles, shows selection count, `Clear`, `Cancel`, and `Add N` (deduplicates tracks already in the playlist).

---

## 3. Player (Transport Bar)

- `[x]` **Progress bar & seek**: Elapsed time, interactive scrub slider with smooth frame-tick interpolation, and total duration.
- `[x]` **Now playing info**: Current track title and source playlist name.
- `[x]` **Shuffle**: Non-repeating shuffle cycle (does not replay a track until every other track in the playlist has been played).
- `[x]` **Previous (`Left` arrow)**: Restarts current track if `> 3s` elapsed (or on track 1); otherwise jumps to the previous track.
- `[x]` **Play / Pause (`Space` / `P`)**: Toggles playback, or starts track 1 of the active playlist if stopped.
- `[x]` **Next (`Right` arrow)**: Advances to the next track (or a random unvisited track when shuffle is active).
- `[x]` **Repeat (`R`)**: Cycles `Off` → `All tracks` → `Current track`.
- `[x]` **Play all**: Starts playback from track 1 of the selected playlist in order (ignores saved bookmarks).
- `[x]` **Volume slider**: `0–100` persisted in `.transport.json` (hidden in compact mode in the plugin).

---

## 4. Engine, Storage & System Integration

- `[x]` **Headless `mpv` IPC engine**: Single-instance headless `mpv` (`--no-video`, `--idle=yes`, `--keep-open=yes`) controlled over a private UNIX socket (`$XDG_RUNTIME_DIR/noctalia-playlists-$UID/mpv.sock`) with `flock` locking.
- `[~]` **Android Media3 background engine**: `ExoPlayer` + `MediaSessionService` (`android/`) with foreground playback notification, lock-screen / headset transport integration, audio focus, and noisy-audio pause.
- `[x]` **Instant track advance**: `advance.lua` mpv script observes `eof-reached` and triggers immediate advancement even when the UI is closed or not polling (handled natively via `Player.STATE_ENDED` in `AudyPlaybackEngine` on Android).
- `[x]` **Per-track resume bookmarks**: Global per-file-path `time-pos` saved every 10s while playing and on pause/stop/switch in `.positions/<sha256>` (active for all tracks); resumes on play and deletes the bookmark on track completion.
- `[x]` **Local-first M3U storage**: Standard `.m3u` / `#EXTM3U` files in `~/.local/share/audio-playlists/` (and `filesDir/audio-playlists/` on Android), plus `.order.json`, `.transport.json`, and `.shown`.
- `[x]` **Bar widget (Noctalia)**: Shows playback state and scrolling marquee track title; clicking toggles the player panel.
