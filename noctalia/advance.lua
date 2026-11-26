-- Advance immediately at end of track, even when the bar is not polling.
local mp = require "mp"
mp.observe_property("eof-reached", "bool", function(_, ended)
    if ended then
        mp.command_native_async({
            name = "subprocess",
            args = {"python3", mp.get_property_native("user-data/audio-controller"), "advance"},
            playback_only = false,
            capture_stdout = true,
        }, function() end)
    end
end)
