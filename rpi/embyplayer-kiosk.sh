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
        export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-Xms64m -Xmx224m -XX:+UseSerialGC -XX:ReservedCodeCacheSize=48m -Djava.awt.headless=false"
    else
        # RPi 2 v1.2 / RPi 3 / 1 GB SBC
        export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-Xms96m -Xmx384m -XX:+UseSerialGC -XX:ReservedCodeCacheSize=64m -Djava.awt.headless=false"
    fi
else
    export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:+$JAVA_TOOL_OPTIONS }-Djava.awt.headless=false"
fi

if [ -n "${EMBYPLAYER_BIN:-}" ]; then
    APP_BIN="$EMBYPLAYER_BIN"
elif [ -x /opt/embyplayer/bin/SferaPlay ]; then
    APP_BIN="/opt/embyplayer/bin/SferaPlay"
else
    APP_BIN="/opt/embyplayer/bin/EmbyPlayer"
fi
if [ ! -x "$APP_BIN" ]; then
    echo "Chyba: Nenalezena spustitelná binárka $APP_BIN" >&2
    exit 1
fi

LOG_DIR="${HOME:-/tmp}/.cache"
mkdir -p "$LOG_DIR"
LOG_FILE="$LOG_DIR/embyplayer-kiosk.log"

XWAYLAND_BIN="$(command -v Xwayland 2>/dev/null || true)"
if [ -z "$XWAYLAND_BIN" ]; then
    {
        echo "[$(date -Is)] CHYBA: Chybí Xwayland! Compose Desktop (AWT/Skiko) vyžaduje XWayland pod cage."
        echo "[$(date -Is)] Oprava: sudo apt-get update && sudo apt-get install -y xwayland libgl1 libegl1 libgl1-mesa-dri"
    } | tee -a "$LOG_FILE" >&2
fi

# Nekonečná smyčka s omezením logu a automatickým přepnutím na software rendering při opakovaném pádu
FAST_CRASH_COUNT=0
while true; do
    # Omezit velikost logu, aby pádová smyčka nezaplnila SD kartu
    if [ -f "$LOG_FILE" ] && [ "$(wc -c <"$LOG_FILE" 2>/dev/null || echo 0)" -gt 2097152 ]; then
        tail -n 500 "$LOG_FILE" >"$LOG_FILE.tmp" 2>/dev/null && mv "$LOG_FILE.tmp" "$LOG_FILE" || true
    fi

    XWAYLAND_BIN="$(command -v Xwayland 2>/dev/null || true)"
    EXTRA_ENV=()
    MODE_LABEL="default"
    if [ "$FAST_CRASH_COUNT" -ge 4 ]; then
        EXTRA_ENV+=(
            "SKIKO_RENDER_API=SOFTWARE"
            "JAVA_TOOL_OPTIONS=${JAVA_TOOL_OPTIONS} -Dskiko.renderApi=SOFTWARE"
            "LIBGL_ALWAYS_SOFTWARE=1"
            "WLR_RENDERER=pixman"
        )
        MODE_LABEL="software+pixman"
    elif [ "$FAST_CRASH_COUNT" -ge 2 ]; then
        EXTRA_ENV+=(
            "SKIKO_RENDER_API=SOFTWARE"
            "JAVA_TOOL_OPTIONS=${JAVA_TOOL_OPTIONS} -Dskiko.renderApi=SOFTWARE"
        )
        MODE_LABEL="skiko-software"
    fi

    START_TS="$(date +%s)"
    {
        echo "[$(date -Is)] Spouštím EmbyPlayer ($APP_BIN), režim=$MODE_LABEL, Xwayland=${XWAYLAND_BIN:-CHYBI}, LOW_RAM=$LOW_RAM..."
    } >>"$LOG_FILE" 2>&1 || true

    EXIT_CODE=0
    if command -v dbus-run-session >/dev/null 2>&1; then
        env "${EXTRA_ENV[@]}" dbus-run-session -- cage -s -- "$APP_BIN" >>"$LOG_FILE" 2>&1 || EXIT_CODE=$?
    else
        env "${EXTRA_ENV[@]}" cage -s -- "$APP_BIN" >>"$LOG_FILE" 2>&1 || EXIT_CODE=$?
    fi

    END_TS="$(date +%s)"
    ELAPSED="$((END_TS - START_TS))"
    echo "[$(date -Is)] EmbyPlayer/cage skončil (exit=$EXIT_CODE, čas=${ELAPSED}s)." >>"$LOG_FILE" 2>&1 || true

    if [ "$ELAPSED" -lt 10 ]; then
        FAST_CRASH_COUNT="$((FAST_CRASH_COUNT + 1))"
        if [ "$FAST_CRASH_COUNT" -ge 3 ]; then
            echo "[$(date -Is)] Opakovaný rychlý pád ($FAST_CRASH_COUNT×) — čekám 5s (log: $LOG_FILE)" >>"$LOG_FILE" 2>&1 || true
            sleep 5
        else
            sleep 2
        fi
    else
        FAST_CRASH_COUNT=0
        sleep 2
    fi
done
