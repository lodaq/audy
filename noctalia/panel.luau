--!nonstrict
local STORE = noctalia.expandPath("~/.local/share/audio-playlists")
local AUDIO = { mp3=true, flac=true, ogg=true, opus=true, wav=true, m4a=true,
  aac=true, wma=true, aiff=true, alac=true }
local titles = {}
local playlists, tracks = {}, {}
local selected, selectedTrack, playingPath = nil, nil, nil
local playback, view = "stopped", "main"
local nameBuffer, nameSeed = "", 0
local pickerDir, pickerEntries, pickerSel, pickerRev = "", {}, {}, 0
local pickerQuery = ""
local controlling, pendingControl = false, {}
local state, counts, durations = {}, {}, {}
local menu, grip, compact, scan = nil, nil, false, 0
local animate = true
local render, renderTransport, cachedContent
local opened = false
local frameInterval = 1000
local seekValue
local sampleTime, lastFrame = 0, 0

local function notify(message)
  noctalia.notifyError("audy", message)
end

local function applyPlayback(value)
  sampleTime = noctalia.nowMs()
  lastFrame = sampleTime
  -- One update per pixel of travel is enough for a long recording.
  frameInterval = math.max(80, (value.duration or 0) * 1000 / (compact and 300 or 640))
  panel.setNeedsFrameTick(opened and animate and value.state == "playing"
    and (value.duration or 0) > 0 and frameInterval < 1000)
  state = value
  playback, playingPath = value.state, value.path
end

local function control(action, path, origin)
  if controlling then
    local last = pendingControl[#pendingControl]
    if last and last[1] == action and (action == "seek" or action == "volume") then
      last[2] = path
    elseif action ~= "status" then
      table.insert(pendingControl, { action, path, origin })
    end
    return
  end
  controlling = true
  local argv = { "python3", noctalia.pluginDir() .. "/player.py", action }
  if path then table.insert(argv, path) end
  if origin then table.insert(argv, origin) end
  local started = noctalia.runAsync(argv, function(result)
    controlling = false
    if result.exitCode ~= 0 then
      notify(result.stderr or "Player command failed")
    else
      local state = noctalia.json.decode(result.stdout)
      if state then
        applyPlayback(state)
        noctalia.state.set("playback", state)
      end
    end
    render()
    if #pendingControl > 0 then
      local nextCommand = table.remove(pendingControl, 1)
      control(nextCommand[1], nextCommand[2], nextCommand[3])
    end
  end, 6000)
  if not started then
    controlling = false
    notify("Could not control the player")
  end
end

local function playlistPath(name)
  return STORE .. "/" .. name .. ".m3u"
end

local function readDurations(list)
  scan = scan + 1
  local generation, index, probed = scan, 0, false
  local function nextFile()
    if generation ~= scan then return end
    repeat index = index + 1 until not list[index] or durations[list[index]] == nil
    local path = list[index]
    if not path then
      if probed then render() end
      return
    end
    probed = true
    noctalia.runAsync({ "ffprobe", "-v", "error", "-show_entries", "format=duration",
      "-of", "default=nw=1:nk=1", "-i", path }, function(result)
      durations[path] = result.exitCode == 0 and tonumber(result.stdout) or false
      nextFile()
    end, 6000)
  end
  nextFile()
end

local function readTracks(name)
  local body, err = noctalia.readFile(playlistPath(name))
  if body == nil then notify(err or "Could not read playlist"); return nil end
  local list, title = {}, nil
  titles = {}
  for line in body:gmatch("[^\r\n]+") do
    if line:sub(1, 8) == "#EXTINF:" then
      title = line:match("^#EXTINF:[^,]*,(.+)$")
    elseif line:sub(1, 1) ~= "#" and line:match("%S") then
      table.insert(list, line)
      titles[line] = title
      title = nil
    end
  end
  readDurations(list)
  return list
end

local function refresh()
  playlists, counts = {}, {}
  local files, err = noctalia.listDir(STORE)
  if files == nil then notify(err or "Could not list playlists") end
  for _, file in ipairs(files or {}) do
    local info = noctalia.fileInfo(STORE .. "/" .. file)
    if file:sub(-4) == ".m3u" and file:sub(1, 1) ~= "." and info and not info.isDir then
      local name = file:sub(1, -5)
      table.insert(playlists, name)
      local count = 0
      for line in (noctalia.readFile(playlistPath(name)) or ""):gmatch("[^\r\n]+") do
        if line:sub(1, 1) ~= "#" and line:match("%S") then count = count + 1 end
      end
      counts[name] = count
    end
  end
  table.sort(playlists, function(a, b) return a:lower() < b:lower() end)
  local found = false
  for _, name in ipairs(playlists) do if name == selected then found = true end end
  if not found then selected = playlists[1] end
  tracks = {}
  if selected then tracks = readTracks(selected) end
  selectedTrack = nil
end

local function showMain()
  view, menu = "main", nil
  render()
end

local function trackTitle(path)
  return titles[path] or path:match("([^/]+)%.[^/.]+$") or path:match("[^/]+$") or path
end

local function saveTracks(list, labels)
  labels = labels or titles
  local lines = {}
  local hasTitles = false
  for _, path in ipairs(list) do
    if labels[path] then
      hasTitles = true
      table.insert(lines, "#EXTINF:-1," .. labels[path])
    end
    table.insert(lines, path)
  end
  if hasTitles then table.insert(lines, 1, "#EXTM3U") end
  local body = table.concat(lines, "\n") .. (#list > 0 and "\n" or "")
  local ok, err = noctalia.writeFile(playlistPath(selected), body)
  if not ok then notify(err or "Could not save playlist"); return false end
  refresh()
  showMain()
  return true
end

local function editName(mode)
  view, nameBuffer = mode, mode == "new" and "" or selected
  nameSeed += 1
  render()
end

local function saveName(value)
  local name = noctalia.string.trim(value or nameBuffer)
  if view == "track-name" then
    if name == "" or name:find("%c") then notify("Enter a single-line track title."); return end
    local labels = {}
    for path, title in pairs(titles) do labels[path] = title end
    labels[selectedTrack] = name
    saveTracks(tracks, labels)
    return
  end
  if name == "" or name:sub(1, 1) == "." or name:find("[/\\%c]") then
    notify("Enter a name without slashes, control characters, or a leading dot.")
    return
  end
  if view == "rename" and name == selected then showMain(); return end
  if noctalia.fileExists(playlistPath(name)) then
    notify("A playlist with that name already exists.")
    return
  end
  local ok, err
  if view == "new" then ok, err = noctalia.writeFile(playlistPath(name), "")
  else ok, err = noctalia.renameFile(playlistPath(selected), playlistPath(name)) end
  if not ok then notify(err or "Could not save playlist name"); return end
  if view == "rename" then control("rename-origin", playlistPath(selected), playlistPath(name)) end
  selected = name
  noctalia.writeFile(STORE .. "/.shown", name)
  refresh()
  showMain()
end

local function deletePlaylist()
  if #playlists <= 1 then return end
  local ok, err = noctalia.removeFile(playlistPath(selected))
  if not ok then notify(err or "Could not delete playlist"); return end
  control("stop-origin", playlistPath(selected))
  refresh()
  showMain()
end

local function withoutTrack(list, removed)
  local remaining = {}
  for _, path in ipairs(list) do
    if path ~= removed then table.insert(remaining, path) end
  end
  return remaining
end

local function removeTrack()
  if not selectedTrack or not tracks then return end
  local removed = selectedTrack
  if saveTracks(withoutTrack(tracks, removed)) then control("stop", removed, playlistPath(selected)) end
end

local function loadPicker(dir)
  dir = dir:gsub("/+$", "")
  if dir == "" then dir = "/" end
  local files, err = noctalia.listDir(dir)
  if files == nil then notify(err or "Could not open " .. dir); return end
  pickerEntries = {}
  for _, name in ipairs(files) do
    local path = dir:gsub("/+$", "") .. "/" .. name
    local info = noctalia.fileInfo(path)
    local ext = name:match("%.([^%.]+)$")
    if name:sub(1, 1) ~= "." and not name:find("%c") and info
      and (info.isDir or (ext and AUDIO[ext:lower()])) then
      table.insert(pickerEntries, { name = name, path = path, isDir = info.isDir })
    end
  end
  table.sort(pickerEntries, function(a, b)
    if a.isDir ~= b.isDir then return a.isDir end
    return a.name:lower() < b.name:lower()
  end)
  pickerDir = dir
  pickerQuery = ""
  pickerRev += 1
  view = "picker"
  render()
end

local function addPicked()
  if not tracks then return end
  local list, seen, picked = {}, {}, {}
  for _, path in ipairs(tracks) do table.insert(list, path); seen[path] = true end
  for path in pairs(pickerSel) do table.insert(picked, path) end
  table.sort(picked)
  for _, path in ipairs(picked) do
    if not seen[path] then table.insert(list, path); seen[path] = true end
  end
  saveTracks(list)
end

local function filteredPicker()
  local query = noctalia.string.trim(pickerQuery):lower()
  if query == "" then return pickerEntries end
  local list = {}
  for _, entry in ipairs(pickerEntries) do
    if entry.name:lower():find(query, 1, true) then table.insert(list, entry) end
  end
  return list
end

local function pickerItem(entry)
  local key = (entry.isDir and "dir-" or "pick-") .. entry.path
  if entry.isDir then
    return ui.row({ key = key, height = 40, gap = 10, padding = 8, radius = 8,
      align = "center", fill = "surface_container_high",
      tooltip = "Open folder " .. entry.name,
      onClick = function() loadPicker(entry.path) end }, {
      ui.glyph({ name = "folder", size = 16, color = "primary" }),
      ui.label({ text = entry.name, maxLines = 1, flexGrow = 1, color = "on_surface" }),
      ui.glyph({ name = "chevron-right", size = 14, color = "on_surface_variant" }),
    })
  end
  local selected = pickerSel[entry.path] == true
  local color = selected and "primary" or "on_surface"
  return ui.row({ key = key, height = 40, gap = 10, padding = 8, radius = 8,
    align = "center", fill = selected and "primary/0.16" or "surface_container_high",
    tooltip = (selected and "Remove " or "Select ") .. entry.name,
    onClick = function()
      pickerSel[entry.path] = not pickerSel[entry.path] or nil
      render()
    end }, {
    ui.glyph({ name = selected and "music-check" or "file-music", size = 16, color = color }),
    ui.label({ text = entry.name, maxLines = 1, flexGrow = 1, color = color }),
    ui.glyph({ name = selected and "circle-check-filled" or "circle", size = 18,
      color = selected and "primary" or "on_surface_variant" }),
  })
end

local function icon(glyph, tip, callback, enabled, selectedButton)
  return ui.button({ glyph = glyph, tooltip = tip, variant = "ghost", width = 36, height = 36,
    selected = selectedButton, enabled = enabled ~= false, onClick = callback })
end

local function reorder(list, from, to)
  if not from or not to or from < 1 or to < 1 or from > #list or to > #list then return nil end
  local result = {}
  for i, entry in ipairs(list) do result[i] = entry end
  table.insert(result, to, table.remove(result, from))
  return result
end

local function move(from, to)
  local list = reorder(tracks, tonumber(from), tonumber(to))
  if list and saveTracks(list) then grip = tonumber(to) end
end

function onKey(chord, pressed)
  if not pressed then return end
  if grip and view == "main" and (chord == "Up" or chord == "Down") then
    move(grip, grip + (chord == "Up" and -1 or 1))
  elseif chord == "Space" or chord == "p" or chord == "P" then
    if playingPath then control("play", playingPath, state.origin)
    elseif tracks and tracks[1] then control("play", tracks[1], playlistPath(selected)) end
  elseif chord == "Left" then control("prev")
  elseif chord == "Right" then control("next")
  elseif chord == "r" or chord == "R" then control("repeat")
  end
end

local function stamp(value)
  local seconds = math.floor(tonumber(value) or 0)
  return string.format("%d:%02d", math.floor(seconds / 60), seconds % 60)
end

local function nameInput()
  return ui.row({ flexGrow = 1, align = "center" }, { ui.input({ key = "name-" .. nameSeed, value = nameBuffer, flexGrow = 1,
    placeholder = view == "track-name" and "Track title" or "Playlist name", focus = true,
    onSubmit = function(value) if noctalia.string.trim(value) == "" then showMain() else saveName(value) end end,
    onChange = function(value) nameBuffer = value end }),
    icon("check", "Save name", function() if noctalia.string.trim(nameBuffer) ~= "" then saveName(nameBuffer) else showMain() end end),
    icon("x", "Cancel rename", showMain),
  })
end

local function newPlaylist()
  local name, number = "new playlist", 1
  while noctalia.fileExists(playlistPath(name)) do
    number = number + 1
    name = "new playlist " .. number
  end
  view = "new"
  saveName(name)
  if selected == name then editName("rename") end
end

local function choose(name)
  selected, grip, menu, view = name, nil, nil, "main"
  tracks = readTracks(name)
  noctalia.writeFile(STORE .. "/.shown", name)
  render()
end

local function showMenu(key)
  local playlist = key == true
  local items = {
    { id = "rename", label = "Rename" },
    { id = "remove", label = playlist and "Delete playlist" or "Remove from playlist",
      enabled = not playlist or #playlists > 1 },
  }
  if panel.openContextMenu({ items = items, context = key, onActivate = "menuAction" }) then return end
  menu = menu ~= key and key or nil
  render()
end

function menuAction(action, key)
  menu = nil
  if key == true then
    if action == "rename" then editName("rename")
    elseif #playlists > 1 then view = "delete"; render() end
  else
    selectedTrack = key
    if action == "rename" then
      nameBuffer, view = trackTitle(key), "track-name"
      nameSeed = nameSeed + 1
      render()
    else removeTrack() end
  end
end

local function trackIndicator(active, index)
  if not active then
    return ui.label({ text = tostring(index), width = 24, color = "on_surface_variant" })
  end
  local phase = animate and playback == "playing" and math.floor(state.position or 0) or 0
  local heights, bars = { 6, 14, 9 }, {}
  for i = 1, 3 do
    table.insert(bars, ui.box({ width = 3, height = heights[(phase + i) % 3 + 1], fill = "primary" }))
  end
  return ui.row({ key = "playing-indicator", width = 24, align = "center", gap = 2 }, bars)
end

local function mainView()
  local library, rows = {}, {}
  for _, name in ipairs(playlists) do
    local active = name == selected
    local color = active and "primary" or "on_surface_variant"
    table.insert(library, ui.row({ key = "playlist-" .. name, height = 40, padding = 8, gap = 8,
      radius = 8, align = "center", fill = active and "primary/0.14" or "surface_container_low",
      onClick = function() choose(name) end }, {
      ui.glyph({ name = "list", size = 14, color = color }),
      ui.label({ text = name, maxLines = 1, flexGrow = 1, color = color }),
      ui.label({ text = tostring(counts[name]), color = color, fontSize = 12 }),
    }))
  end
  local total, known = 0, true
  for index, path in ipairs(tracks or {}) do
    local active = playingPath == path and state.origin == playlistPath(selected)
    local duration = durations[path]
    total = total + (duration or 0)
    if not duration then known = false end
    local handle = ui.dragSource({ dragType = "track", payload = tostring(index),
      previewAncestor = 1, tooltip = "Reorder track" }, {
      ui.button({ glyph = "grip-vertical", tooltip = "Reorder with Up or Down", variant = "ghost",
        selected = grip == index, onClick = function() grip = index; render() end }),
    })
    local title = ui.row({ key = "track-" .. path, height = 40, align = "center",
      tooltip = trackTitle(path), flexGrow = 1, onClick = function()
        grip = nil
        control("play", path, playlistPath(selected))
      end }, {
      ui.label({ text = trackTitle(path), maxLines = 1, flexGrow = 1,
        color = active and "primary" or "on_surface", fontSize = 15 }),
    })
    if view == "track-name" and selectedTrack == path then title = nameInput() end
    table.insert(rows, ui.dropZone({ accepts = { "track" }, value = tostring(index), onDrop = move }, {
      ui.row({ height = 44, gap = 6, align = "center", radius = 8, fill = active and "primary/0.14" or "surface" }, {
        handle, trackIndicator(active, index),
        title, ui.label({ text = duration and stamp(duration) or "–", color = "on_surface_variant" }),
        icon("dots", "Track options", function() showMenu(path) end),
      }),
    }))
    if menu == path then
      table.insert(rows, ui.row({ gap = 4 }, {
        ui.button({ text = "Rename", onClick = function() menuAction("rename", path) end }),
        ui.button({ text = "Remove from playlist", variant = "destructive", onClick = function()
          selectedTrack = path
          removeTrack()
        end }),
      }))
    end
  end
  if #rows == 0 then table.insert(rows, ui.label({ text = tracks == nil and "Could not read playlist."
    or "No tracks yet. Choose Add tracks to start this playlist.", color = "on_surface_variant" })) end
  local header = ui.row({ align = "center", gap = 4 }, {
    view == "rename" and nameInput() or ui.label({ text = selected or "Library", maxLines = 1,
      fontWeight = "bold", fontSize = 22, flexGrow = 1 }),
    ui.button({ text = "Add tracks", glyph = "plus", variant = "primary", enabled = selected ~= nil and tracks ~= nil,
      tooltip = "Add tracks to playlist", onClick = function() pickerSel = {}; loadPicker(noctalia.expandPath("~/music")) end }),
    icon("dots", "Playlist options", function() showMenu(true) end, selected ~= nil),
  })
  local main = { header, ui.label({ text = (#(tracks or {})) .. " tracks · " .. (known and stamp(total) or "–"),
    color = "on_surface_variant", fontSize = 12 }) }
  if menu == true then table.insert(main, ui.row({ gap = 4 }, {
    ui.button({ text = "Rename", onClick = function() menu = nil; editName("rename") end }),
    ui.button({ text = "Delete playlist", enabled = #playlists > 1, variant = "destructive",
      onClick = function() view = "delete"; render() end }),
  })) end
  table.insert(main, ui.scroll({ flexGrow = 1, gap = 2 }, rows))
  local sidebar = { ui.row({ align = "center" }, {
    ui.label({ text = "Library", flexGrow = 1, color = "on_surface_variant" }),
    icon("plus", "New playlist", newPlaylist),
  }), compact and ui.select({ options = playlists, selectedIndex = (table.find(playlists, selected) or 1) - 1,
    onChange = function(i) if playlists[tonumber(i) + 1] then choose(playlists[tonumber(i) + 1]) end end })
    or ui.scroll({ flexGrow = 1 }, library) }
  return (compact and ui.column or ui.row)({ flexGrow = 1, gap = 12 }, {
    (compact and ui.row or ui.column)({ width = not compact and 196 or nil, padding = 8, radius = 12, fill = "surface_container_low" }, sidebar),
    ui.column({ flexGrow = 1, gap = 4 }, main),
  })
end

function onFrameTick()
  local now = noctalia.nowMs()
  if opened and playback == "playing" and now - lastFrame >= frameInterval and now - sampleTime <= 1500 then
    lastFrame = now
    renderTransport()
  end
end

local function transport()
  local position = state.position or 0
  if playback == "playing" and (state.duration or 0) > 0 then
    local elapsed = math.max(0, math.min(1500, noctalia.nowMs() - sampleTime))
    position = math.min(state.duration, position + elapsed / 1000)
  end
  local function toggle()
    if playingPath then control("play", playingPath, state.origin)
    elseif tracks and tracks[1] then control("play", tracks[1], playlistPath(selected)) end
  end
  local function playAll()
    if tracks and tracks[1] then control("playall", tracks[1], playlistPath(selected)) end
  end
  local lower = {
    ui.column({ flexGrow = 1 }, {
      ui.label({ text = state.title or "Playback stopped", maxLines = 1, fontWeight = "bold" }),
      ui.label({ text = (state.origin or ""):match("([^/]+)%.m3u$") or "", maxLines = 1, color = "on_surface_variant" }),
    }),
    icon("arrows-shuffle", "Shuffle playlist", function() control("shuffle") end, true, state.shuffle),
    icon("player-skip-back", "Previous track", function() control("prev") end, playingPath ~= nil),
    ui.row({ width = 48, height = 48, radius = 24, justify = "center", align = "center",
      fill = "primary", tooltip = "Play or pause", onClick = toggle }, {
      ui.glyph({ name = playback == "playing" and "player-pause" or "player-play", size = 20, color = "on_primary" }),
    }),
    icon("player-skip-forward", "Next track", function() control("next") end, playingPath ~= nil),
    icon(state["repeat"] == "one" and "repeat-once" or "repeat",
      "Repeat mode: " .. ({off = "Off", all = "All tracks", one = "Current track"})[state["repeat"] or "off"],
      function() control("repeat") end, true, state["repeat"] ~= nil and state["repeat"] ~= "off"),
    icon("playlist", "Play all tracks in order", playAll, true, tracks and #tracks > 1 and playingPath == nil),
  }
  if not compact then
    table.insert(lower, ui.row({ flexGrow = 1, justify = "end", align = "center" }, {
      ui.glyph({ name = "volume", size = 16 }),
      ui.slider({ width = 84, min = 0, max = 100, value = state.volume or 100,
        onChange = function(value) control("volume", tostring(value)) end }),
    }))
  end
  local inset = compact and 8 or 44
  table.insert(lower, 1, ui.box({ width = inset }))
  table.insert(lower, ui.box({ width = inset }))
  return ui.column({ height = 112, justify = "center", padding = 8, gap = 8, radius = 12, fill = "surface_container_low" }, {
    ui.row({ align = "center", gap = 8 }, {
      ui.label({ text = stamp(position), width = 36 }),
      ui.slider({ flexGrow = 1, min = 0, max = math.max(1, state.duration or 0), key = "playback-progress", step = 0.01, value = position,
        enabled = playingPath ~= nil,
        onChange = function(value) seekValue = value end,
        onDragEnd = function()
          if seekValue then control("seek", tostring(seekValue)); seekValue = nil end
        end }),
      ui.row({ width = 40, justify = "end" }, { ui.label({ text = stamp(state.duration) }) }),
    }), ui.row({ gap = compact and 0 or 4, align = "center" }, lower),
  })
end

local function pickerView()
  local entries, rows, count = filteredPicker(), {}, 0
  for _ in pairs(pickerSel) do count += 1 end
  for _, entry in ipairs(entries) do table.insert(rows, pickerItem(entry)) end
  if #rows == 0 then
    table.insert(rows, ui.column({ height = 150, justify = "center", align = "center", gap = 8 }, {
      ui.glyph({ name = "music-off", size = 26, color = "on_surface_variant" }),
      ui.label({ text = pickerQuery ~= "" and "No files match this filter."
        or "No audio files or folders in this location.", color = "on_surface_variant", maxLines = 2 }),
    }))
  end
  local parent = pickerDir:match("^(.*)/[^/]+$") or "/"
  local filter = {
    ui.glyph({ name = "search", size = 14, color = "on_surface_variant" }),
    ui.input({ key = "pick-filter-" .. pickerRev, value = "", flexGrow = 1,
      controlSize = "sm", placeholder = "Filter this folder", frameVisible = false,
      onChange = function(value) pickerQuery = value; render() end }),
  }
  if pickerQuery ~= "" then
    table.insert(filter, icon("x", "Clear filter", function()
      pickerQuery = ""
      pickerRev += 1
      render()
    end))
  end
  local noun = count == 1 and "track" or "tracks"
  return ui.column({ key = "picker-view", flexGrow = 1, gap = 10, align = "stretch" }, {
    ui.row({ align = "center", gap = 8 }, {
      ui.row({ width = 28, height = 28, radius = 8, justify = "center", align = "center",
        fill = "primary/0.16" }, { ui.glyph({ name = "playlist-add", size = 16, color = "primary" }) }),
      ui.column({ flexGrow = 1, gap = 1 }, {
        ui.label({ text = "Add tracks", fontSize = 16, fontWeight = "bold" }),
        ui.label({ text = "Playlist: " .. (selected or "Library"), fontSize = 11,
          color = "on_surface_variant", maxLines = 1 }),
      }),
    }),
    ui.column({ flexGrow = 1, gap = 8, padding = 12, radius = 16, fill = "surface_container_low",
      border = "primary/0.18", borderWidth = 1 }, {
      ui.row({ gap = 6, align = "center" }, {
        ui.button({ glyph = "arrow-up", variant = "ghost", width = 32, height = 32,
          controlSize = "sm", tooltip = "Go to parent folder",
          onClick = function() loadPicker(parent) end }),
        ui.input({ key = "pick-path-" .. pickerRev, value = pickerDir, flexGrow = 1,
          controlSize = "sm", placeholder = "Folder path", onSubmit = function(value)
            loadPicker(noctalia.expandPath(noctalia.string.trim(value)))
          end }),
      }),
      ui.row({ gap = 6, align = "center", fill = "surface_container_high", radius = 8, padding = 4 }, filter),
      ui.scroll({ key = "picker-list", flexGrow = 1, gap = 4 }, rows),
      ui.separator({ color = "primary/0.12", spacing = 0 }),
      ui.row({ gap = 8, align = "center" }, {
        ui.label({ text = count == 0 and "No tracks selected" or (count .. " " .. noun .. " selected"),
          color = count > 0 and "primary" or "on_surface_variant", flexGrow = 1, maxLines = 1 }),
        ui.button({ text = "Clear", variant = "ghost", enabled = count > 0, controlSize = "sm",
          tooltip = "Clear selection", onClick = function() pickerSel = {}; render() end }),
        ui.button({ text = "Cancel", variant = "secondary", controlSize = "sm",
          tooltip = "Close without adding tracks", onClick = showMain }),
        ui.button({ text = count == 0 and "Add" or ("Add " .. count), glyph = "plus",
          variant = "primary", controlSize = "sm", enabled = count > 0,
          tooltip = "Add selected tracks to the playlist", onClick = addPicked }),
      }),
    }),
  })
end

render = function()
  if not opened then return end
  local content
  if view == "delete" then
    content = ui.column({ flexGrow = 1, gap = 10, justify = "center" }, {
      ui.label({ text = "Delete playlist?", fontSize = 16 }),
      ui.label({ text = selected }),
      ui.label({ text = "Audio files are not touched.", color = "on_surface_variant" }),
      ui.row({ gap = 8, justify = "end" }, {
        ui.button({ text = "Cancel", variant = "secondary", onClick = showMain }),
        ui.button({ text = "Delete", variant = "destructive", onClick = deletePlaylist }),
      }),
    })
  elseif view == "picker" then content = pickerView()
  else content = mainView() end
  cachedContent = content
  renderTransport()
end

renderTransport = function()
  if not opened or not cachedContent then return end
  panel.render(ui.column({ key = "panel-root-" .. view .. (compact and "-compact" or "-wide"),
    flexGrow = 1, gap = 8, align = "stretch" }, {
    ui.row({ gap = 8, align = "center" }, {
      ui.glyph({ name = "music", size = 18, color = "primary" }),
      ui.label({ text = "Audio player", fontSize = 15, fontWeight = "bold", flexGrow = 1 }),
      ui.button({ glyph = "close", variant = "ghost", tooltip = "Close", onClick = function() panel.close() end }),
    }),
    cachedContent,
    transport(),
  }))
end

noctalia.state.watch("playback", function(state)
  applyPlayback(state)
  render()
end)

function onClose()
  opened = false
  cachedContent = nil
  scan = scan + 1
  panel.setNeedsFrameTick(false)
end

function onOpen()
  opened = true
  animate = noctalia.getSetting("shell.animation.enabled") ~= false
  local ok, err = noctalia.mkdirAll(STORE)
  if not ok then notify(err or "Could not create playlists folder") end
  selected = noctalia.readFile(STORE .. "/.shown") or selected
  for _, output in ipairs(noctalia.outputs()) do
    if output.focused then compact = output.width < 640 end
  end
  grip = nil
  refresh()
  showMain()
  control("status")
end
