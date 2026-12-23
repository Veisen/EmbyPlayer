#!/usr/bin/env bash
set -euo pipefail

# EmbyPlayer Kiosk spouštěč pro Raspberry Pi OS Lite / Armbian / Debian (Wayland přes cage)
if [ -f /etc/default/embyplayer ]; then
    # shellcheck disable=SC1091
    source /etc/default/embyplayer
fi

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

# Zajistit čisté nastavení kurzoru
export WLR_NO_HARDWARE_CURSORS=1

# Automatický Low-RAM režim pro RPi 2 v1.2 / RPi 3 / Zero 2 W / 1GB SBC (Armbian)
TOTAL_RAM_MB="$(awk '/MemTotal:/ { printf "%d", $2 / 1024 }' /proc/meminfo 2>/dev/null || echo 2048)"
LOW_RAM="${EMBYPLAYER_LOW_RAM:-auto}"
if [ "$LOW_RAM" = "auto" ]; then
    if [ "$TOTAL_RAM_MB" -le 1600 ]; then
        LOW_RAM="1"
    else
        LOW_RAM="0"
    fi
fi

if [ "$LOW_RAM" = "1" ]; then
    export MALLOC_ARENA_MAX=2
    if [ "$TOTAL_RAM_MB" -le 700 ]; then
        # RPi Zero 2 W / 512 MB RAM
        export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Xms64m -Xmx224m -XX:+UseSerialGC -XX:ReservedCodeCacheSize=48m -Djava.awt.headless=false"
    else
        # RPi 2 v1.2 / RPi 3 / 1 GB SBC
        export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Xms96m -Xmx384m -XX:+UseSerialGC -XX:ReservedCodeCacheSize=64m -Djava.awt.headless=false"
    fi
fi

APP_BIN="${EMBYPLAYER_BIN:-/opt/embyplayer/bin/EmbyPlayer}"
if [ ! -x "$APP_BIN" ]; then
    echo "Chyba: Nenalezena spustitelná binárka $APP_BIN" >&2
    exit 1
fi

LOG_DIR="${HOME:-/tmp}/.cache"
mkdir -p "$LOG_DIR"
LOG_FILE="$LOG_DIR/embyplayer-kiosk.log"

# Nekonečná smyčka s krátkou pauzou, pokud aplikace spadne nebo se restartuje
while true; do
    {
        echo "[$(date -Is)] Spouštím EmbyPlayer ($APP_BIN)..."
    } >>"$LOG_FILE" 2>&1 || true
    if command -v dbus-run-session >/dev/null 2>&1; then
        dbus-run-session -- cage -s -- "$APP_BIN" >>"$LOG_FILE" 2>&1 || true
    else
        cage -s -- "$APP_BIN" >>"$LOG_FILE" 2>&1 || true
    fi
    sleep 2
done
