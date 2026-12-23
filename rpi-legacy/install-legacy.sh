#!/usr/bin/env bash
set -euo pipefail

# Instalátor EmbyPlayer Lite (terminálový klient + mpv + HDMI-CEC)
# Určeno pro 32bitové Raspberry Pi 1 / Zero / RPi 2 v1.1 (armhf / armv6 / armv7) a další slabé Linux stroje.

if [ "$(id -u)" -ne 0 ]; then
    echo "Tento skript musí běžet jako root (použijte sudo)." >&2
    exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
KIOSK_USER="${1:-emby}"

echo "=== 1/4 Instalace minimálních balíčků ==="
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y --no-install-recommends python3 mpv cec-utils zram-tools || \
    apt-get install -y --no-install-recommends python3 mpv cec-utils

echo "=== 2/4 Uživatel '$KIOSK_USER' ==="
if ! id -u "$KIOSK_USER" >/dev/null 2>&1; then
    useradd -m -s /bin/bash "$KIOSK_USER"
fi
for grp in video render audio input; do
    if getent group "$grp" >/dev/null 2>&1; then
        usermod -aG "$grp" "$KIOSK_USER"
    fi
done

echo "=== 3/4 Instalace EmbyPlayer Lite a HDMI-CEC bridge ==="
install -m 0755 "$SCRIPT_DIR/emby_lite.py" /usr/local/bin/emby-lite
if [ -f "$ROOT_DIR/rpi/embyplayer-cec.py" ]; then
    install -m 0755 "$ROOT_DIR/rpi/embyplayer-cec.py" /usr/local/bin/embyplayer-cec.py
    cat >/etc/systemd/system/embyplayer-cec.service <<'EOF'
[Unit]
Description=EmbyPlayer HDMI-CEC uinput bridge
After=multi-user.target

[Service]
Type=simple
ExecStart=/usr/bin/python3 /usr/local/bin/embyplayer-cec.py
Restart=always
RestartSec=3

[Install]
WantedBy=multi-user.target
EOF
    echo "uinput" >/etc/modules-load.d/embyplayer-uinput.conf
    systemctl enable embyplayer-cec.service >/dev/null 2>&1 || true
fi

echo "=== 4/4 Auto-login na tty1 (volitelné — spusťte jednou ručně pro přihlášení) ==="
cat <<EOF
Hotovo!
1. Přihlaste se jako '$KIOSK_USER' a spusťte poprvé ručně:
     sudo -u $KIOSK_USER emby-lite
   (zadáte URL serveru, jméno a heslo; uloží se do ~/.config/emby-lite/config.json).
2. Chcete-li automatický start po zapnutí na tty1, přidejte do ~${KIOSK_USER}/.bash_profile:
     [ "\$(tty)" = "/dev/tty1" ] && exec /usr/local/bin/emby-lite
EOF
