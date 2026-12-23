#!/usr/bin/env bash
set -euo pipefail

# EmbyPlayer First-Boot offline konfigurátor.
# Čte volitelný soubor embyplayer.conf z boot oddílu SD karty (/boot/firmware/ nebo /boot/)
# a bezpečně aplikuje Wi-Fi, časové pásmo, SSH, HDMI-CEC a výchozí Emby údaje
# ještě před spuštěním uživatelského rozhraní (nepotřebuje klávesnici ani síť).

CONF_PATH=""
if [ -f /boot/firmware/embyplayer.conf ]; then
    CONF_PATH="/boot/firmware/embyplayer.conf"
elif [ -f /boot/embyplayer.conf ]; then
    CONF_PATH="/boot/embyplayer.conf"
else
    exit 0
fi

BOOT_DIR="$(dirname "$CONF_PATH")"
WIFI_COUNTRY=""
WIFI_SSID=""
WIFI_PASSWORD=""
TIMEZONE=""
ENABLE_SSH=""
ENABLE_CEC=""
EMBY_SERVER=""
EMBY_USER=""
EMBY_PASSWORD=""

# Bezpečný parser KEY=VALUE (neprovádí `source` jako shell kód)
while IFS= read -r raw_line || [ -n "$raw_line" ]; do
    line="${raw_line%$'\r'}"
    case "$line" in
        ""|\#*) continue ;;
    esac
    key="${line%%=*}"
    val="${line#*=}"
    if [ "$key" = "$line" ]; then
        continue
    fi
    # Oříznout okolní mezery u klíče
    key="$(printf '%s' "$key" | sed 's/^[[:space:]]*//;s/[[:space:]]*$//')"
    # Oříznout případné jednoduché/dvojité uvozovky kolem hodnoty
    if [[ "$val" == \"*\" && "$val" == *\" ]]; then
        val="${val:1:${#val}-2}"
    elif [[ "$val" == \'*\' && "$val" == *\' ]]; then
        val="${val:1:${#val}-2}"
    fi
    case "$key" in
        WIFI_COUNTRY) WIFI_COUNTRY="$val" ;;
        WIFI_SSID) WIFI_SSID="$val" ;;
        WIFI_PASSWORD) WIFI_PASSWORD="$val" ;;
        TIMEZONE) TIMEZONE="$val" ;;
        ENABLE_SSH) ENABLE_SSH="$val" ;;
        ENABLE_CEC) ENABLE_CEC="$val" ;;
        EMBY_SERVER) EMBY_SERVER="$val" ;;
        EMBY_USER) EMBY_USER="$val" ;;
        EMBY_PASSWORD) EMBY_PASSWORD="$val" ;;
    esac
done <"$CONF_PATH"

echo "[embyplayer-firstboot] Aplikuji nastavení z $CONF_PATH"

# 1. Wi-Fi země (regulatory domain)
if [ -n "$WIFI_COUNTRY" ]; then
    if command -v raspi-config >/dev/null 2>&1; then
        raspi-config nonint do_wifi_country "$WIFI_COUNTRY" || true
    fi
    if command -v iw >/dev/null 2>&1; then
        iw reg set "$WIFI_COUNTRY" || true
    fi
fi

# 2. Wi-Fi připojení (NetworkManager prioritně, fallback wpa_supplicant)
if [ -n "$WIFI_SSID" ]; then
    if [ -d /etc/NetworkManager/system-connections ]; then
        NM_FILE="/etc/NetworkManager/system-connections/embyplayer-wifi.nmconnection"
        CONN_UUID="$(cat /proc/sys/kernel/random/uuid 2>/dev/null || echo '7a8a3d72-4a2b-4d4a-9b81-2e5e6c8a1f01')"
        {
            echo "[connection]"
            echo "id=EmbyPlayer-WiFi"
            echo "uuid=$CONN_UUID"
            echo "type=wifi"
            echo "autoconnect=true"
            echo ""
            echo "[wifi]"
            echo "mode=infrastructure"
            echo "ssid=$WIFI_SSID"
            echo ""
            if [ -n "$WIFI_PASSWORD" ]; then
                echo "[wifi-security]"
                echo "key-mgmt=wpa-psk"
                echo "psk=$WIFI_PASSWORD"
                echo ""
            fi
            echo "[ipv4]"
            echo "method=auto"
            echo ""
            echo "[ipv6]"
            echo "method=auto"
        } >"$NM_FILE"
        chmod 0600 "$NM_FILE"
        if command -v nmcli >/dev/null 2>&1; then
            nmcli connection reload >/dev/null 2>&1 || true
            nmcli connection up "EmbyPlayer-WiFi" >/dev/null 2>&1 || true
        fi
    elif [ -d /etc/wpa_supplicant ]; then
        WPA_FILE="/etc/wpa_supplicant/wpa_supplicant.conf"
        {
            echo "ctrl_interface=DIR=/var/run/wpa_supplicant GROUP=netdev"
            echo "update_config=1"
            if [ -n "$WIFI_COUNTRY" ]; then
                echo "country=$WIFI_COUNTRY"
            fi
            echo ""
            echo "network={"
            echo "    ssid=\"$WIFI_SSID\""
            if [ -n "$WIFI_PASSWORD" ]; then
                echo "    psk=\"$WIFI_PASSWORD\""
            else
                echo "    key_mgmt=NONE"
            fi
            echo "}"
        } >"$WPA_FILE"
        chmod 0600 "$WPA_FILE"
        systemctl restart wpa_supplicant.service >/dev/null 2>&1 || true
    fi
fi

# 3. Časové pásmo
if [ -n "$TIMEZONE" ] && command -v timedatectl >/dev/null 2>&1; then
    timedatectl set-timezone "$TIMEZONE" || true
fi

# 4. SSH
if [ "$ENABLE_SSH" = "1" ]; then
    systemctl enable --now ssh.service >/dev/null 2>&1 || systemctl enable --now sshd.service >/dev/null 2>&1 || true
elif [ "$ENABLE_SSH" = "0" ]; then
    systemctl disable --now ssh.service >/dev/null 2>&1 || systemctl disable --now sshd.service >/dev/null 2>&1 || true
fi

# 5. HDMI-CEC
if [ "$ENABLE_CEC" = "1" ]; then
    systemctl enable --now embyplayer-cec.service >/dev/null 2>&1 || true
elif [ "$ENABLE_CEC" = "0" ]; then
    systemctl disable --now embyplayer-cec.service >/dev/null 2>&1 || true
fi

# 6. Výchozí Emby server a přihlašovací údaje (chráněné 0640 root:emby)
if [ -n "$EMBY_SERVER" ] || [ -n "$EMBY_USER" ] || [ -n "$EMBY_PASSWORD" ]; then
    mkdir -p /etc/embyplayer
    DEFAULTS_FILE="/etc/embyplayer/defaults.conf"
    {
        echo "EMBY_SERVER=$EMBY_SERVER"
        echo "EMBY_USER=$EMBY_USER"
        echo "EMBY_PASSWORD=$EMBY_PASSWORD"
    } >"$DEFAULTS_FILE"
    KIOSK_USER="${1:-emby}"
    if getent passwd "$KIOSK_USER" >/dev/null 2>&1; then
        chown "root:$KIOSK_USER" "$DEFAULTS_FILE"
        chmod 0640 "$DEFAULTS_FILE"
    else
        chmod 0600 "$DEFAULTS_FILE"
    fi
fi

# Odstranit původní soubor s hesly a zanechat pouze bezheslovou značku
printf '# Aplikováno: %s\n# Všechna nastavení lze měnit přímo v aplikaci EmbyPlayer.\n' "$(date -Is)" >"$BOOT_DIR/embyplayer.conf.applied"
rm -f "$CONF_PATH"
echo "[embyplayer-firstboot] Hotovo."
