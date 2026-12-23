#!/usr/bin/env bash
set -euo pipefail

# EmbyPlayer Kiosk spouštěč pro Raspberry Pi OS Lite / Debian (Wayland přes cage)
export EMBYPLAYER_KIOSK=1
export XDG_SESSION_TYPE=wayland
export XDG_CURRENT_DESKTOP=cage
export LIBSEAT_BACKEND=logind
export WLR_LIBINPUT_NO_DEVICES=1
export _JAVA_AWT_WM_NONREPARENTING=1

# PipeWire / PulseAudio runtime
export XDG_RUNTIME_DIR="${XDG_RUNTIME_DIR:-/run/user/$(id -u)}"
mkdir -p "$XDG_RUNTIME_DIR"
chmod 700 "$XDG_RUNTIME_DIR"

# Zajistit čisté nastavení kurzoru a DPMS
export WLR_NO_HARDWARE_CURSORS=1

APP_BIN="${EMBYPLAYER_BIN:-/opt/embyplayer/bin/EmbyPlayer}"
if [ ! -x "$APP_BIN" ]; then
    echo "Chyba: Nenalezena spustitelná binárka $APP_BIN" >&2
    exit 1
fi

# Nekonečná smyčka s krátkou pauzou, pokud aplikace spadne nebo se restartuje
while true; do
    if command -v dbus-run-session >/dev/null 2>&1; then
        dbus-run-session -- cage -s -- "$APP_BIN" || true
    else
        cage -s -- "$APP_BIN" || true
    fi
    sleep 2
done
