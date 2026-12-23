#!/usr/bin/env python3
"""
EmbyPlayer Lite — minimální terminálový klient pro 32bitové Raspberry Pi 1 / Zero / RPi 2 v1.1.
- Nulové externí Python závislosti (pouze stdlib + mpv).
- Spotřeba RAM: ~25–40 MB (bez JVM, bez Waylandu, bez X11).
- Přehrávání přímo přes mpv (DRM/KMS nebo GPU výstup) se sledováním rozkoukanosti na Emby serveru.
- Ovládání šipkami, Enter, Esc/q (funguje i s rpi/embyplayer-cec.py přes /dev/uinput).
"""

import curses
import json
import os
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid

CONFIG_DIR = os.path.expanduser("~/.config/emby-lite")
CONFIG_PATH = os.path.join(CONFIG_DIR, "config.json")
TICKS_PER_SECOND = 10_000_000


class EmbyLiteClient:
    def __init__(self, server_url: str, access_token: str, user_id: str, device_id: str):
        self.server_url = server_url.rstrip("/")
        self.access_token = access_token
        self.user_id = user_id
        self.device_id = device_id

    def _headers(self) -> dict:
        auth = (
            f'MediaBrowser Client="EmbyPlayerLite", Device="RPi-Legacy", '
            f'DeviceId="{self.device_id}", Version="0.1"'
        )
        if self.access_token:
            auth += f', Token="{self.access_token}"'
        return {
            "Content-Type": "application/json",
            "Accept": "application/json",
            "X-Emby-Authorization": auth,
            "X-Emby-Token": self.access_token,
        }

    def get_json(self, path: str, params: dict | None = None) -> dict:
        url = f"{self.server_url}{path}"
        if params:
            url += "?" + urllib.parse.urlencode(params)
        req = urllib.request.Request(url, headers=self._headers(), method="GET")
        with urllib.request.urlopen(req, timeout=15) as resp:
            return json.loads(resp.read().decode("utf-8"))

    def post_json(self, path: str, body: dict) -> None:
        url = f"{self.server_url}{path}"
        data = json.dumps(body).encode("utf-8")
        req = urllib.request.Request(url, data=data, headers=self._headers(), method="POST")
        try:
            with urllib.request.urlopen(req, timeout=10):
                pass
        except urllib.error.URLError:
            pass

    @classmethod
    def login(cls, server_url: str, username: str, password: str) -> "EmbyLiteClient":
        base = server_url.rstrip("/")
        device_id = str(uuid.uuid4())
        headers = {
            "Content-Type": "application/json",
            "Accept": "application/json",
            "X-Emby-Authorization": (
                f'MediaBrowser Client="EmbyPlayerLite", Device="RPi-Legacy", '
                f'DeviceId="{device_id}", Version="0.1"'
            ),
        }
        payload = json.dumps({"Username": username, "Pw": password}).encode("utf-8")
        req = urllib.request.Request(f"{base}/Users/AuthenticateByName", data=payload, headers=headers, method="POST")
        with urllib.request.urlopen(req, timeout=15) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        return cls(base, data["AccessToken"], data["User"]["Id"], device_id)

    def stream_url(self, item_id: str) -> str:
        return f"{self.server_url}/Videos/{item_id}/stream?static=true&api_key={self.access_token}"

    def get_resume(self) -> list[dict]:
        res = self.get_json(
            f"/Users/{self.user_id}/Items/Resume",
            {"Limit": 20, "MediaTypes": "Video", "Fields": "Overview,SeriesName,IndexNumber,ParentIndexNumber"},
        )
        return res.get("Items", [])

    def get_views(self) -> list[dict]:
        return self.get_json(f"/Users/{self.user_id}/Views").get("Items", [])

    def get_items(self, parent_id: str, extra: dict | None = None) -> list[dict]:
        params = {
            "ParentId": parent_id,
            "SortBy": "SortName",
            "Fields": "Overview,SeriesName,IndexNumber,ParentIndexNumber",
            "Limit": 200,
        }
        if extra:
            params.update(extra)
        return self.get_json(f"/Users/{self.user_id}/Items", params).get("Items", [])

    def get_latest(self) -> list[dict]:
        res = self.get_json(
            f"/Users/{self.user_id}/Items/Latest",
            {"Limit": 25, "IncludeItemTypes": "Movie,Episode", "Fields": "SeriesName,IndexNumber,ParentIndexNumber"},
        )
        return res if isinstance(res, list) else []

    def get_seasons(self, series_id: str) -> list[dict]:
        return self.get_json(f"/Shows/{series_id}/Seasons", {"UserId": self.user_id}).get("Items", [])

    def get_episodes(self, series_id: str, season_id: str) -> list[dict]:
        return self.get_json(
            f"/Shows/{series_id}/Episodes",
            {"UserId": self.user_id, "SeasonId": season_id, "Fields": "IndexNumber,ParentIndexNumber"},
        ).get("Items", [])


def load_config() -> dict | None:
    if not os.path.exists(CONFIG_PATH):
        return None
    try:
        with open(CONFIG_PATH, "r", encoding="utf-8") as f:
            return json.load(f)
    except (OSError, json.JSONDecodeError):
        return None


def save_config(client: EmbyLiteClient) -> None:
    os.makedirs(CONFIG_DIR, exist_ok=True)
    data = {
        "server_url": client.server_url,
        "access_token": client.access_token,
        "user_id": client.user_id,
        "device_id": client.device_id,
    }
    with open(CONFIG_PATH, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
    os.chmod(CONFIG_PATH, 0o600)


def format_item(item: dict) -> str:
    itype = item.get("Type", "")
    name = item.get("Name", "?")
    if itype == "Episode":
        series = item.get("SeriesName", "")
        s = item.get("ParentIndexNumber")
        e = item.get("IndexNumber")
        prefix = f"{series} " if series else ""
        code = f"S{s:02d}E{e:02d} " if s is not None and e is not None else ""
        return f"{prefix}{code}{name}"
    if itype in ("Series", "Season", "CollectionFolder", "Folder", "BoxSet"):
        return f"[{name}]"
    year = item.get("ProductionYear")
    return f"{name} ({year})" if year else name


def play_with_mpv(client: EmbyLiteClient, item: dict) -> None:
    item_id = item["Id"]
    resume_ticks = item.get("UserData", {}).get("PlaybackPositionTicks", 0) or 0
    start_sec = int(resume_ticks / TICKS_PER_SECOND) if resume_ticks > 0 else 0

    url = client.stream_url(item_id)
    cmd = ["mpv", "--fs", "--hwdec=auto-safe"]
    if os.environ.get("WAYLAND_DISPLAY") or os.environ.get("DISPLAY"):
        cmd += ["--vo=gpu"]
    else:
        cmd += ["--vo=drm"]
    if start_sec > 5:
        cmd.append(f"--start={start_sec}")
    cmd.append(url)

    client.post_json("/Sessions/Playing", {"ItemId": item_id, "PositionTicks": resume_ticks})
    subprocess.run(cmd, check=False)
    client.post_json("/Sessions/Playing/Stopped", {"ItemId": item_id, "PositionTicks": resume_ticks})


def run_ui(stdscr, client: EmbyLiteClient) -> None:
    curses.curs_set(0)
    stdscr.keypad(True)

    stack: list[tuple[str, list[dict], int]] = []
    status = "Šipky: pohyb | Enter: otevřít/přehrát | Esc/q: zpět | r: obnovit"

    def load_root() -> tuple[str, list[dict], int]:
        entries = [
            {"Id": "__RESUME__", "Name": "Rozkoukané", "Type": "__MENU__"},
            {"Id": "__LATEST__", "Name": "Nedávno přidané", "Type": "__MENU__"},
        ]
        try:
            for v in client.get_views():
                entries.append(v)
        except Exception as e:
            return (f"EmbyPlayer Lite — chyba: {e}", entries, 0)
        return ("EmbyPlayer Lite — Hlavní menu", entries, 0)

    stack.append(load_root())

    while stack:
        title, items, idx = stack[-1]
        h, w = stdscr.getmaxyx()
        stdscr.erase()
        stdscr.addnstr(0, 0, title, max(1, w - 1), curses.A_BOLD)
        stdscr.addnstr(1, 0, "-" * max(1, w - 1), max(1, w - 1))

        visible = max(1, h - 4)
        offset = max(0, min(idx - visible // 2, max(0, len(items) - visible)))
        for row_i in range(visible):
            item_i = offset + row_i
            if item_i >= len(items):
                break
            line = format_item(items[item_i])
            attr = curses.A_REVERSE if item_i == idx else curses.A_NORMAL
            stdscr.addnstr(2 + row_i, 1, line, max(1, w - 2), attr)

        stdscr.addnstr(h - 1, 0, status, max(1, w - 1), curses.A_DIM)
        stdscr.refresh()

        key = stdscr.getch()
        if key in (ord("q"), 27):
            stack.pop()
        elif key == curses.KEY_UP and items:
            stack[-1] = (title, items, max(0, idx - 1))
        elif key == curses.KEY_DOWN and items:
            stack[-1] = (title, items, min(len(items) - 1, idx + 1))
        elif key == ord("r") and len(stack) == 1:
            stack[0] = load_root()
        elif key in (curses.KEY_ENTER, 10, 13) and items:
            sel = items[idx]
            stype = sel.get("Type", "")
            try:
                if sel["Id"] == "__RESUME__":
                    stack.append(("Rozkoukané", client.get_resume(), 0))
                elif sel["Id"] == "__LATEST__":
                    stack.append(("Nedávno přidané", client.get_latest(), 0))
                elif stype in ("CollectionFolder", "Folder", "BoxSet"):
                    stack.append((sel.get("Name", "Knihovna"), client.get_items(sel["Id"]), 0))
                elif stype == "Series":
                    stack.append((sel.get("Name", "Seriál"), client.get_seasons(sel["Id"]), 0))
                elif stype == "Season":
                    series_id = sel.get("SeriesId")
                    if series_id:
                        stack.append((sel.get("Name", "Sezóna"), client.get_episodes(series_id, sel["Id"]), 0))
                elif stype in ("Movie", "Episode", "Video"):
                    curses.def_prog_mode()
                    curses.endwin()
                    try:
                        play_with_mpv(client, sel)
                    finally:
                        curses.reset_prog_mode()
                        stdscr.refresh()
            except Exception as e:
                status = f"Chyba: {e}"


def interactive_login() -> EmbyLiteClient:
    print("=== EmbyPlayer Lite — první přihlášení ===")
    server = input("URL Emby serveru (např. http://192.168.1.10:8096): ").strip()
    user = input("Uživatel: ").strip()
    import getpass
    pw = getpass.getpass("Heslo: ")
    client = EmbyLiteClient.login(server, user, pw)
    save_config(client)
    print(f"Přihlášeno. Konfigurace uložena do {CONFIG_PATH}")
    return client


def main() -> int:
    cfg = load_config()
    if cfg:
        client = EmbyLiteClient(cfg["server_url"], cfg["access_token"], cfg["user_id"], cfg["device_id"])
    else:
        client = interactive_login()
    curses.wrapper(run_ui, client)
    return 0


if __name__ == "__main__":
    sys.exit(main())
