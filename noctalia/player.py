#!/usr/bin/env python3
"""Control this popup's single mpv instance through its private IPC socket."""
import fcntl
import hashlib
import json
import os
from pathlib import Path
import random
import socket
import subprocess
import sys
import time


def request(endpoint, command):
    with socket.socket(socket.AF_UNIX) as connection:
        connection.settimeout(2)
        connection.connect(str(endpoint))
        connection.sendall((json.dumps({"command": command, "request_id": 1}) + "\n").encode())
        with connection.makefile("rb") as lines:
            for line in lines:
                reply = json.loads(line)
                if reply.get("request_id") == 1:
                    if reply.get("error") != "success":
                        raise RuntimeError(reply.get("error", "mpv command failed"))
                    return reply.get("data")
    raise RuntimeError("Player disconnected")


def queue_target(tracks, current, action, elapsed, repeat, shuffle, choice):
    if current not in tracks:
        return None
    index = tracks.index(current)
    if action == "prev":
        return current if elapsed > 3 or index == 0 else tracks[index - 1]
    if action == "end" and repeat == "one":
        return current
    others = [entry for entry in tracks if entry != current]
    if shuffle and others:
        return choice(others)
    if index + 1 < len(tracks):
        return tracks[index + 1]
    return tracks[0] if repeat == "all" else None


def entries(origin):
    if not origin or not Path(origin).is_file():
        return {}
    result = {}
    title = None
    for line in Path(origin).read_text().splitlines():
        if line.startswith("#EXTINF:"):
            title = line.partition(",")[2]
        elif line and not line.startswith("#"):
            path = str((Path(origin).parent / line).resolve())
            result[path] = title or Path(path).stem
            title = None
    return result


def control(action, path=None, origin=None):
    if action in {"play", "playall"}:
        path = Path(path).resolve(strict=True)
        if not path.is_file():
            raise ValueError("Select an audio file")
    runtime = Path(os.environ.get("XDG_RUNTIME_DIR", "/tmp")) / f"noctalia-playlists-{os.getuid()}"
    runtime.mkdir(mode=0o700, exist_ok=True)
    if runtime.is_symlink() or runtime.stat().st_uid != os.getuid():
        raise RuntimeError("Player runtime directory is not owned by you")
    runtime.chmod(0o700)
    endpoint = runtime / "mpv.sock"
    with (runtime / "control.lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        store = Path(os.environ.get("XDG_DATA_HOME", Path.home() / ".local/share")) / "audio-playlists"
        config = store / ".transport.json"
        prefs = {"volume": 100, "repeat": "off", "shuffle": False}
        if config.exists():
            prefs.update(json.loads(config.read_text()))
        if action in {"volume", "repeat", "shuffle"}:
            if action == "volume":
                prefs[action] = max(0, min(100, float(path)))
            elif action == "repeat":
                prefs[action] = {"off": "all", "all": "one", "one": "off"}[prefs[action]]
            else:
                prefs[action] = not prefs[action]
            store.mkdir(parents=True, exist_ok=True)
            temp = config.with_suffix(".tmp")
            temp.write_text(json.dumps(prefs))
            temp.replace(config)
        stopped = {**prefs, "state": "stopped"}
        try:
            idle = request(endpoint, ["get_property", "idle-active"])
        except (FileNotFoundError, ConnectionRefusedError):
            if action not in {"play", "playall"}:
                return stopped
            endpoint.unlink(missing_ok=True)
            with (runtime / "mpv.log").open("a") as log:
                process = subprocess.Popen(
                    ["mpv", "--no-video", "--no-terminal", "--idle=yes", "--keep-open=yes", f"--input-ipc-server={endpoint}"],
                    stdin=subprocess.DEVNULL, stdout=log, stderr=log, start_new_session=True,
                )
            deadline = time.monotonic() + 3
            while True:
                try:
                    idle = request(endpoint, ["get_property", "idle-active"])
                    break
                except (FileNotFoundError, ConnectionRefusedError):
                    if process.poll() is not None or time.monotonic() >= deadline:
                        if process.poll() is None:
                            process.terminate()
                            process.wait(timeout=2)
                        raise RuntimeError(f"Could not start mpv; see {runtime / 'mpv.log'}")
                    time.sleep(0.05)
        def prop(name, default=None):
            try:
                return request(endpoint, ["get_property", name])
            except RuntimeError:
                return default

        def setprop(name, value):
            request(endpoint, ["set_property", name, value])

        bookmarks = store / ".positions"

        def bookmark(track):
            return bookmarks / hashlib.sha256(os.fsencode(track)).hexdigest()

        def remember(finished=False):
            if not current:
                return
            saved = bookmark(current)
            if finished or prop("eof-reached"):
                saved.unlink(missing_ok=True)
            elif elapsed is not None:
                bookmarks.mkdir(parents=True, exist_ok=True)
                temp = saved.with_suffix(".tmp")
                temp.write_text(str(elapsed))
                temp.replace(saved)

        def load_track(target, resume=False):
            saved = bookmark(target)
            start = float(saved.read_text()) if resume and saved.exists() else 0
            command = ["loadfile", str(target), "replace"]
            if start > 0:
                command.extend([-1, {"start": str(start)}])
            request(endpoint, command)
            setprop("pause", False)
            deadline = time.monotonic() + 2
            while time.monotonic() < deadline:
                if prop("path") == str(target) and prop("time-pos") is not None:
                    return
                time.sleep(0.02)
            raise RuntimeError(f"Could not start playback of {Path(target).name}")

        current = None if idle else prop("path")
        source = prop("user-data/audio-playlist")
        def current_title():
            if not source:
                return Path(current).stem
            try:
                stat = os.stat(source)
            except FileNotFoundError:
                return Path(current).stem
            key = [source, current, str(stat.st_mtime_ns), str(stat.st_size)]
            cached = prop("user-data/audio-title")
            if cached and cached[:-1] == key:
                return cached[-1]
            title = entries(source).get(current, Path(current).stem)
            setprop("user-data/audio-title", [*key, title])
            return title

        elapsed = prop("time-pos") if current else None
        if action == "volume":
            setprop("volume", prefs["volume"])
        if action == "rename-origin" and source == path:
            setprop("user-data/audio-playlist", origin)
            source = origin
        if action == "stop-origin" and source == path:
            action, path = "stop", None
        if action == "stop" and (not origin or origin == source) and (not path or str(path) == current):
            remember()
            request(endpoint, ["stop"])
            return stopped
        if action in {"play", "playall"} and not prop("user-data/audio-controller"):
            controller = Path(__file__).resolve()
            request(endpoint, ["load-script", str(controller.with_name("advance.lua"))])
            setprop("user-data/audio-controller", str(controller))
        start_playlist = action == "playall"
        if start_playlist:
            origin = str(path)
            path = next(iter(entries(origin)), None)
            if not path:
                return stopped
            action = "play"
        if action == "play":
            if not start_playlist and str(path) == current and (origin or "") == (source or ""):
                request(endpoint, ["cycle", "pause"])
                remember()
            else:
                remember()
                source = origin or ""
                setprop("user-data/audio-playlist", source)
                setprop("keep-open", "yes")
                setprop("gapless-audio", "no")
                setprop("volume", prefs["volume"])
                setprop("audio-stream-silence", True)
                setprop("audio-wait-open", 0.35)
                setprop("user-data/audio-visited", [str(path)])
                load_track(path, resume=not start_playlist)
                return {**prefs, "state": "playing", "path": str(path), "origin": source,
                        "title": entries(source).get(str(path), Path(path).stem)}
        elif current and (action in {"prev", "next"} or action in {"status", "advance"} and prop("eof-reached")):
            catalog = entries(source)
            target = queue_target(list(catalog) or [current], current,
                                  "end" if action in {"status", "advance"} else action, elapsed or 0,
                                  prefs["repeat"], prefs["shuffle"], random.choice)
            visited = prop("user-data/audio-visited", []) or []
            if prefs["shuffle"] and action != "prev" and not (action in {"status", "advance"} and prefs["repeat"] == "one"):
                remaining = [track for track in catalog if track not in visited and track != current]
                if not remaining and prefs["repeat"] == "all":
                    visited = []
                    remaining = [track for track in catalog if track != current] or [current]
                target = random.choice(remaining) if remaining else None
            if target and target not in visited:
                visited.append(target)
                setprop("user-data/audio-visited", visited)
            remember(finished=action in {"status", "advance"})
            if target is None:
                request(endpoint, ["stop"])
                return stopped
            if target == current:
                request(endpoint, ["seek", 0, "absolute"])
            else:
                load_track(target)
            if target == current:
                setprop("pause", False)
            return {**prefs, "state": "playing", "path": target, "origin": source,
                    "title": catalog.get(target, Path(target).stem)}
        elif action == "seek" and current:
            request(endpoint, ["seek", float(path), "absolute"])
        paused = prop("pause") if current else False
        if action == "status" and current and elapsed is not None and not paused:
            saved = bookmark(current)
            if not saved.exists() or time.time() - saved.stat().st_mtime >= 10:
                remember()
        if not current:
            return stopped
        return {**prefs, "state": "paused" if paused else "playing", "path": current,
                "origin": source, "title": current_title(),
                "position": prop("time-pos", 0) if action == "seek" else elapsed or 0, "duration": prop("duration", 0)}


if __name__ == "__main__":
    try:
        print(json.dumps(control(*sys.argv[1:])))
    except (OSError, RuntimeError, ValueError, IndexError) as error:
        print(str(error), file=sys.stderr)
        sys.exit(1)
