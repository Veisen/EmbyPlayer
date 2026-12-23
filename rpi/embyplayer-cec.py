#!/usr/bin/env python3
"""
HDMI-CEC -> Linux uinput bridge pro EmbyPlayer na Raspberry Pi / Linuxu.
- Čte události z `cec-client` a posílá je jako klávesy do jádra (/dev/uinput),
  takže fungují v cage/Wayland, X11, tty1 i Java/Compose UI.
- Podporuje konfiguraci z ~/.config/embyplayer/cec.conf (nebo /etc/embyplayer/cec.conf):
    osd_name=EmbyPlayer
    wake_tv_on_start=1
    turn_off_tv_on_shutdown=1
    wake_display_on_remote_key=1
    forward_volume_keys=0
    on_tv_standby_action=SCREEN_OFF   # NONE | SCREEN_OFF | SUSPEND
"""

import fcntl
import os
import re
import signal
import struct
import subprocess
import sys
import time

# Linux input constants
EV_SYN = 0x00
EV_KEY = 0x01
SYN_REPORT = 0x00

UI_SET_EVBIT = 0x40045564
UI_SET_KEYBIT = 0x40045565
UI_DEV_CREATE = 0x5501
UI_DEV_DESTROY = 0x5502
UI_DEV_SETUP = 0x405C5503

BUS_USB = 0x03

# Key codes (linux/input-event-codes.h)
KEY_ESC = 1
KEY_ENTER = 28
KEY_SPACE = 57
KEY_UP = 103
KEY_LEFT = 105
KEY_RIGHT = 106
KEY_DOWN = 108
KEY_MUTE = 113
KEY_VOLUMEDOWN = 114
KEY_VOLUMEUP = 115
KEY_STOP = 128
KEY_WAKEUP = 143
KEY_PLAYPAUSE = 164
KEY_NEXTSONG = 163
KEY_PREVIOUSSONG = 165
KEY_REWIND = 168
KEY_FASTFORWARD = 208
KEY_INFO = 358
KEY_SUBTITLE = 370
KEY_RED = 398
KEY_GREEN = 399
KEY_YELLOW = 400
KEY_BLUE = 401

VOLUME_KEYS = {KEY_VOLUMEUP, KEY_VOLUMEDOWN, KEY_MUTE}

# Mapování názvů tlačítek z cec-client na Linux keycodes
CEC_KEY_MAP = {
    "select": KEY_ENTER,
    "up": KEY_UP,
    "down": KEY_DOWN,
    "left": KEY_LEFT,
    "right": KEY_RIGHT,
    "exit": KEY_ESC,
    "root menu": KEY_ESC,
    "setup menu": KEY_INFO,
    "contents menu": KEY_INFO,
    "display information": KEY_INFO,
    "play": KEY_PLAYPAUSE,
    "pause": KEY_PLAYPAUSE,
    "stop": KEY_STOP,
    "rewind": KEY_REWIND,
    "fast forward": KEY_FASTFORWARD,
    "forward": KEY_NEXTSONG,
    "backward": KEY_PREVIOUSSONG,
    "volume up": KEY_VOLUMEUP,
    "volume down": KEY_VOLUMEDOWN,
    "mute": KEY_MUTE,
    "F1 (blue)": KEY_BLUE,
    "F2 (red)": KEY_RED,
    "F3 (green)": KEY_GREEN,
    "F4 (yellow)": KEY_YELLOW,
    "sub picture": KEY_SUBTITLE,
}

KEY_PRESSED_RE = re.compile(r"key pressed:\s*([^(]+?)(?:\s*\([^)]*\))?(?:\s+duration|$)", re.IGNORECASE)
KEY_PRESSED_COLOR_RE = re.compile(r"key pressed:\s*(F\d\s*\([^)]+\))", re.IGNORECASE)
ASLEEP_MARKER_PATH = "/tmp/embyplayer-display-asleep"


def find_cec_conf_paths() -> list[str]:
    paths: list[str] = []
    env_path = os.environ.get("EMBYPLAYER_CEC_CONF", "").strip()
    if env_path:
        paths.append(env_path)
    paths.append(os.path.expanduser("~/.config/embyplayer/cec.conf"))
    # Když služba běží jako root, zkusit konfiguraci uživatele emby
    emby_home = "/home/emby/.config/embyplayer/cec.conf"
    if emby_home not in paths:
        paths.append(emby_home)
    paths.append("/etc/embyplayer/cec.conf")
    return paths


def load_cec_config() -> dict:
    cfg = {
        "osd_name": "EmbyPlayer",
        "wake_tv_on_start": True,
        "turn_off_tv_on_shutdown": True,
        "wake_display_on_remote_key": True,
        "forward_volume_keys": False,
        "on_tv_standby_action": "SCREEN_OFF",
    }
    for path in find_cec_conf_paths():
        if not os.path.isfile(path):
            continue
        try:
            with open(path, "r", encoding="utf-8") as f:
                for raw in f:
                    line = raw.strip()
                    if not line or line.startswith("#") or "=" not in line:
                        continue
                    k, v = line.split("=", 1)
                    k = k.strip().lower()
                    v = v.strip().strip('"').strip("'")
                    if k == "osd_name" and v:
                        cfg["osd_name"] = v[:13]
                    elif k in ("wake_tv_on_start", "turn_off_tv_on_shutdown", "wake_display_on_remote_key", "forward_volume_keys"):
                        cfg[k] = v.lower() in ("1", "true", "yes", "on")
                    elif k == "on_tv_standby_action" and v.upper() in ("NONE", "SCREEN_OFF", "SUSPEND"):
                        cfg["on_tv_standby_action"] = v.upper()
            break
        except OSError:
            continue
    return cfg


def send_cec_command(cmd: str) -> None:
    try:
        subprocess.run(
            ["cec-client", "-s", "-d", "1"],
            input=f"{cmd}\n",
            text=True,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            timeout=5,
            check=False,
        )
    except (OSError, subprocess.SubprocessError):
        pass


def set_display_power(on: bool) -> None:
    # 1. Wayland (wlr-randr) — hledá aktivní runtime dir uživatele emby / uid 1000
    state_flag = "--on" if on else "--off"
    for uid in ("1000", "0"):
        runtime_dir = f"/run/user/{uid}"
        if not os.path.isdir(runtime_dir):
            continue
        for entry in os.listdir(runtime_dir):
            if entry.startswith("wayland-"):
                env = os.environ.copy()
                env["XDG_RUNTIME_DIR"] = runtime_dir
                env["WAYLAND_DISPLAY"] = entry
                try:
                    out = subprocess.check_output(["wlr-randr"], env=env, text=True, timeout=3, stderr=subprocess.DEVNULL)
                    outputs = [l.split()[0] for l in out.splitlines() if l and not l[0].isspace()]
                    for out_name in outputs:
                        subprocess.run(
                            ["wlr-randr", "--output", out_name, state_flag],
                            env=env,
                            stdout=subprocess.DEVNULL,
                            stderr=subprocess.DEVNULL,
                            timeout=3,
                            check=False,
                        )
                    return
                except (OSError, subprocess.SubprocessError):
                    continue
    # 2. Legacy RPi vcgencmd fallback
    try:
        subprocess.run(
            ["vcgencmd", "display_power", "1" if on else "0"],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            timeout=3,
            check=False,
        )
    except (OSError, subprocess.SubprocessError):
        pass


def handle_tv_standby(action: str) -> None:
    if action == "NONE":
        return
    if action == "SUSPEND":
        subprocess.run(["systemctl", "suspend"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, check=False)
    else:
        try:
            with open(ASLEEP_MARKER_PATH, "w", encoding="utf-8") as f:
                f.write("1\n")
        except OSError:
            pass
        set_display_power(False)


class UInputKeyboard:
    def __init__(self, name: bytes = b"EmbyPlayer HDMI-CEC"):
        self.fd = os.open("/dev/uinput", os.O_WRONLY | os.O_NONBLOCK)
        fcntl.ioctl(self.fd, UI_SET_EVBIT, EV_KEY)
        fcntl.ioctl(self.fd, UI_SET_EVBIT, EV_SYN)
        all_codes = set(CEC_KEY_MAP.values()) | {KEY_WAKEUP}
        for code in all_codes:
            fcntl.ioctl(self.fd, UI_SET_KEYBIT, code)

        # struct uinput_setup { struct input_id id; char name[80]; __u32 ff_effects_max; }
        setup = struct.pack("<HHHH80sI", BUS_USB, 0x1D6B, 0x0104, 1, name, 0)
        fcntl.ioctl(self.fd, UI_DEV_SETUP, setup)
        fcntl.ioctl(self.fd, UI_DEV_CREATE)
        time.sleep(0.2)

    def tap(self, key_code: int) -> None:
        self._emit(EV_KEY, key_code, 1)
        self._emit(EV_SYN, SYN_REPORT, 0)
        time.sleep(0.03)
        self._emit(EV_KEY, key_code, 0)
        self._emit(EV_SYN, SYN_REPORT, 0)

    def _emit(self, ev_type: int, code: int, value: int) -> None:
        t = time.time()
        sec = int(t)
        usec = int((t - sec) * 1_000_000)
        event = struct.pack("<llHHI", sec, usec, ev_type, code, value)
        os.write(self.fd, event)

    def close(self) -> None:
        try:
            fcntl.ioctl(self.fd, UI_DEV_DESTROY)
        except OSError:
            pass
        try:
            os.close(self.fd)
        except OSError:
            pass


def main() -> int:
    running = True
    proc = None
    display_asleep = False

    def handle_stop(_signum, _frame):
        nonlocal running, proc
        running = False
        if proc and proc.poll() is None:
            proc.terminate()

    signal.signal(signal.SIGTERM, handle_stop)
    signal.signal(signal.SIGINT, handle_stop)

    cfg = load_cec_config()
    if cfg["wake_tv_on_start"]:
        send_cec_command("on 0")
        send_cec_command("as")

    kbd = UInputKeyboard()
    try:
        while running:
            cfg = load_cec_config()
            try:
                proc = subprocess.Popen(
                    ["cec-client", "-t", "p", "-o", cfg["osd_name"], "-d", "8"],
                    stdout=subprocess.PIPE,
                    stderr=subprocess.STDOUT,
                    stdin=subprocess.PIPE,
                    text=True,
                    bufsize=1,
                )
            except FileNotFoundError:
                print("Chyba: cec-client není nainstalován (balíček cec-utils).", file=sys.stderr)
                return 1

            assert proc.stdout is not None
            for raw_line in proc.stdout:
                if not running:
                    break
                line = raw_line.strip()
                lower = line.lower()

                # Detekce uspání TV (HDMI-CEC opcode 0x36 Standby)
                if ">> 0f:36" in lower or "standby" in lower and "from tv" in lower:
                    display_asleep = True
                    handle_tv_standby(cfg["on_tv_standby_action"])
                    continue

                # Detekce zapnutí TV / přepnutí na náš vstup (Active Source / Routing Change)
                if cfg["wake_display_on_remote_key"] and (
                    "tv (0): power status changed from 'standby' to 'on'" in lower
                    or ("active source" in lower and "routing" in lower)
                ):
                    set_display_power(True)
                    try:
                        if os.path.exists(ASLEEP_MARKER_PATH):
                            os.remove(ASLEEP_MARKER_PATH)
                    except OSError:
                        pass
                    kbd.tap(KEY_WAKEUP)
                    display_asleep = False
                    continue

                if "key pressed:" not in lower:
                    continue
                m = KEY_PRESSED_COLOR_RE.search(line) or KEY_PRESSED_RE.search(line)
                if not m:
                    continue
                key_name = m.group(1).strip().lower()

                # Jakékoli tlačítko z ovladače při vypnutém displeji ho probudí (i když ho uspal UI)
                marker_asleep = os.path.exists(ASLEEP_MARKER_PATH)
                if cfg["wake_display_on_remote_key"] and (display_asleep or marker_asleep):
                    set_display_power(True)
                    try:
                        if marker_asleep:
                            os.remove(ASLEEP_MARKER_PATH)
                    except OSError:
                        pass
                    kbd.tap(KEY_WAKEUP)
                    display_asleep = False
                    continue

                code = None
                for k, v in CEC_KEY_MAP.items():
                    if k.lower() == key_name:
                        code = v
                        break
                if code is None:
                    continue
                if code in VOLUME_KEYS and not cfg["forward_volume_keys"]:
                    continue
                kbd.tap(code)

            if running:
                proc.wait(timeout=5)
                time.sleep(2)
    finally:
        if proc and proc.poll() is None:
            proc.terminate()
        kbd.close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
