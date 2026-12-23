#!/usr/bin/env python3
"""
Jednoduchý HDMI-CEC -> Linux uinput bridge pro EmbyPlayer na Raspberry Pi.
Čte události z `cec-client` a posílá je jako klávesy do jádra (/dev/uinput),
takže fungují stejně v cage/Wayland, X11 i v Java/Compose UI.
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
KEY_F2 = 60
KEY_F11 = 87
KEY_UP = 103
KEY_LEFT = 105
KEY_RIGHT = 106
KEY_DOWN = 108
KEY_MUTE = 113
KEY_VOLUMEDOWN = 114
KEY_VOLUMEUP = 115
KEY_STOP = 128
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


class UInputKeyboard:
    def __init__(self, name: bytes = b"EmbyPlayer HDMI-CEC"):
        self.fd = os.open("/dev/uinput", os.O_WRONLY | os.O_NONBLOCK)
        fcntl.ioctl(self.fd, UI_SET_EVBIT, EV_KEY)
        fcntl.ioctl(self.fd, UI_SET_EVBIT, EV_SYN)
        for code in set(CEC_KEY_MAP.values()):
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

    def handle_stop(_signum, _frame):
        nonlocal running, proc
        running = False
        if proc and proc.poll() is None:
            proc.terminate()

    signal.signal(signal.SIGTERM, handle_stop)
    signal.signal(signal.SIGINT, handle_stop)

    kbd = UInputKeyboard()
    try:
        while running:
            try:
                proc = subprocess.Popen(
                    ["cec-client", "-t", "p", "-o", "EmbyPlayer", "-d", "8"],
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
                if "key pressed:" not in line.lower():
                    continue
                m = KEY_PRESSED_COLOR_RE.search(line) or KEY_PRESSED_RE.search(line)
                if not m:
                    continue
                key_name = m.group(1).strip().lower()
                code = None
                for k, v in CEC_KEY_MAP.items():
                    if k.lower() == key_name:
                        code = v
                        break
                if code is not None:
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
