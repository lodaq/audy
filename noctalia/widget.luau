--!nonstrict
local playback = "stopped"
local title = ""
local length = 0
local offset = 0
local ticks = 0
local polling = false
local WINDOW = 26

local function render()
  local text = title
  if length > WINDOW then
    local loop = title .. "    " .. title
    local first = utf8.offset(loop, offset + 1)
    local last = utf8.offset(loop, offset + WINDOW + 1) - 1
    text = loop:sub(first, last)
  end
  local active = playback == "playing"
  barWidget.render(ui.row({ width = 240, gap = 8, padding = 4, radius = 12,
    align = "center", fill = "surface_container_high" }, {
    ui.glyph({ name = active and (playback == "paused" and "player-pause" or "player-play") or "music",
      size = 16, color = active and "primary" or "on_surface_variant" }),
    ui.label({ text = active and ("Playing: " .. text) or "Playback stopped", maxLines = 1,
      flexGrow = 1, color = active and "on_surface" or "on_surface_variant" }),
  }))
end

local initialized = false
local function applyState(state)
  local nextTitle = state.title or ""
  local nextPlayback = state.state or "stopped"
  if initialized and nextPlayback == playback and nextTitle == title then return end
  initialized = true
  if title ~= nextTitle then
    title = nextTitle
    offset = 0
    length = utf8.len(title)
  end
  playback = nextPlayback
  barWidget.setTooltip(playback == "stopped" and "Manage and play audio playlists"
    or ((playback == "paused" and "Paused: " or "Playing: ") .. title))
  render()
end

local function poll()
  if polling then return end
  polling = true
  local started = noctalia.runAsync({ "python3", noctalia.pluginDir() .. "/player.py", "status" }, function(result)
    polling = false
    if result.exitCode == 0 then
      local state = noctalia.json.decode(result.stdout)
      if state ~= nil then noctalia.state.set("playback", state) end
    end
  end, 6000)
  if not started then polling = false end
end

function update()
  ticks += 1
  if playback == "playing" and length > WINDOW then
    offset = (offset + 1) % (length + 4)
    render()
  end
  if ticks % 4 == 0 then poll() end
end

noctalia.state.watch("playback", applyState)
noctalia.setUpdateInterval(250)
applyState(noctalia.state.get("playback") or { state = "stopped" })
poll()

function onClick()
  noctalia.togglePanel("sebaq/audy:panel")
end
