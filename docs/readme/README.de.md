<p align="center">
  <img src="../screenshots/home.png" alt="SferaPlay — Startbildschirm" width="100%" />
</p>

<p align="center">
  <a href="../../README.md">English</a> |
  <a href="README.cs.md">Čeština</a> |
  <a href="README.sk.md">Slovenčina</a> |
  <strong>Deutsch</strong> |
  <a href="README.pl.md">Polski</a> |
  <a href="README.es.md">Español</a> |
  <a href="README.fr.md">Français</a> |
  <a href="README.uk.md">Українська</a> |
  <a href="README.ru.md">Русский</a>
</p>

<p align="center">
  <img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin_Multiplatform-2.5.0-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Compose Multiplatform" src="https://img.shields.io/badge/Compose_Multiplatform-1.13.0-12B5E5?logo=jetpackcompose&logoColor=white" />
  <img alt="Android" src="https://img.shields.io/badge/Android-API_30%2B_(Compile_37.1)-3DDC84?logo=android&logoColor=white" />
  <img alt="Desktop" src="https://img.shields.io/badge/Desktop-Windows_%7C_Linux_%7C_macOS-0B85C4" />
  <img alt="Raspberry Pi Kiosk" src="https://img.shields.io/badge/Raspberry_Pi-Kiosk_arm64-C51A4A?logo=raspberrypi&logoColor=white" />
  <img alt="JDK 17" src="https://img.shields.io/badge/JDK-17-orange" />
  <img alt="Sprachen" src="https://img.shields.io/badge/Sprachen-9-2EA44F" />
  <a href="../../LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/License-GPLv3-blue.svg" /></a>
</p>

Ein schneller, moderner Multiplattform-Client für **Emby Server** und **Jellyfin Server**. Gemeinsame UI und Logik in **Kotlin Multiplatform + Compose Multiplatform** betreiben **Android (Smartphone, Tablet, Android TV, Android Auto Audio)**, **Desktop (Windows, Linux, macOS)** und einen schlüsselfertigen **Raspberry Pi / Linux-Kiosk** aus einer einzigen Codebasis.

---

## Inhalt

- [Screenshots](#screenshots)
- [Hauptfunktionen](#hauptfunktionen)
- [Sprachen & Bildschirmtastatur](#sprachen--bildschirmtastatur)
- [Plattformen & Wiedergabe-Engines](#plattformen--wiedergabe-engines)
- [Integrierter YouTube-Player](#integrierter-youtube-player)
- [In-App Self-Updater](#in-app-self-updater)
- [Raspberry Pi / Linux Kiosk-Modus](#raspberry-pi--linux-kiosk-modus)
- [Cloudflare WAF Anleitung (Fernzugriff mit Token)](#cloudflare-waf-anleitung-fernzugriff-mit-token)
- [Konfigurationsübertragung (`SFERACFG:` & QR-Code)](#konfigurationsübertragung-sferacfg--qr-code)
- [Server-Admin & Systemsteuerung](#server-admin--systemsteuerung)
- [Steuerung & Tastenkürzel](#steuerung--tastenkürzel)
- [Kompilieren & Starten](#kompilieren--starten)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Daten- & Cache-Pfade](#daten---cache-pfade)
- [Projektarchitektur](#projektarchitektur)
- [FAQ & Fehlerbehebung](#faq--fehlerbehebung)

---

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="../screenshots/detail.png" alt="Detailansicht" width="100%" /><br /><sub><b>Detailansicht</b> — 4K-HDR-Badges, Audio-/Untertitelspuren & Kapitel</sub></td>
    <td width="50%"><img src="../screenshots/player.png" alt="Player OSD" width="100%" /><br /><sub><b>Player OSD</b> — Direct Play, Passthrough & Zeitleistensteuerung</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="../screenshots/settings.png" alt="Einstellungen" width="100%" /><br /><sub><b>Einstellungen</b> — Untertitel, 9 Sprachen & Wiedergabeoptionen</sub></td>
    <td width="50%"><img src="../screenshots/login.png" alt="Anmeldung" width="100%" /><br /><sub><b>Anmeldung</b> — LAN-Suche, Cloudflare-URL & Sprachauswahl</sub></td>
  </tr>
</table>

---

## Hauptfunktionen

- **Adaptives UI für TV, Touch und Maus** — flüssige D-Pad-Navigation auf Android TV, Touch-Steuerung (inkl. Wisch-Scrollen) auf Smartphones, Tablets und Kiosk-Displays sowie Desktop-Mausunterstützung (`Shift` + Mausrad, dezente `‹`/`›`-Pfeile).
- **Direct Play, Direct Stream & Transcoding** — konfigurierbares Bitratenlimit, maximale Direct-Play-Auflösung (4K / 1080p / 720p / 480p), bevorzugtes HEVC-Transcoding und automatische TV-Auflösungs-/Bildwiederholraten-Umschaltung.
- **Audio Passthrough** — AC-3, E-AC-3, TrueHD, DTS und DTS-HD Bitstream mit optionalem Mehrkanal-PCM-Fallback sowie Audio-/Untertitel-Versatz.
- **Serien-Komfort & „Noch dabei?“-Schutz** — automatische nächste Folge **auch über Staffelgrenzen** (`S01E10 → S02E01`) und optionale **„Noch dabei?“**-Abfrage (Standard: 3, einstellbar `Aus` / `2`–`6`) mit 60-s-Countdown.
- **Offline-Downloads mit Benachrichtigungen** — direkt aus Details und Kontextmenü, sichtbar in der App und im Betriebssystem.
- **Cloudflare WAF + LAN-Failover** — prüft zuerst die lokale LAN-Adresse (2 s) und wechselt unterwegs automatisch auf die Remote-URL mit `X-SferaPlay-Token`.
- **Sprachsuche & KI-Assistent** — Android-Spracherkennung mobil/TV, offline **Vosk** auf dem Desktop. Optionaler KI-Assistent für **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (lokal)** und eigene OpenAI-kompatible APIs.
- **Android TV Launcher, Digital Assistant & belegbare Tasten** — `HOME`-Alias (`cz.sferaplay/.HomeLauncherAlias`), App-Drawer, `SferaVoiceInteractionService` (`ACTION_ASSIST` für die Mikrofontaste) und frei belegbare Fernbedienungstasten (inkl. G10 `TV`, Lerntaste & globale Barrierefreiheits-Steuerung).
- **Wetter & GeoIP** — Open-Meteo-Wetteransicht mit Stadtsuche, °C/°F sowie Uhr/Datum/Wetter-Overlays oben, im Bildschirmschoner und im Player.
- **Extras** — MediaSegments (Intro/Abspann überspringen), Live-Vorschau auf der Zeitleiste, Wiedergabegeschwindigkeit, Sleep Timer, lokale & externe Trailer, Playlists, Untertitel-Download & Styling, Kindersicherung (PIN), Disk-Cache und rahmenloser Windows-Vollbildmodus.

---

## Sprachen & Bildschirmtastatur

SferaPlay bietet **9 integrierte Sprachen** plus automatische Systemerkennung (`AUTO`, Fallback Englisch) mit **sofortigem Live-Wechsel ohne Neustart**:

`AUTO` · `EN` (English) · `CS` (Čeština) · `SK` (Slovenčina) · `DE` (Deutsch) · `PL` (Polski) · `ES` (Español) · `FR` (Français) · `UK` (Українська) · `RU` (Русский)

- Sprachauswahl über das kompakte Dropdown auf dem **Login-Bildschirm** oder in den **Einstellungen**.
- **Bildschirmtastatur (`OnScreenKeyboard`)** mit Kyrillisch (`UK`, `RU`), erweiterten lateinischen Sonderzeichen (`ä ö ü ß ...`) und **3 Modi**: `AUTO` (3-s-Hotplug-Erkennung für USB/BT-Tastaturen unter Linux/RPi), `ALWAYS`, `NEVER`.

---

## Plattformen & Wiedergabe-Engines

| Plattform | Video-/Audio-Engine | Hinweise |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad-Fokus, Auflösung/Hz-Umschaltung, Audio Passthrough |
| **Android Smartphone / Tablet** | Media3 / ExoPlayer + `nextlib-media3ext` | Touch-UI, PiP, `POST_NOTIFICATIONS` |
| **Android Auto** | `SferaMediaLibraryService` (Media3) | **Nur Audio** (Musik, Hörbücher, Podcasts) |
| **Windows / Linux / macOS** | Integriertes **libmpv** (`MediaMP`) + `libVLC`/`mpv`-Fallback | D3D11VA / VideoToolbox / VAAPI, native Cloudflare-Header, rahmenloser Windows-Vollbildmodus |
| **Raspberry Pi / Linux Kiosk** | Integriertes **libmpv** (`MediaMP`) arm64/x64 | Kiosk-Launcher, HDMI-CEC, Touch-Scroll, Offline-Ersteinrichtung, OTA-Updates |

---

## Integrierter YouTube-Player

YouTube-Wiedergabe auf Basis von **NewPipeExtractor**: Trends, Suche, Kanäle, Playlists, Abonnements, Verlauf, **SponsorBlock**, **Shorts ausblenden** und **Google OAuth 2.0 Device Flow / QR-Login**.

---

## In-App Self-Updater

Updates direkt in der App mit **SHA-256-Prüfsumme** und verständlichen Fehlermeldungen:
- **Windows:** `.msi`
- **Linux Desktop:** `.deb` via `pkexec`
- **Raspberry Pi Kiosk:** `.tar.gz` via [`rpi/sferaplay-update.sh`](../../rpi/sferaplay-update.sh)
- **Android:** `.apk` über den System-Installer

---

## Raspberry Pi / Linux Kiosk-Modus

Skripte unter [`rpi/`](../../rpi/):
- [`rpi/build-image.sh`](../../rpi/build-image.sh) und [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml) — Raspberry Pi OS Lite (arm64) Kiosk-Image.
- [`rpi/install-on-linux.sh`](../../rpi/install-on-linux.sh) und [`rpi/install-on-rpi.sh`](../../rpi/install-on-rpi.sh) — Installation auf bestehendem Linux.
- [`rpi/sferaplay-kiosk.sh`](../../rpi/sferaplay-kiosk.sh) & [`rpi/sferaplay-cec.py`](../../rpi/sferaplay-cec.py) — Kiosk-Start und HDMI-CEC.
- [`rpi/sferaplay.conf.example`](../../rpi/sferaplay.conf.example) → `/boot/firmware/sferaplay.conf` (wird von [`rpi/sferaplay-firstboot.sh`](../../rpi/sferaplay-firstboot.sh) angewendet und passwortfrei nach `sferaplay.conf.applied` verschoben).
- WLAN-Einrichtung vor dem Login, Touch-Scroll, [`rpi/sudoers-sferaplay`](../../rpi/sudoers-sferaplay) und [`rpi/50-sferaplay-nm.rules`](../../rpi/50-sferaplay-nm.rules). Details in [`rpi/README.md`](../../rpi/README.md).

---

## Cloudflare WAF Anleitung (Fernzugriff mit Token)

<p align="center">
  <img src="../architecture-cf.svg" alt="LAN → Cloudflare WAF → Emby Server" width="100%" />
</p>

1. **Cloudflare Tunnel (`cloudflared`)** einrichten: `emby.domain.de` → `HTTP` → `192.168.1.50:8096`.
2. In SferaPlay Remote-URL und Header `X-SferaPlay-Token` eintragen, **Generieren** und **CF WAF-Regel kopieren**.
3. Im **Cloudflare Dashboard → Security → WAF → Custom rules** eine **Block**-Regel erstellen:

   ```text
   (http.host eq "emby.domain.de") and not any(http.request.headers["x-sferaplay-token"][*] eq "<DEIN_TOKEN>")
   ```

4. SferaPlay prüft zuerst das lokale LAN (2 s) und schaltet unterwegs automatisch auf Cloudflare um.

---

## Konfigurationsübertragung (`SFERACFG:` & QR-Code)

Unter **Einstellungen → Verbundener Emby-Server & Fernzugriff** den **QR-Code scannen** oder den Textcode **`SFERACFG:`** kopieren und auf dem zweiten Gerät importieren. *Wie ein Passwort behandeln.*

---

## Server-Admin & Systemsteuerung

- **Emby Server-Admin:** Serverstatus, aktive Sitzungen, geplante Aufgaben, Bibliotheken, Benutzer und Logs.
- **Systemsteuerung (Linux / RPi):** Display, WLAN, Audio, Bluetooth, HDMI-CEC, SSH, Zeitzone, Energie/Ruhezustand und Backup/Restore.

---

## Steuerung & Tastenkürzel

| Taste | Global | Während der Wiedergabe |
| --- | --- | --- |
| `↑` `↓` `←` `→` | Navigation | `←` -10 s / `→` +30 s / `↑↓` Kapitel |
| `Enter` / `OK` | Bestätigen | OSD anzeigen |
| `Leertaste` | Play / Pause *(Desktop)* | Play / Pause |
| `Esc` / `Backspace` | Zurück | Wiedergabe stoppen |
| `F2` / `Search` | Sprachsuche | — |
| `F11` / `Alt+Enter` | Vollbild *(Desktop)* | Vollbild *(Desktop)* |

---

## Kompilieren & Starten

Voraussetzungen: **JDK 17** und **Android SDK `android-37.1`**.

```bash
git clone https://github.com/Veisen/SferaPlay.git
cd SferaPlay

./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk

./gradlew :desktopApp:run
./gradlew :desktopApp:packageMsi           # Windows
./gradlew :desktopApp:packageDeb           # Linux
./gradlew :desktopApp:createDistributable  # macOS
./gradlew :shared:desktopTest
```

Für lokale Release-Signaturen eine `keystore.properties` im Projektroot anlegen (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`, in `.gitignore`).

---

## CI/CD (GitHub Actions)

- [`.github/workflows/build.yml`](../../.github/workflows/build.yml): Android APK, Windows `.msi`, Linux `.deb` + Tests, macOS `.dmg` und GitHub Release bei `v*`-Tags.
- [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml): `SferaPlay-RPi-arm64.tar.gz` + `.img.xz` auf `ubuntu-24.04-arm`.
- Android-Signing-Secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

---

## Daten- & Cache-Pfade

| Datentyp | Android | Desktop / Raspberry Pi |
| --- | --- | --- |
| **Offline-Downloads** | `Android/data/cz.sferaplay/files/Download/SferaPlay/` | `~/Downloads/SferaPlay/` |
| **Bibliotheks-Cache** | `<app cache>/sferaplay_cache/` | `~/.sferaplay/cache/` |
| **Index** | `downloads.json` | `downloads.json` |

---

## Projektarchitektur

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS · RPi Kiosk)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Screens, OSD, OSK, Dialoge, QR"]
    Shared --> I18N["i18n/ — AppLanguage & 9 AppStrings"]
    Shared --> State["state/ — SferaAppViewModel"]
    Shared --> Emby["emby/ — API-Client, DeviceProfile, LAN-Failover"]
    Shared --> Voice["voice/ — Sprachbefehle & KI-Assistent"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + libVLC/mpv-Fallback · Vosk · LinuxSystemControls"]
```

Wichtige Bibliotheken: **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`, **Ktor** `3.6.2`, **Coil 3** `3.3.0`, **Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **MediaMP** `0.6.0`, **vlcj** `4.12.1`, **Vosk** `0.3.45`, **ZXing** `3.6.0`, **NewPipeExtractor** `0.27.2`.

---

## FAQ & Fehlerbehebung

- **Skiko-Redrawer-Fehler auf älterer Windows-GPU:** Mit `-Dskiko.renderApi=OPENGL` starten.
- **`libVLC`-Fallback findet VLC nicht:** 64-Bit-VLC von `videolan.org` installieren oder Pfad in den **Einstellungen** setzen.
- **Updater meldet HTTP 404:** Das GitHub-Repository muss öffentlich sein und ein passendes Release mit `.sha256`-Dateien enthalten.
- **Keine Download-Benachrichtigungen unter Android:** `POST_NOTIFICATIONS` in den Systemeinstellungen aktivieren.
- **Android Auto zeigt nur Audio:** Sicherheitsbeschränkung für den Straßenverkehr.
- **Signaturfehler beim APK-Upgrade:** Einmalig den alten Debug-Build deinstallieren, bevor der signierte Release-Build installiert wird.

---

## Lizenz

Copyright © 2026 **Zdeněk Klabačka (Veisen)** — lizenziert unter der **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**, siehe [LICENSE](../../LICENSE).
