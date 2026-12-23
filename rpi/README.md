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

## Varianta B: Instalace na běžící Raspberry Pi OS Lite (64-bit)

```bash
# 1. Na RPi (nebo ARM64 stroji) sestav distributable:
./gradlew :desktopApp:createDistributable

# 2. Spusť idempotentní instalátor:
sudo bash rpi/install-on-rpi.sh desktopApp/build/compose/binaries/main/app/EmbyPlayer
sudo reboot
```

## Nouzové / servisní SSH

Pokud obraz nespustí síť nebo potřebuješ servis:
- SSH lze kdykoli zapnout/vypnout v *Nastavení → Systém → CEC a SSH*.
- Při prvním flashování lze do `/boot/firmware/` přidat prázdný soubor `ssh` nebo nakonfigurovat Wi-Fi/SSH přes Raspberry Pi Imager.
- Uživatel kiosku je `emby` (s omezeným `sudoers` profilem [sudoers-embyplayer](sudoers-embyplayer) a polkit pravidlem [50-embyplayer-nm.rules](50-embyplayer-nm.rules)).

## HDMI-CEC mapování

Služba `embyplayer-cec.service` spouští [embyplayer-cec.py](embyplayer-cec.py) a mapuje tlačítka TV ovladače na standardní klávesy:
- Šipky, OK (`Enter`), Zpět/Exit (`Esc`), Menu/Info (`Info`)
- Play/Pause (`KEY_PLAYPAUSE`), Stop, Rewind, Fast Forward, Next/Prev
- Hlasitost +/-, Mute, barevná tlačítka a titulky

## Poznámka k `buildroot/`

Pro experimentální, extrémně ořezaný Buildroot `BR2_EXTERNAL` obraz viz [../buildroot/README.md](../buildroot/README.md).
