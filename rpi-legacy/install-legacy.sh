#!/usr/bin/env bash
set -euo pipefail

# Instalátor EmbyPlayer Lite (terminálový klient + mpv + HDMI-CEC + offline first-boot)
# Určeno pro 32bitové Raspberry Pi 1 / Zero / RPi 2 v1.1 (armhf / armv6 / armv7) a další slabé Linux stroje.
#
# Použití:
#   sudo bash rpi-legacy/install-legacy.sh [uzivatel] [--no-autologin]

if [ "$(id -u)" -ne 0 ]; then
    echo "Tento skript musí běžet jako root (použijte sudo)." >&2
    exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
KIOSK_USER="emby"
ENABLE_AUTOLOGIN="1"

for arg in "$@"; do
    case "$arg" in
        --no-autologin) ENABLE_AUTOLOGIN="0" ;;
        *) KIOSK_USER="$arg" ;;
    esac
done

echo "=== 1/5 Instalace minimálních balíčků ==="
export DEBIAN_FRONTEND=noninteractive
apt-get update
apt-get install -y --no-install-recommends python3 mpv cec-utils network-manager sudo polkitd zram-tools || \
    apt-get install -y --no-install-recommends python3 mpv cec-utils network-manager sudo policykit-1 || \
    apt-get install -y --no-install-recommends python3 mpv cec-utils sudo

echo "=== 2/5 Uživatel '$KIOSK_USER' a oprávnění ==="
if ! id -u "$KIOSK_USER" >/dev/null 2>&1; then
    useradd -m -s /bin/bash "$KIOSK_USER"
fi
for grp in video render audio input netdev bluetooth plugdev dialout; do
    if getent group "$grp" >/dev/null 2>&1; then
        usermod -aG "$grp" "$KIOSK_USER"
    fi
done

if [ -f "$ROOT_DIR/rpi/sudoers-embyplayer" ]; then
    sed "s/^emby /$KIOSK_USER /" "$ROOT_DIR/rpi/sudoers-embyplayer" >/etc/sudoers.d/embyplayer
    chmod 0440 /etc/sudoers.d/embyplayer
    visudo -cf /etc/sudoers.d/embyplayer
fi
if [ -f "$ROOT_DIR/rpi/50-embyplayer-nm.rules" ]; then
    mkdir -p /etc/polkit-1/rules.d
    sed "s/\"emby\"/\"$KIOSK_USER\"/g" "$ROOT_DIR/rpi/50-embyplayer-nm.rules" >/etc/polkit-1/rules.d/50-embyplayer-nm.rules
    chmod 0644 /etc/polkit-1/rules.d/50-embyplayer-nm.rules
fi

echo "=== 3/5 Instalace EmbyPlayer Lite a HDMI-CEC bridge ==="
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

systemctl enable NetworkManager.service >/dev/null 2>&1 || true

echo "=== 4/5 Offline first-boot konfigurace (Wi-Fi / časové pásmo / SSH / Emby) ==="
if [ -f "$ROOT_DIR/rpi/embyplayer-firstboot.sh" ]; then
    install -m 0755 "$ROOT_DIR/rpi/embyplayer-firstboot.sh" /usr/local/bin/embyplayer-firstboot.sh
    cat >/etc/systemd/system/embyplayer-firstboot.service <<EOF
[Unit]
Description=EmbyPlayer offline first-boot configuration
Before=getty@tty1.service embyplayer-cec.service
After=local-fs.target NetworkManager.service

[Service]
Type=oneshot
ExecStart=/usr/local/bin/embyplayer-firstboot.sh $KIOSK_USER
RemainAfterExit=yes

[Install]
WantedBy=multi-user.target
EOF
    systemctl enable embyplayer-firstboot.service >/dev/null 2>&1 || true
fi
mkdir -p /etc/embyplayer
if [ -f "$ROOT_DIR/rpi/embyplayer.conf.example" ]; then
    install -m 0644 "$ROOT_DIR/rpi/embyplayer.conf.example" /etc/embyplayer/embyplayer.conf.example
    if [ -d /boot/firmware ]; then
        install -m 0644 "$ROOT_DIR/rpi/embyplayer.conf.example" /boot/firmware/embyplayer.conf.example
    elif [ -d /boot ]; then
        install -m 0644 "$ROOT_DIR/rpi/embyplayer.conf.example" /boot/embyplayer.conf.example
    fi
fi

echo "=== 5/5 Auto-login na tty1 a auto-start emby-lite ==="
KIOSK_HOME="$(getent passwd "$KIOSK_USER" | cut -d: -f6)"
if [ "$ENABLE_AUTOLOGIN" = "1" ]; then
    mkdir -p /etc/systemd/system/getty@tty1.service.d
    cat >/etc/systemd/system/getty@tty1.service.d/autologin.conf <<EOF
[Service]
ExecStart=
ExecStart=-/sbin/agetty --autologin $KIOSK_USER --noclear %I \$TERM
EOF
    cat >"$KIOSK_HOME/.bash_profile" <<'EOF'
if [ "$(tty)" = "/dev/tty1" ]; then
    while true; do
        /usr/local/bin/emby-lite || true
        sleep 2
    done
fi
EOF
    chown "$KIOSK_USER:$KIOSK_USER" "$KIOSK_HOME/.bash_profile"
fi

cat <<EOF
Hotovo!
- EmbyPlayer Lite se po restartu spustí automaticky na tty1 (bez potřeby klávesnice).
- Wi-Fi, časové pásmo, SSH, HDMI-CEC i Emby server lze:
  1) přednastavit offline před prvním startem souborem /boot/firmware/embyplayer.conf (vzor: embyplayer.conf.example),
  2) kdykoli měnit přímo v aplikaci v menu „Systém a nastavení“ (ovládání šipkami / TV ovladačem).
EOF
