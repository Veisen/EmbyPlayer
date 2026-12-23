#!/usr/bin/env python3
"""
EmbyPlayer Lite — minimální terminálový klient pro 32bitové Raspberry Pi 1 / Zero / RPi 2 v1.1.
- Nulové externí Python závislosti (pouze stdlib + mpv).
- Spotřeba RAM: ~25–40 MB (bez JVM, bez Waylandu, bez X11).
- Přihlášení i BEZ klávesnice:
    1) vestavěná obrazovková klávesnice v curses (šipky + OK / HDMI-CEC),
    2) nebo přes prohlížeč na mobilu/PC (http://<ip-rpi>:8080).
- Přehrávání přímo přes mpv (DRM/KMS nebo GPU výstup) se sledováním rozkoukanosti na Emby serveru.
"""

import curses
import getpass
import html
import http.server
import json
import os
import socket
import subprocess
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid

CONFIG_DIR = os.path.expanduser("~/.config/emby-lite")
CONFIG_PATH = os.path.join(CONFIG_DIR, "config.json")
TICKS_PER_SECOND = 10_000_000

OSK_LOWER = [
    list("1234567890"),
    list("qwertyuiop"),
    list("asdfghjkl:"),
    list("zxcvbnm./-"),
    ["SHIFT", "SYM", "SPACE", "BKSP", "OK", "ZRUŠIT"],
]
OSK_UPPER = [
    list("!@#$%^&*()"),
    list("QWERTYUIOP"),
    list("ASDFGHJKL:"),
    list("ZXCVBNM_?="),
    ["shift", "SYM", "SPACE", "BKSP", "OK", "ZRUŠIT"],
]
OSK_SYM = [
    list("1234567890"),
    list(":/?#@!$&*+"),
    list(".-_~=;,'\"\\"),
    list("()[]{}<>|%"),
    ["ABC", "SHIFT", "SPACE", "BKSP", "OK", "ZRUŠIT"],
]


def get_local_ip() -> str:
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except OSError:
        return "127.0.0.1"


class EmbyLiteClient:
    def __init__(self, server_url: str, access_token: str, user_id: str, device_id: str):
        self.server_url = server_url.rstrip("/")
        self.access_token = access_token
        self.user_id = user_id
        self.device_id = device_id

    def _headers(self) -> dict:
        auth = (
            f'MediaBrowser Client="EmbyPlayerLite", Device="RPi-Legacy", '
            f'DeviceId="{self.device_id}", Version="0.2"'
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
                f'DeviceId="{device_id}", Version="0.2"'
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


def curses_osk_input(stdscr, label: str, initial: str = "", password: bool = False) -> str | None:
    """Obrazovková klávesnice ovládaná pouze šipkami + Enter (HDMI-CEC ovladač)."""
    value = initial
    mode = "lower"
    row, col = 1, 0

    def current_rows() -> list[list[str]]:
        if mode == "upper":
            return OSK_UPPER
        if mode == "sym":
            return OSK_SYM
        return OSK_LOWER

    while True:
        rows = current_rows()
        row = max(0, min(row, len(rows) - 1))
        col = max(0, min(col, len(rows[row]) - 1))

        h, w = stdscr.getmaxyx()
        stdscr.erase()
        stdscr.addnstr(0, 1, label, max(1, w - 2), curses.A_BOLD)
        shown = "*" * len(value) if password else value
        stdscr.addnstr(2, 1, f"> {shown}_", max(1, w - 2), curses.A_UNDERLINE)

        start_y = 4
        for r_i, keys in enumerate(rows):
            x = 2
            for c_i, key_label in enumerate(keys):
                text = f" {key_label} "
                attr = curses.A_REVERSE | curses.A_BOLD if (r_i == row and c_i == col) else curses.A_NORMAL
                if x + len(text) < w - 1 and start_y + r_i * 2 < h - 2:
                    stdscr.addstr(start_y + r_i * 2, x, text, attr)
                x += len(text) + 1

        stdscr.addnstr(h - 1, 1, "Šipky: výběr | Enter: zadat | Esc: zpět (podporuje i fyzickou klávesnici)", max(1, w - 2), curses.A_DIM)
        stdscr.refresh()

        ch = stdscr.getch()
        if ch == curses.KEY_UP:
            row = (row - 1) % len(rows)
            col = min(col, len(rows[row]) - 1)
        elif ch == curses.KEY_DOWN:
            row = (row + 1) % len(rows)
            col = min(col, len(rows[row]) - 1)
        elif ch == curses.KEY_LEFT:
            col = (col - 1) % len(rows[row])
        elif ch == curses.KEY_RIGHT:
            col = (col + 1) % len(rows[row])
        elif ch == 27:  # Esc
            return None
        elif ch in (curses.KEY_BACKSPACE, 127, 8):
            value = value[:-1]
        elif ch in (curses.KEY_ENTER, 10, 13):
            token = rows[row][col]
            if token == "OK":
                return value
            if token == "ZRUŠIT":
                return None
            if token == "BKSP":
                value = value[:-1]
            elif token == "SPACE":
                value += " "
            elif token in ("SHIFT", "shift"):
                mode = "lower" if mode == "upper" else "upper"
            elif token == "SYM":
                mode = "sym"
            elif token == "ABC":
                mode = "lower"
            else:
                value += token
        elif 32 <= ch <= 126:
            # Přímé psaní, pokud je klávesnice přece jen připojená
            value += chr(ch)


def run_web_setup_server(port: int = 8080, stdscr=None) -> EmbyLiteClient | None:
    """Mini HTTP formulář bez externích knihoven — nastavení RPi z mobilu/PC."""
    result: dict = {"client": None, "done": False}
    ip = get_local_ip()
    url_hint = f"http://{ip}:{port}"

    if stdscr is not None:
        h, w = stdscr.getmaxyx()
        stdscr.erase()
        stdscr.addnstr(1, 2, "Nastavení EmbyPlayer Lite přes mobil / PC", max(1, w - 3), curses.A_BOLD)
        stdscr.addnstr(3, 2, f"Otevři v prohlížeči:  {url_hint}", max(1, w - 3), curses.A_REVERSE)
        stdscr.addnstr(5, 2, "Zadej adresu Emby serveru, jméno a heslo.", max(1, w - 3))
        stdscr.addnstr(h - 2, 2, "Stiskni Esc nebo q pro zrušení.", max(1, w - 3), curses.A_DIM)
        stdscr.refresh()
        stdscr.nodelay(True)
    else:
        print(f"=== Nastavení přes prohlížeč: {url_hint} ===")

    class Handler(http.server.BaseHTTPRequestHandler):
        def log_message(self, _fmt, *_args):
            return

        def _send_html(self, body: str, code: int = 200):
            raw = body.encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def do_GET(self):
            self._send_html(
                "<!doctype html><html lang='cs'><meta charset='utf-8'>"
                "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                "<title>EmbyPlayer Lite</title>"
                "<body style='font-family:sans-serif;background:#04121f;color:#f5f8fc;max-width:420px;margin:2rem auto;padding:1rem'>"
                "<h2>EmbyPlayer Lite – přihlášení</h2>"
                "<form method='post' action='/save' style='display:grid;gap:0.75rem'>"
                "<label>Adresa Emby serveru<br><input name='server' value='http://192.168.1.' required style='width:100%;padding:0.6rem'></label>"
                "<label>Uživatel<br><input name='user' required style='width:100%;padding:0.6rem'></label>"
                "<label>Heslo<br><input name='password' type='password' style='width:100%;padding:0.6rem'></label>"
                "<button type='submit' style='padding:0.75rem;background:#12b5e5;color:#fff;border:0;border-radius:6px;font-weight:bold'>Přihlásit a uložit</button>"
                "</form></body></html>"
            )

        def do_POST(self):
            if self.path != "/save":
                self._send_html("Not found", 404)
                return
            length = int(self.headers.get("Content-Length", "0"))
            raw = self.rfile.read(length).decode("utf-8", errors="ignore")
            form = urllib.parse.parse_qs(raw)
            server = form.get("server", [""])[0].strip()
            user = form.get("user", [""])[0].strip()
            pw = form.get("password", [""])[0]
            try:
                client = EmbyLiteClient.login(server, user, pw)
                save_config(client)
                result["client"] = client
                result["done"] = True
                self._send_html(
                    "<!doctype html><html lang='cs'><meta charset='utf-8'>"
                    "<body style='font-family:sans-serif;background:#04121f;color:#4caf50;max-width:420px;margin:2rem auto;padding:1rem'>"
                    "<h2>Hotovo! Přihlášení uloženo.</h2><p>Na TV se nyní načte knihovna.</p></body></html>"
                )
            except Exception as e:
                self._send_html(
                    "<!doctype html><html lang='cs'><meta charset='utf-8'>"
                    "<body style='font-family:sans-serif;background:#04121f;color:#ef5350;max-width:420px;margin:2rem auto;padding:1rem'>"
                    f"<h2>Chyba přihlášení</h2><p>{html.escape(str(e))}</p><a href='/' style='color:#28c9f7'>Zpět</a></body></html>",
                    400,
                )

    httpd = http.server.HTTPServer(("0.0.0.0", port), Handler)
    httpd.timeout = 0.25
    try:
        while not result["done"]:
            httpd.handle_request()
            if stdscr is not None:
                ch = stdscr.getch()
                if ch in (27, ord("q")):
                    break
    finally:
        httpd.server_close()
        if stdscr is not None:
            stdscr.nodelay(False)
    return result["client"]


def curses_login_screen(stdscr) -> EmbyLiteClient | None:
    """Přihlašovací menu ovládané čistě TV ovladačem (bez klávesnice)."""
    curses.curs_set(0)
    stdscr.keypad(True)
    server_url = "http://192.168.1."
    username = ""
    password = ""
    status = "Enter: upravit přes obrazovkovou klávesnici | Esc/q: konec"
    idx = 0

    while True:
        items = [
            f"Server   : {server_url}",
            f"Uživatel : {username or '(prázdné)'}",
            f"Heslo    : {'*' * len(password) if password else '(prázdné)'}",
            "[ Přihlásit se ]",
            "[ Nastavit přes mobil / prohlížeč (:8080) ]",
        ]
        h, w = stdscr.getmaxyx()
        stdscr.erase()
        stdscr.addnstr(0, 1, "EmbyPlayer Lite — přihlášení (ovladačem)", max(1, w - 2), curses.A_BOLD)
        stdscr.addnstr(1, 1, "-" * max(1, w - 2), max(1, w - 2))
        for i, line in enumerate(items):
            attr = curses.A_REVERSE if i == idx else curses.A_NORMAL
            stdscr.addnstr(3 + i * 2, 2, line, max(1, w - 3), attr)
        stdscr.addnstr(h - 1, 1, status, max(1, w - 2), curses.A_DIM)
        stdscr.refresh()

        key = stdscr.getch()
        if key in (ord("q"), 27):
            return None
        elif key == curses.KEY_UP:
            idx = max(0, idx - 1)
        elif key == curses.KEY_DOWN:
            idx = min(len(items) - 1, idx + 1)
        elif key in (curses.KEY_ENTER, 10, 13):
            if idx == 0:
                res = curses_osk_input(stdscr, "Adresa Emby serveru", server_url)
                if res is not None:
                    server_url = res.strip()
            elif idx == 1:
                res = curses_osk_input(stdscr, "Uživatelské jméno", username)
                if res is not None:
                    username = res.strip()
            elif idx == 2:
                res = curses_osk_input(stdscr, "Heslo", password, password=True)
                if res is not None:
                    password = res
            elif idx == 3:
                try:
                    client = EmbyLiteClient.login(server_url, username, password)
                    save_config(client)
                    return client
                except Exception as e:
                    status = f"Chyba: {e}"
            elif idx == 4:
                client = run_web_setup_server(port=8080, stdscr=stdscr)
                if client is not None:
                    return client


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
    pw = getpass.getpass("Heslo: ")
    client = EmbyLiteClient.login(server, user, pw)
    save_config(client)
    print(f"Přihlášeno. Konfigurace uložena do {CONFIG_PATH}")
    return client


def main() -> int:
    if "--web-setup" in sys.argv:
        client = run_web_setup_server(port=8080)
        if not client:
            return 1
        curses.wrapper(run_ui, client)
        return 0

    if "--cli-login" in sys.argv:
        client = interactive_login()
        curses.wrapper(run_ui, client)
        return 0

    cfg = load_config()
    if cfg:
        client = EmbyLiteClient(cfg["server_url"], cfg["access_token"], cfg["user_id"], cfg["device_id"])
        curses.wrapper(run_ui, client)
        return 0

    def _boot(stdscr):
        c = curses_login_screen(stdscr)
        if c is not None:
            run_ui(stdscr, c)

    curses.wrapper(_boot)
    return 0


if __name__ == "__main__":
    sys.exit(main())
