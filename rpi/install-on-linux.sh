#!/usr/bin/env bash
set -euo pipefail

# Univerzální idempotentní instalátor EmbyPlayer Kiosk pro:
#   - Raspberry Pi OS Lite (64-bit): RPi 2 v1.2 / RPi 3 / Zero 2 W / RPi 4 / RPi 5
#   - Armbian Minimal (Debian/Ubuntu ARM64): Amlogic, Allwinner, Rockchip (Orange Pi, Radxa, Odroid, ...)
#   - Obecný Debian / Ubuntu (ARM64 i x86_64, např. Intel/AMD mini PC / HTPC)
#
# Spouštějte jako root:
#   sudo bash rpi/install-on-linux.sh [cesta-k-distributable] [--low-ram] [--no-cec] [--no-config-txt] [--user=emby]

if [ "$(id -u)" -ne 0 ]; then
    echo "Tento skript musí běžet jako root (použijte sudo)." >&2
    exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST_DIR=""
KIOSK_USER="emby"
FORCE_LOW_RAM="auto"
INSTALL_CEC="auto"
FORCE_ENABLE_CEC="0"
TOUCH_CONFIG_TXT="auto"
DISABLE_FIRSTBOOT_WIZARD="auto"

for arg in "$@"; do
    case "$arg" in
        --low-ram) FORCE_LOW_RAM="1" ;;
        --no-low-ram) FORCE_LOW_RAM="0" ;;
        --no-cec) INSTALL_CEC="0" ;;
        --cec) INSTALL_CEC="1" ;;
        --enable-cec) FORCE_ENABLE_CEC="1"; INSTALL_CEC="1" ;;
        --config-txt) TOUCH_CONFIG_TXT="1" ;;
        --no-config-txt) TOUCH_CONFIG_TXT="0" ;;
        --disable-firstboot-wizard) DISABLE_FIRSTBOOT_WIZARD="1" ;;
        --user=*) KIOSK_USER="${arg#--user=}" ;;
        -h|--help)
            sed -n '3,11p' "$0"
            exit 0
            ;;
        *)
            if [ -z "$DIST_DIR" ]; then
                DIST_DIR="$arg"
            else
                echo "Neznámý argument: $arg" >&2
                exit 1
            fi
            ;;
    esac
done

# --- Detekce platformy, architektury a RAM ---
ARCH="$(uname -m)"
IS_RPI="0"
IS_ARMBIAN="0"
BOARD_MODEL="Linux ($ARCH)"

if [ -f /proc/device-tree/model ]; then
    BOARD_MODEL="$(tr -d '\0' </proc/device-tree/model)"
    if echo "$BOARD_MODEL" | grep -qi "raspberry pi"; then
        IS_RPI="1"
    fi
fi
if [ -f /etc/armbian-release ]; then
    IS_ARMBIAN="1"
    if [ "$BOARD_MODEL" = "Linux ($ARCH)" ]; then
        BOARD_MODEL="$(grep -E '^BOARD_NAME=' /etc/armbian-release | cut -d= -f2- | tr -d '"' || echo "Armbian ($ARCH)")"
    fi
fi

if [ "$ARCH" != "aarch64" ] && [ "$ARCH" != "x86_64" ]; then
    echo "VAROVÁNÍ: Detekována architektura '$ARCH'." >&2
    echo "Compose Desktop (JVM + Skiko) oficiálně podporuje pouze aarch64 (64-bit) a x86_64." >&2
    echo "Pro 32bitové Raspberry Pi 1 / Zero / RPi 2 v1.1 použijte: rpi-legacy/install-legacy.sh" >&2
    exit 1
fi

TOTAL_RAM_MB="$(awk '/MemTotal:/ { printf "%d", $2 / 1024 }' /proc/meminfo 2>/dev/null || echo 2048)"
LOW_RAM_ACTIVE="0"
if [ "$FORCE_LOW_RAM" = "1" ]; then
    LOW_RAM_ACTIVE="1"
elif [ "$FORCE_LOW_RAM" = "auto" ] && [ "$TOTAL_RAM_MB" -le 1600 ]; then
    LOW_RAM_ACTIVE="1"
fi

echo "=== EmbyPlayer Kiosk Instalátor ==="
echo "Zařízení : $BOARD_MODEL"
echo "Arch     : $ARCH | RAM: ${TOTAL_RAM_MB} MB | Low-RAM režim: $( [ "$LOW_RAM_ACTIVE" = "1" ] && echo "ANO" || echo "NE" )"
echo "Uživatel : $KIOSK_USER"

echo "=== 1/7 Instalace systémových balíčků ==="
export DEBIAN_FRONTEND=noninteractive
apt-get update

# Pomocník: vybere první dostupný balíček z předaných variant (Bookworm vs Trixie vs Ubuntu/Armbian)
pick_pkg() {
    for p in "$@"; do
        if apt-cache show "$p" >/dev/null 2>&1; then
            echo "$p"
            return 0
        fi
    done
    return 1
}

PACKAGES=(
    cage
    xwayland
    wlr-randr
    network-manager
    bluez
    python3
    mpv
    vlc
    libvlc5
    libx11-6
    libxext6
    libxrender1
    libxtst6
    libxi6
    libfreetype6
    libfontconfig1
    fonts-dejavu-core
    dbus-user-session
    sudo
    ca-certificates
    curl
)

# Variabilní balíčky napříč Debian Bookworm / Trixie / Ubuntu / Armbian
# (X11/XCB/OpenGL/EGL vyžaduje Compose Desktop / Skiko / AWT pod cage + XWayland)
for group in \
    "libgl1" \
    "libglx-mesa0" \
    "libegl1" \
    "libegl-mesa0" \
    "libgles2" \
    "libgl1-mesa-dri" \
    "libxrandr2" \
    "libxcursor1" \
    "libxfixes3" \
    "libxinerama1" \
    "libxdamage1" \
    "libxcomposite1" \
    "libx11-xcb1" \
    "libxcb1" \
    "libxcb-cursor0" \
    "libxcb-icccm4" \
    "libxcb-image0" \
    "libxcb-keysyms1" \
    "libxcb-render-util0" \
    "libxcb-shape0" \
    "libxcb-xkb1" \
    "libxkbcommon0" \
    "libxkbcommon-x11-0" \
    "libxshmfence1" \
    "libdbus-1-3" \
    "libmpv2 libmpv1" \
    "libasound2t64 libasound2" \
    "polkitd policykit-1" \
    "fonts-noto-core" \
    "pipewire" \
    "wireplumber" \
    "pipewire-pulse" \
    "pipewire-audio-client-libraries" \
    "libspa-0.2-bluetooth"
do
    # shellcheck disable=SC2086
    if pkg="$(pick_pkg $group)"; then
        PACKAGES+=("$pkg")
    fi
done

if [ "$INSTALL_CEC" != "0" ]; then
    if pkg="$(pick_pkg cec-utils)"; then
        PACKAGES+=("$pkg")
        INSTALL_CEC="1"
    else
        INSTALL_CEC="0"
    fi
fi

# ZRAM swap pro starší / Low-RAM desky (RPi 2 v1.2, RPi 3, Zero 2 W, 1GB SBC)
if [ "$LOW_RAM_ACTIVE" = "1" ]; then
    if pkg="$(pick_pkg zram-tools)"; then
        PACKAGES+=("$pkg")
    fi
fi

apt-get install -y --no-install-recommends "${PACKAGES[@]}"

# VA-API ovladače pro x86_64 HTPC / mini PC
if [ "$ARCH" = "x86_64" ]; then
    for pkg in mesa-va-drivers intel-media-va-driver vainfo; do
        apt-get install -y --no-install-recommends "$pkg" >/dev/null 2>&1 || true
    done
fi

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
else
    echo "Poznámka: Nebyl předán adresář distributable – předpokládám, že /opt/embyplayer již existuje."
fi
if [ -d /opt/embyplayer ]; then
    chown -R root:root /opt/embyplayer
    chmod -R a+rX /opt/embyplayer
    if [ -f /opt/embyplayer/bin/EmbyPlayer ]; then
        chmod +x /opt/embyplayer/bin/EmbyPlayer
    fi
fi

echo "=== 4/7 Konfigurace prostředí, Low-RAM profilu a HDMI-CEC ==="
install -m 0755 "$SCRIPT_DIR/embyplayer-kiosk.sh" /usr/local/bin/embyplayer-kiosk.sh
install -m 0755 "$SCRIPT_DIR/embyplayer-cec.py" /usr/local/bin/embyplayer-cec.py
if [ -f "$SCRIPT_DIR/embyplayer-update.sh" ]; then
    install -m 0755 "$SCRIPT_DIR/embyplayer-update.sh" /usr/local/bin/embyplayer-update.sh
fi
if [ -f "$SCRIPT_DIR/embyplayer-firstboot.sh" ]; then
    install -m 0755 "$SCRIPT_DIR/embyplayer-firstboot.sh" /usr/local/bin/embyplayer-firstboot.sh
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
if [ -f "$SCRIPT_DIR/embyplayer.conf.example" ]; then
    install -m 0644 "$SCRIPT_DIR/embyplayer.conf.example" /etc/embyplayer/embyplayer.conf.example
    if [ -d /boot/firmware ]; then
        install -m 0644 "$SCRIPT_DIR/embyplayer.conf.example" /boot/firmware/embyplayer.conf.example
    elif [ -d /boot ]; then
        install -m 0644 "$SCRIPT_DIR/embyplayer.conf.example" /boot/embyplayer.conf.example
    fi
fi

cat >/etc/default/embyplayer <<EOF
# Generováno skriptem install-on-linux.sh
EMBYPLAYER_LOW_RAM=$LOW_RAM_ACTIVE
EMBYPLAYER_ARCH=$ARCH
EMBYPLAYER_IS_RPI=$IS_RPI
EMBYPLAYER_IS_ARMBIAN=$IS_ARMBIAN
EMBYPLAYER_USER=$KIOSK_USER
EOF

if [ "$LOW_RAM_ACTIVE" = "1" ] && [ -f /etc/default/zramswap ]; then
    cat >/etc/default/zramswap <<'EOF'
ALGO=lz4
PERCENT=50
PRIORITY=100
EOF
    systemctl enable --now zramswap.service >/dev/null 2>&1 || true
fi

if [ "$INSTALL_CEC" = "1" ]; then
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
fi

echo "=== 5/7 Sudoers & polkit oprávnění ==="
sed "s/^emby /$KIOSK_USER /" "$SCRIPT_DIR/sudoers-embyplayer" >/etc/sudoers.d/embyplayer
chmod 0440 /etc/sudoers.d/embyplayer
visudo -cf /etc/sudoers.d/embyplayer

mkdir -p /etc/polkit-1/rules.d
sed "s/\"emby\"/\"$KIOSK_USER\"/g" "$SCRIPT_DIR/50-embyplayer-nm.rules" >/etc/polkit-1/rules.d/50-embyplayer-nm.rules
chmod 0644 /etc/polkit-1/rules.d/50-embyplayer-nm.rules

echo "=== 6/7 Auto-login na tty1 a auto-start cage kiosku ==="
if [ "$DISABLE_FIRSTBOOT_WIZARD" = "auto" ]; then
    DISABLE_FIRSTBOOT_WIZARD="$IS_RPI"
fi
if [ "$DISABLE_FIRSTBOOT_WIZARD" = "1" ]; then
    echo "Vypínám Raspberry Pi OS průvodce prvním spuštěním (userconf-pi / cloud-init)..."
    if command -v cancel-rename >/dev/null 2>&1; then
        cancel-rename "$KIOSK_USER" >/dev/null 2>&1 || true
    fi
    for svc in userconfig.service userconf-pi.service userconf.service rpi-eeprom-update-wizard.service; do
        systemctl disable "$svc" >/dev/null 2>&1 || true
        systemctl mask "$svc" >/dev/null 2>&1 || true
    done
    rm -f /etc/systemd/system/multi-user.target.wants/userconfig.service \
          /etc/systemd/system/getty@tty1.service.d/00-userconf*.conf \
          /etc/systemd/system/getty@tty1.service.d/userconf*.conf \
          /etc/systemd/system/getty@tty1.service.d/noclear.conf \
          /var/lib/userconf-pi/autologin \
          /etc/ssh/sshd_config.d/rename_user.conf \
          /etc/sudoers.d/010_wiz-nopasswd \
          /etc/xdg/autostart/piwiz.desktop \
          /etc/xdg/autostart/deluser.desktop \
          /boot/firmware/userconf /boot/firmware/userconf.txt \
          /boot/userconf /boot/userconf.txt
    rmdir --ignore-fail-on-non-empty /var/lib/userconf-pi 2>/dev/null || true
    if id -u rpi-first-boot-wizard >/dev/null 2>&1; then
        userdel -r rpi-first-boot-wizard >/dev/null 2>&1 || true
    fi
    # Raspberry Pi OS Trixie používá cloud-init – zakázat, aby nepřepsal uživatele / tty1
    if [ -d /etc/cloud ]; then
        touch /etc/cloud/cloud-init.disabled
        for svc in cloud-init-local.service cloud-init.service cloud-config.service cloud-final.service; do
            systemctl disable "$svc" >/dev/null 2>&1 || true
        done
    fi
    for cmdline in /boot/firmware/cmdline.txt /boot/cmdline.txt; do
        if [ -f "$cmdline" ]; then
            sed -i 's/ systemd\.run=[^ ]*//g; s/ systemd\.run_success_action=[^ ]*//g; s/ systemd\.unit=kernel-command-line\.target//g' "$cmdline"
        fi
    done
fi

mkdir -p /etc/systemd/system/getty@tty1.service.d
rm -f /etc/systemd/system/getty@tty1.service.d/autologin.conf
cat >/etc/systemd/system/getty@tty1.service.d/autologin.conf <<EOF
[Service]
ExecStart=
ExecStart=-/sbin/agetty --autologin $KIOSK_USER --noclear %I \$TERM
EOF

# Kritické pro RPi OS Bookworm / Trixie Lite: getty@tty1 bývá vypnuté po userconf-pi
systemctl unmask getty@tty1.service >/dev/null 2>&1 || true
systemctl enable getty@tty1.service >/dev/null 2>&1 || true
systemctl set-default multi-user.target >/dev/null 2>&1 || true

KIOSK_HOME="$(getent passwd "$KIOSK_USER" | cut -d: -f6)"
cat >"$KIOSK_HOME/.bash_profile" <<'EOF'
if [ -z "${WAYLAND_DISPLAY:-}" ] && [ "$(tty)" = "/dev/tty1" ]; then
    exec /usr/local/bin/embyplayer-kiosk.sh
fi
EOF
chown "$KIOSK_USER:$KIOSK_USER" "$KIOSK_HOME/.bash_profile"

systemctl enable NetworkManager.service >/dev/null 2>&1 || true
systemctl enable bluetooth.service >/dev/null 2>&1 || true
if [ "$INSTALL_CEC" = "1" ] && { [ -e /dev/cec0 ] || [ "$FORCE_ENABLE_CEC" = "1" ]; }; then
    systemctl enable embyplayer-cec.service >/dev/null 2>&1 || true
elif [ "$INSTALL_CEC" = "1" ]; then
    echo "Poznámka: /dev/cec0 nenalezen – služba embyplayer-cec.service je připravená, ale není automaticky spuštěná."
fi

loginctl enable-linger "$KIOSK_USER" >/dev/null 2>&1 || true

echo "=== 7/7 Boot konfigurace (pouze Raspberry Pi) ==="
if [ "$TOUCH_CONFIG_TXT" = "auto" ]; then
    TOUCH_CONFIG_TXT="$IS_RPI"
fi
if [ "$TOUCH_CONFIG_TXT" = "1" ]; then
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
else
    echo "Přeskakuji config.txt (nejde o Raspberry Pi nebo bylo zadáno --no-config-txt)."
fi

echo ""
echo "=== Hotovo! ==="
if [ "$IS_ARMBIAN" = "1" ]; then
    echo "Armbian detekován ($BOARD_MODEL)."
    echo "Tip pro Amlogic/Allwinner: v /etc/environment nebo mpv.conf lze vyzkoušet HW dekódování:"
    echo "  hwdec=v4l2m2m-copy   (nebo hwdec=auto-safe)"
fi
if [ "$LOW_RAM_ACTIVE" = "1" ]; then
    echo "Low-RAM režim aktivní (JVM heap limit + zram swap + MALLOC_ARENA_MAX=2)."
    echo "Doporučeno pro RPi 2 v1.2 / RPi 3 / Zero 2 W / 1GB desky (1080p H.264)."
fi
echo "Po restartu se EmbyPlayer spustí automaticky přes cage (Wayland)."
