# EmbyPlayer pro Raspberry Pi (kiosk obraz)

Tato složka obsahuje vše potřebné pro provoz **EmbyPlayer** jako jednoúčelového kiosk přehrávače na **Raspberry Pi 4 a 5** (i obecném Debian/Linux ARM64) nad **Raspberry Pi OS Lite (64-bit)** bez desktopového prostředí:

- **Wayland kiosk:** `cage` (minimální fullscreen kompozitor, bez X11/LXDE/GNOME).
- **Ovládání přímo v EmbyPlayer UI** (*Nastavení → Systém (Raspberry Pi / Linux)*):
  - **Displej:** rozlišení & Hz přes `wlr-randr` (Wayland) / `xrandr` (X11) + **15s pojistka** proti nefunkčnímu režimu (automatický návrat).
  - **Síť & Wi-Fi:** sken, síla signálu, heslo, odpojení a zapomenutí přes `nmcli` (`NetworkManager`).
  - **Zvuk:** výběr výstupu a systémová hlasitost přes `wpctl` (`PipeWire`/`WirePlumber`) nebo `pactl`.
  - **Bluetooth:** zapnutí/vypnutí, sken, párování, odpojení a odebrání přes `bluetoothctl`.
  - **HDMI-CEC:** přepínač služby `embyplayer-cec.service` (`cec-client` → `/dev/uinput`).
  - **SSH:** přepínač služby `ssh`/`sshd` pro servis.
  - **Systém & napájení:** model RPi, hostname, IP, teplota CPU, varování `vcgencmd get_throttled` (podpětí/přehřátí), RAM, místo na disku, časové pásmo, restart a vypnutí.
- **Video:** na `aarch64` se automaticky vynechává `mediamp-mpv-runtime-linux-x64` a používá se systémový `mpv`/`libmpv2` (nebo `vlc` fallback), aby fungovala HW akcelerace Raspberry Pi OS.

## Varianta A: Hotový `.img.xz` obraz přes GitHub Actions (nejjednodušší)

1. V repozitáři na GitHubu otevři **Actions → Build Raspberry Pi Kiosk Image → Run workflow**.
2. Stáhni artefakt **`EmbyPlayer-RPi-arm64.img.xz`**.
3. Nahraj obraz na microSD kartu pomocí **Raspberry Pi Imager** (*Použít vlastní obraz*).
   - Doporučujeme v Imageru rovnou předvyplnit uživatelský účet a volitelně SSH (nebo SSH zapneš později z EmbyPlayer UI).

## Varianta B: Instalace na běžící Raspberry Pi OS Lite, Armbian nebo Debian/Ubuntu

Univerzální instalátor [install-on-linux.sh](install-on-linux.sh) (na který odkazuje i [install-on-rpi.sh](install-on-rpi.sh)) automaticky detekuje **Raspberry Pi**, **Armbian (Amlogic / Allwinner / Rockchip)** i **x86_64 HTPC**, architekturu a velikost RAM:

```bash
# 1. Na cílové architektuře sestav distributable:
./gradlew :desktopApp:createDistributable

# 2. Spusť univerzální instalátor:
sudo bash rpi/install-on-linux.sh desktopApp/build/compose/binaries/main/app/EmbyPlayer
sudo reboot
```

- **Low-RAM režim** se zapíná automaticky při **RAM ≤ 1600 MB** (RPi 2 v1.2, RPi 3, Zero 2 W, 1 GB Armbian desky): přidá `zram-tools` swap, `MALLOC_ARENA_MAX=2` a omezí JVM heap (`-Xmx224m` pro ≤ 700 MB RAM, `-Xmx384m` pro ≤ 1600 MB RAM). Lze vynutit přepínačem `--low-ram` / `--no-low-ram` nebo upravit v `/etc/default/embyplayer`.
- Na **Armbianu** a **x86_64** se přeskakuje úprava `/boot/firmware/config.txt`. Volitelné přepínače: `--no-cec`, `--no-config-txt`, `--user=emby`.
- **Starší 32bitové RPi 1 / Zero / RPi 2 v1.1:** viz lehký terminálový mini-klient v [../rpi-legacy/README.md](../rpi-legacy/README.md).

## Offline přednastavení na SD kartě (bez klávesnice a bez sítě)

Pokud RPi startuje poprvé bez klávesnice a bez LAN kabelu:
1. Na SD kartě (boot oddíl → `/boot/firmware/`) zkopíruj **`embyplayer.conf.example`** jako **`embyplayer.conf`** (vzor: [embyplayer.conf.example](embyplayer.conf.example)).
2. Vyplň `WIFI_COUNTRY`, `WIFI_SSID`, `WIFI_PASSWORD`, volitelně `TIMEZONE`, `ENABLE_SSH`, `ENABLE_CEC` a údaje `EMBY_SERVER`/`EMBY_USER`/`EMBY_PASSWORD`.
3. Při prvním startu je automaticky aplikuje služba `embyplayer-firstboot.service` ([embyplayer-firstboot.sh](embyplayer-firstboot.sh)) do Linuxu ještě před spuštěním aplikace a nahradí soubor značkou `embyplayer.conf.applied` (bez hesel).
4. Všechno lze pak kdykoli měnit přímo v *Nastavení → Systém (RPi / Linux)* — bez fyzické klávesnice (automaticky se otevírá obrazovková klávesnice).

## Nouzové / servisní SSH

Pokud obraz nespustí síť nebo potřebuješ servis:
- SSH lze kdykoli zapnout/vypnout v *Nastavení → Systém → CEC a SSH* nebo přes `ENABLE_SSH=1` v `embyplayer.conf`.
- Při prvním flashování lze do `/boot/firmware/` přidat prázdný soubor `ssh` nebo nakonfigurovat Wi-Fi/SSH přes Raspberry Pi Imager.
- Uživatel kiosku je `emby` (s omezeným `sudoers` profilem [sudoers-embyplayer](sudoers-embyplayer) a polkit pravidlem [50-embyplayer-nm.rules](50-embyplayer-nm.rules)).

## HDMI-CEC mapování

Služba `embyplayer-cec.service` spouští [embyplayer-cec.py](embyplayer-cec.py) a mapuje tlačítka TV ovladače na standardní klávesy:
- Šipky, OK (`Enter`), Zpět/Exit (`Esc`), Menu/Info (`Info`)
- Play/Pause (`KEY_PLAYPAUSE`), Stop, Rewind, Fast Forward, Next/Prev
- Hlasitost +/-, Mute, barevná tlačítka a titulky

## Poznámka k `buildroot/`

Pro experimentální, extrémně ořezaný Buildroot `BR2_EXTERNAL` obraz viz [../buildroot/README.md](../buildroot/README.md).
