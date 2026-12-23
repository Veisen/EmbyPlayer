#!/usr/bin/env bash
set -euo pipefail

# Idempotentní instalátor EmbyPlayer Kiosk pro Raspberry Pi OS Lite (64-bit) / Debian Bookworm+
# Spouštějte jako root: sudo ./install-on-rpi.sh [cesta-k-distributable-adresari]

if [ "$(id -u)" -ne 0 ]; then
    echo "Tento skript musí běžet jako root (použijte sudo)." >&2
    exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST_DIR="${1:-}"
KIOSK_USER="emby"

echo "=== 1/7 Instalace systémových balíčků ==="
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y --no-install-recommends \
    cage \
    wlr-randr \
    network-manager \
    pipewire \
    wireplumber \
    pipewire-pulse \
    pipewire-audio-client-libraries \
    bluez \
    cec-utils \
    python3 \
    mpv \
    libmpv2 \
    vlc \
    libvlc5 \
    libasound2 \
    libx11-6 \
    libxext6 \
    libxrender1 \
    libxtst6 \
    libxi6 \
    libfreetype6 \
    libfontconfig1 \
    fonts-dejavu-core \
    fonts-noto-core \
    dbus-user-session \
    polkitd \
    sudo \
    ca-certificates \
    curl

echo "=== 2/7 Vytvoření kiosk uživatele '$KIOSK_USER' ==="
if ! id -u "$KIOSK_USER" >/dev/null 2>&1; then
    useradd -m -s /bin/bash "$KIOSK_USER"
fi
for grp in video render audio input netdev bluetooth plugdev dialout; do
    if getent group "$grp" >/dev/null 2>&1; then
        usermod -aG "$grp" "$KIOSK_USER"
    fi
done

echo "=== 3/7 Instalace aplikace do /opt/embyplayer ==="
if [ -n "$DIST_DIR" ] && [ -d "$DIST_DIR" ]; then
    rm -rf /opt/embyplayer
    mkdir -p /opt/embyplayer
    cp -a "$DIST_DIR"/. /opt/embyplayer/
    chown -R root:root /opt/embyplayer
    chmod -R a+rX /opt/embyplayer
    if [ -f /opt/embyplayer/bin/EmbyPlayer ]; then
        chmod +x /opt/embyplayer/bin/EmbyPlayer
    fi
else
    echo "Poznámka: Nebyl předán adresář distributable – předpokládám, že /opt/embyplayer již existuje."
fi

echo "=== 4/7 Instalace spouštěče a HDMI-CEC bridge ==="
install -m 0755 "$SCRIPT_DIR/embyplayer-kiosk.sh" /usr/local/bin/embyplayer-kiosk.sh
install -m 0755 "$SCRIPT_DIR/embyplayer-cec.py" /usr/local/bin/embyplayer-cec.py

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

# Povolit modul uinput pro HDMI-CEC klávesnici
echo "uinput" >/etc/modules-load.d/embyplayer-uinput.conf

echo "=== 5/7 Sudoers & polkit oprávnění ==="
install -m 0440 "$SCRIPT_DIR/sudoers-embyplayer" /etc/sudoers.d/embyplayer
visudo -cf /etc/sudoers.d/embyplayer

mkdir -p /etc/polkit-1/rules.d
install -m 0644 "$SCRIPT_DIR/50-embyplayer-nm.rules" /etc/polkit-1/rules.d/50-embyplayer-nm.rules

echo "=== 6/7 Auto-login na tty1 a auto-start cage kiosku ==="
mkdir -p /etc/systemd/system/getty@tty1.service.d
cat >/etc/systemd/system/getty@tty1.service.d/autologin.conf <<EOF
[Service]
ExecStart=
ExecStart=-/sbin/agetty --autologin $KIOSK_USER --noclear %I \$TERM
EOF

cat >"/home/$KIOSK_USER/.bash_profile" <<'EOF'
if [ -z "${WAYLAND_DISPLAY:-}" ] && [ "$(tty)" = "/dev/tty1" ]; then
    exec /usr/local/bin/embyplayer-kiosk.sh
fi
EOF
chown "$KIOSK_USER:$KIOSK_USER" "/home/$KIOSK_USER/.bash_profile"

# Povolit systemd služby
systemctl enable NetworkManager.service || true
systemctl enable bluetooth.service || true
systemctl enable embyplayer-cec.service || true

# Povolit linger, aby user PipeWire/WirePlumber fungoval spolehlivě
loginctl enable-linger "$KIOSK_USER" || true

echo "=== 7/7 Úprava boot config.txt (pokud jde o Raspberry Pi) ==="
CONFIG_TXT=""
if [ -f /boot/firmware/config.txt ]; then
    CONFIG_TXT="/boot/firmware/config.txt"
elif [ -f /boot/config.txt ]; then
    CONFIG_TXT="/boot/config.txt"
fi
if [ -n "$CONFIG_TXT" ] && ! grep -q "EmbyPlayer Kiosk" "$CONFIG_TXT"; then
    {
        echo ""
        cat "$SCRIPT_DIR/config.txt.snippet"
    } >>"$CONFIG_TXT"
    echo "Přidána konfigurace do $CONFIG_TXT"
fi

echo "Hotovo! Po restartu se EmbyPlayer spustí automaticky přes cage (Wayland)."
