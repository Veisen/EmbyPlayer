# EmbyPlayer Lite (32-bit RPi 1 / Zero / RPi 2 v1.1)

Na **32bitových Raspberry Pi (`armhf` / `armv6` / `armv7`)** nelze spustit hlavní Compose Desktop aplikaci, protože JVM/Skiko neposkytuje `linux-arm32` nativní binárky a 512 MB RAM na RPi 1/Zero je příliš málo.

Tato složka obsahuje proto **lehkou funkční kostru mini-klienta** [emby_lite.py](emby_lite.py):
- **Nulové externí Python závislosti** (jen stdlib + `mpv`).
- **Bez X11, bez Waylandu, bez JVM** — běží přímo na `tty1` v `curses` a přehrává přes `mpv --vo=drm --fs`.
- Spotřeba RAM: **~25–40 MB** (pohodlně běží i na RPi 1 / Zero s 512 MB RAM).
- Umí: přihlášení **bez klávesnice** (vestavěná obrazovková klávesnice pro šipky/HDMI-CEC + mini webové nastavení z mobilu na portu `8080`), *Rozkoukané*, *Nedávno přidané*, procházení knihoven/seriálů/sezón/epizod, pokračování od rozkoukané pozice a hlášení stavu zpět na Emby server.
- Podporuje ovládání TV ovladačem přes sdílený [../rpi/embyplayer-cec.py](../rpi/embyplayer-cec.py).

## Instalace na Raspberry Pi OS Lite (32-bit)

```bash
sudo bash rpi-legacy/install-legacy.sh
sudo reboot
```

Po restartu se RPi samo přihlásí na `tty1` a spustí `emby-lite` — bez potřeby klávesnice u Linuxového promptu.

### Konfigurace bez sítě i bez klávesnice
1. **Před prvním startem (offline na SD kartě):** zkopíruj `/boot/firmware/embyplayer.conf.example` jako `embyplayer.conf` a vyplň `WIFI_COUNTRY`, `WIFI_SSID`, `WIFI_PASSWORD`, volitelně `TIMEZONE`, `ENABLE_SSH`, `ENABLE_CEC` a `EMBY_SERVER` / `EMBY_USER` / `EMBY_PASSWORD`. Služba `embyplayer-firstboot.service` vše aplikuje do Linuxu ještě před spuštěním aplikace.
2. **Kdykoli v aplikaci (šipky + Enter / CEC ovladač):** v přihlašovacím i hlavním menu je položka **„Systém a nastavení“** (Wi-Fi zapnutí/vypnutí, sken, připojení s obrazovkovou klávesnicí, časové pásmo, HDMI-CEC, SSH, restart/vypnutí, odhlášení).
3. **Volitelně přes mobil (`:8080`):** pokud už má RPi aktivní síť, lze údaje zadat i z prohlížeče (`http://<ip-rpi>:8080` nebo `emby-lite --web-setup`).
4. **Klasicky přes SSH:** `emby-lite --cli-login`.

> **Poznámka k videu:** RPi 1 / Zero / RPi 2 mají HW dekodér jen pro **1080p H.264** (bez HEVC/H.265). Pro plynulý chod u HEVC souborů je potřeba nastavit transkódování na Emby serveru.

Pro novější 64bitové desky (**RPi 2 v1.2, RPi 3, Zero 2 W, RPi 4, RPi 5, Orange Pi / Armbian ARM64**) použij raději plný EmbyPlayer kiosk přes [../rpi/README.md](../rpi/README.md).
