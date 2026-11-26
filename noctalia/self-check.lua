-- Run with: lua self-check.lua /path/to/panel.luau
-- Exercises the panel callbacks with an in-memory filesystem; never touches playlists.
local store = "/home/test/.local/share/audio-playlists"
local music = "/home/test/music"
local track = music .. "/a 'quoted' track.mp3"
local files, tree, launched, errorMessage = {}, nil, nil, nil
local failWrite = false
local failRead = false
local outputWidth = 1920
local playback = "stopped"
local currentTrack = nil
local now, playbackWatcher, frameTicks = 0, nil, false
noctalia = {
  nowMs = function() return now end,
  getSetting = function() return true end,
  outputs = function() return {{ focused = true, width = outputWidth }} end,
  expandPath = function(path) return (path:gsub("^~", "/home/test")) end,
  string = { trim = function(value) return value:match("^%s*(.-)%s*$") end },
  readFile = function(path)
    if failRead then return nil, "Permission denied" end
    return files[path]
  end,
  writeFile = function(path, body)
    if failWrite then return false, "Disk full" end
    files[path] = body
    return true
  end,
  fileExists = function(path) return files[path] ~= nil end,
  renameFile = function(from, to)
    assert(files[from] ~= nil and files[to] == nil)
    files[to], files[from] = files[from], nil
    return true
  end,
  removeFile = function(path) files[path] = nil; return true end,
  mkdirAll = function() return true end,
  listDir = function(path)
    if path == music then return { "a 'quoted' track.mp3", "ignore.txt" } end
    assert(path == store)
    local entries = {}
    for file in pairs(files) do entries[#entries + 1] = file:match("([^/]+)$") end
    return entries
  end,
  fileInfo = function(path) return { isDir = path == music } end,
  notifyError = function(_, message) errorMessage = message end,
  pluginDir = function() return "/plugin" end,
  json = { decode = function(value) return value end },
  state = { set = function() end, watch = function(_, callback) playbackWatcher = callback end },
  runAsync = function(argv, callback)
    if argv[1] == "ffprobe" then callback({ exitCode = 0, stdout = "125.4" }); return true end
    launched = argv
    if argv[3] == "play" then
      if currentTrack == argv[4] and playback ~= "stopped" then
        playback = playback == "playing" and "paused" or "playing"
      else
        currentTrack = argv[4]
        playback = "playing"
      end
    elseif argv[3] == "stop" and (argv[4] == nil or argv[4] == currentTrack) then
      playback = "stopped"
      currentTrack = nil
    end
    callback({ exitCode = 0, stdout = { state = playback, path = currentTrack, origin = argv[5] } })
    return true
  end,
}
ui = setmetatable({}, { __index = function(_, kind)
  return function(props, children) return { kind = kind, props = props, children = children or {} } end
end })
panel = { openContextMenu = function() return false end, render = function(value) tree = value end, close = function() end,
  setNeedsFrameTick = function(value) frameTicks = value end,
  setWantsSecondTicks = function() end }
local input = assert(io.open(assert(arg[1]), "r"))
local source = input:read("*a")
input:close()
-- The recovered panel uses only this Luau extension over standard Lua.
source = source:gsub("([%w_]+) %+= ([^\n]+)", "%1 = %1 + %2")
assert(load(source, "@panel.luau"))()
local function find(prop, value, node)
  node = node or tree
  if node.props[prop] == value then return node end
  for _, child in ipairs(node.children) do
    local match = find(prop, value, child)
    if match then return match end
  end
end
local function click(prop, value)
  local node = assert(find(prop, value), "Missing control: " .. value)
  assert(node.props.enabled ~= false, "Disabled control: " .. value)
  node.props.onClick()
end
local function submit(name)
  assert(find("placeholder", "Playlist name")).props.onSubmit(name)
end
onOpen()
click("tooltip", "New playlist")
submit("../hidden")
assert(errorMessage and files[store .. "/../hidden.m3u"] == nil)
submit("Morning")
local original = store .. "/Morning.m3u"
assert(files[original] == "")
click("text", "Add tracks")
assert(not find("key", "pick-" .. music .. "/ignore.txt"))
click("key", "pick-" .. track)
assert(find("key", "pick-" .. track).children[2].props.color == "primary")
click("key", "pick-" .. track)
assert(find("text", "Add").props.enabled == false, "Picker must allow deselection")
click("key", "pick-" .. track)
failWrite = true
click("text", "Add 1")
assert(files[original] == "" and errorMessage == "Disk full")
failWrite = false
click("text", "Add 1")
assert(files[original] == track .. "\n")
failRead = true
onOpen()
assert(find("text", "Add tracks").props.enabled == false, "Do not overwrite unreadable playlists")
assert(files[original] == track .. "\n")
failRead = false
onOpen()
assert(not find("text", "Play") and not find("text", "Pause") and not find("text", "Stop"),
  "Playback buttons must be removed")
click("key", "track-" .. track)
assert(launched[1] == "python3" and launched[3] == "play" and launched[4] == track)
assert(find("key", "playing-indicator"))
click("key", "track-" .. track)
assert(playback == "paused")
assert(find("tooltip", "Play or pause").children[1].props.name == "player-play")
click("key", "track-" .. track)
assert(playback == "playing")
click("text", "Add tracks")
click("key", "pick-" .. track)
click("text", "Add 1")
assert(files[original] == track .. "\n", "Do not add duplicate tracks")
click("tooltip", "Playlist options")
click("text", "Rename")
submit("Evening")
local renamed = store .. "/Evening.m3u"
assert(files[original] == nil and files[renamed] == track .. "\n")
local otherTrack = music .. "/second.mp3"
files[renamed] = track .. "\n" .. otherTrack .. "\n"
onOpen()
assert(find("payload", "1"))
find("value", "2").props.onDrop("1", "2")
assert(files[renamed] == otherTrack .. "\n" .. track .. "\n")
click("tooltip", "Track options")
click("text", "Rename")
find("placeholder", "Track title").props.onSubmit("Evening rain")
onOpen()
assert(find("text", "Evening rain"))
assert(files[renamed] == "#EXTM3U\n#EXTINF:-1,Evening rain\n" .. otherTrack .. "\n" .. track .. "\n")
click("key", "track-" .. otherTrack)
assert(launched[4] == otherTrack)
click("key", "track-" .. track)
assert(launched[3] == "play" and launched[4] == track)
click("key", "track-" .. track)
failWrite = true
menuAction("remove", track)
assert(playback == "paused", "A failed removal must not stop playback")
failWrite = false
menuAction("remove", track)
assert(files[renamed] == "#EXTM3U\n#EXTINF:-1,Evening rain\n" .. otherTrack .. "\n")
assert(playback == "stopped", "Removing the active track must stop playback")
click("key", "track-" .. otherTrack)
menuAction("remove", otherTrack)
assert(files[renamed] == "")
click("tooltip", "Playlist options")
assert(find("text", "Delete playlist").props.enabled == false)
files[store .. "/Second.m3u"] = ""
onOpen()
click("tooltip", "Playlist options")
click("text", "Delete playlist")
assert(files[renamed] ~= nil, "Deletion requires confirmation")
click("text", "Delete")
assert(files[renamed] == nil and files[store .. "/Second.m3u"] == "")
print("Playlist create, rename, track selection, add/remove, playback, and delete checks passed")

outputWidth = 390
table.find = table.find or function(list, entry)
  for i, value in ipairs(list) do if value == entry then return i end end
end
onOpen()
assert(find("selectedIndex", 0), "Compact library selects the shown playlist")
assert(not find("name", "volume"), "Compact transport hides the volume control")
assert(find("tooltip", "Play or pause"))
print("390px compact layout checks passed")

local function progress() return find("key", "playback-progress").props.value end
playbackWatcher({state = "playing", position = 10, duration = 20})
now = 250
onFrameTick()
assert(frameTicks and progress() == 10.25)
playbackWatcher({state = "playing", position = 2, duration = 20})
assert(progress() == 2, "Seek must reset the interpolation baseline")
playbackWatcher({state = "paused", position = 2, duration = 20})
now = 500
onFrameTick()
assert(not frameTicks and progress() == 2)
playbackWatcher({state = "playing", position = 19.9, duration = 20})
now = 750
onFrameTick()
assert(progress() == 20)

local stateWatcher, widgetTree, tooltip
barWidget = {
  render = function(value) widgetTree = value end,
  setTooltip = function(value) tooltip = value end,
}
noctalia.state.watch = function(_, callback) stateWatcher = callback end
noctalia.state.get = function() return nil end
noctalia.setUpdateInterval = function(interval) assert(interval == 250) end
local widget = assert(io.open(arg[1]:gsub("panel%.luau$", "widget.luau"), "r"))
local widgetSource = widget:read("*a")
widget:close()
widgetSource = widgetSource:gsub("([%w_]+) %+= ([^\n]+)", "%1 = %1 + %2")
assert(load(widgetSource, "@widget.luau"))()
local title = string.rep("موسيقى 🎵 ", 8)
stateWatcher({ state = "playing", title = title })
local first = widgetTree.children[2].props.text
assert(utf8.len(first) == 35 and tooltip == "Playing: " .. title)
update()
assert(widgetTree.children[2].props.text ~= first, "Long track titles must scroll")
for _ = 1, utf8.len(title) + 3 do
  update()
  assert(utf8.len(widgetTree.children[2].props.text) == 35)
end
assert(widgetTree.children[2].props.text == first, "Marquee must wrap without breaking Unicode")
assert(widgetTree.props.width == 240, "Marquee must not move the clock")
stateWatcher({ state = "paused", title = title })
assert(widgetTree.props.width == 240)
local pausedText = widgetTree.children[2].props.text
update()
assert(widgetTree.children[2].props.text == pausedText, "Pause freezes the marquee")
assert(widgetTree.children[1].props.name == "music")
stateWatcher({ state = "playing", title = "Short title" })
assert(widgetTree.children[2].props.text == "Playing: Short title")
stateWatcher({ state = "stopped" })
assert(widgetTree.props.width == 240)
assert(widgetTree.children[2].props.text == "Playback stopped")
print("Playing indicators and Unicode marquee checks passed")
