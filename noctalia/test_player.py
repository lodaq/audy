"""Real mpv IPC checks with silent audio and a temporary runtime directory."""
import os
from pathlib import Path
import subprocess
import tempfile
import time
import unittest
from unittest.mock import patch
import wave

import player


class PlayerTest(unittest.TestCase):
    def test_queue_transitions(self):
        tracks = ["first", "second", "third"]

        def target(current, action, seconds=0, repeat="off", shuffle=False):
            return player.queue_target(tracks, current, action, seconds, repeat, shuffle, max)

        self.assertEqual(target("second", "prev", 3), "first")
        self.assertEqual(target("second", "prev", 3.1), "second")
        self.assertEqual(target("first", "prev"), "first")
        self.assertEqual(target("first", "end"), "second")
        self.assertIsNone(target("third", "next"))
        self.assertEqual(target("third", "end", repeat="all"), "first")
        self.assertEqual(target("second", "end", repeat="one", shuffle=True), "second")
        self.assertEqual(target("second", "next", repeat="one"), "third")
        self.assertEqual(target("third", "next", shuffle=True), "second")

    def test_single_player_pause_resume_replace_stop(self):
        children = []
        popen = subprocess.Popen

        def silent_player(argv, **kwargs):
            child = popen([argv[0], "--no-config", "--ao=null", *argv[1:]], **kwargs)
            children.append(child)
            return child

        with tempfile.TemporaryDirectory(prefix="playlist-check-") as folder:
            root = Path(folder)
            tracks = [root / "first 'quoted'.wav", root / "second.wav"]
            for track in tracks:
                with wave.open(str(track), "wb") as audio:
                    audio.setparams((1, 2, 8000, 0, "NONE", "not compressed"))
                    audio.writeframes(b"\0\0" * 8000 * 10)
            endpoint = root / f"noctalia-playlists-{os.getuid()}" / "mpv.sock"

            def wait_for_path(expected):
                for _ in range(60):
                    try:
                        if player.request(endpoint, ["get_property", "path"]) == str(expected):
                            return
                    except RuntimeError:
                        pass
                    time.sleep(0.025)
                self.fail("mpv did not load the requested track")

            try:
                with patch.dict(os.environ, {"XDG_RUNTIME_DIR": folder, "XDG_DATA_HOME": folder}), patch.object(
                    player.subprocess, "Popen", side_effect=silent_player
                ):
                    self.assertEqual(player.control("status")["state"], "stopped")
                    player.control("play", tracks[0])
                    wait_for_path(tracks[0])
                    state = player.control("status")
                    self.assertEqual(state["path"], str(tracks[0]))
                    self.assertEqual(state["title"], tracks[0].stem)
                    self.assertEqual(player.control("play", tracks[0])["state"], "paused")
                    before = player.request(endpoint, ["get_property", "time-pos"])
                    time.sleep(0.1)
                    after = player.request(endpoint, ["get_property", "time-pos"])
                    self.assertAlmostEqual(before, after, delta=0.05)
                    self.assertEqual(player.control("status")["state"], "paused")
                    self.assertEqual(player.control("play", tracks[0])["state"], "playing")
                    resumed = player.request(endpoint, ["get_property", "time-pos"])
                    self.assertGreaterEqual(resumed, after, "Resume must keep the playback position")
                    player.control("play", tracks[0])
                    player.control("play", tracks[1])
                    wait_for_path(tracks[1])
                    self.assertEqual(player.control("status")["state"], "playing",
                                     "Clicking another track while paused starts it")
                    self.assertEqual(player.request(endpoint, ["get_property", "playlist-count"]), 1)
                    self.assertEqual(len(children), 1, "Track changes must reuse the player")
                    self.assertEqual(player.control("stop", tracks[0])["state"], "playing",
                                     "Removing an unrelated track must not stop playback")
                    with self.assertRaises(FileNotFoundError):
                        player.control("play", root / "missing.wav")
                    self.assertEqual(player.request(endpoint, ["get_property", "path"]), str(tracks[1]))
                    player.control("seek", "4.5")
                    self.assertEqual(player.control("stop", tracks[1])["state"], "stopped")
                    for _ in range(60):
                        if player.control("status")["state"] == "stopped":
                            break
                        time.sleep(0.025)
                    self.assertEqual(player.control("status")["state"], "stopped")
                    player.control("play", tracks[1])
                    self.assertAlmostEqual(player.control("status")["position"], 4.5, delta=0.5)
                    player.control("play", tracks[0])
                    wait_for_path(tracks[0])
                    self.assertEqual(len(children), 1, "Play after Stop must reuse the player")
                    playlist = root / "Morning.m3u"
                    playlist.write_text(f"#EXTM3U\n#EXTINF:-1,First title\n{tracks[0]}\n{tracks[1]}\n")
                    status = player.control("play", tracks[0], str(playlist))
                    self.assertEqual(status["title"], "First title")
                    self.assertEqual(status["origin"], str(playlist))
                    player.control("playall", playlist)
                    wait_for_path(tracks[0])
                    player.control("seek", "9.9")
                    wait_for_path(tracks[1])  # No status polling to drive the transition.
                    self.assertLess(player.control("status")["position"], 1, "Automatic advance must play the introduction")
                    player.control("playall", playlist)
                    wait_for_path(tracks[0])
                    status = player.control("next")
                    self.assertEqual(status["path"], str(tracks[1]))
                    wait_for_path(tracks[1])
                    self.assertEqual(player.control("stop", tracks[1], "/other.m3u")["state"], "playing")
                    self.assertEqual(player.control("volume", "35")["volume"], 35)
                    self.assertEqual(player.control("repeat")["repeat"], "all")
                    self.assertEqual(player.control("next")["path"], str(tracks[0]))
                    wait_for_path(tracks[0])
                    self.assertEqual(player.control("repeat")["repeat"], "one")
                    self.assertTrue(player.control("shuffle")["shuffle"])
                    player.control("play", tracks[1], str(playlist))
                    player.control("seek", "4.5")
                    self.assertEqual(player.control("stop-origin", str(playlist))["state"], "stopped")
                    children[0].terminate()
                    children[0].wait(timeout=3)
                    player.control("play", tracks[1])
                    self.assertAlmostEqual(player.control("status")["position"], 4.5, delta=0.5)
                    player.control("play", tracks[0])
                    self.assertLess(player.control("status")["position"], 1)
                    status = player.control("status")
                    self.assertEqual((status["volume"], status["repeat"], status["shuffle"]), (35, "one", True))
            finally:
                for child in children:
                    child.terminate()
                    child.wait(timeout=3)


if __name__ == "__main__":
    unittest.main()
