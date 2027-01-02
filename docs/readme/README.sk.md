<p align="center">
  <img src="../screenshots/home.png" alt="SferaPlay — Domovská obrazovka" width="100%" />
</p>

<p align="center">
  <a href="../../README.md">English</a> |
  <a href="README.cs.md">Čeština</a> |
  <strong>Slovenčina</strong> |
  <a href="README.de.md">Deutsch</a> |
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
  <img alt="Jazyky" src="https://img.shields.io/badge/Jazyky-9-2EA44F" />
  <a href="../../LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/License-GPLv3-blue.svg" /></a>
</p>

Rýchly, moderný multiplatformový klient pre **Emby Server** a **Jellyfin Server**. Zdieľané UI a logika v **Kotlin Multiplatform + Compose Multiplatform** poháňajú **Android (telefón, tablet, Android TV, Android Auto — audio)**, **Desktop (Windows, Linux, macOS)** aj hotový **Raspberry Pi / Linux kiosk** z jednej kódovej základne.

---

## Obsah

- [Ukážky z aplikácie](#ukážky-z-aplikácie)
- [Hlavné funkcie](#hlavné-funkcie)
- [Jazyky a obrazovková klávesnica](#jazyky-a-obrazovková-klávesnica)
- [Platformy a prehrávacie enginy](#platformy-a-prehrávacie-enginy)
- [Vstavaný YouTube prehrávač](#vstavaný-youtube-prehrávač)
- [Samoaktualizácia v aplikácii](#samoaktualizácia-v-aplikácii)
- [Raspberry Pi / Linux kiosk režim](#raspberry-pi--linux-kiosk-režim)
- [Cloudflare WAF návod (vzdialený prístup s vlastným tokenom)](#cloudflare-waf-návod-vzdialený-prístup-s-vlastným-tokenom)
- [Prenos konfigurácie (`SFERACFG:` a QR kód)](#prenos-konfigurácie-sferacfg-a-qr-kód)
- [Správa servera a systémové nastavenia](#správa-servera-a-systémové-nastavenia)
- [Ovládanie a klávesové skratky](#ovládanie-a-klávesové-skratky)
- [Kompilácia a spustenie](#kompilácia-a-spustenie)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Umiestnenie dát a cache](#umiestnenie-dát-a-cache)
- [Architektúra projektu](#architektúra-projektu)
- [Časté problémy a FAQ](#časté-problémy-a-faq)

---

## Ukážky z aplikácie

<table>
  <tr>
    <td width="50%"><img src="../screenshots/detail.png" alt="Detail titulu" width="100%" /><br /><sub><b>Detail titulu</b> — 4K HDR štítky, zvukové a titulkové stopy aj kapitoly</sub></td>
    <td width="50%"><img src="../screenshots/player.png" alt="Prehrávač OSD" width="100%" /><br /><sub><b>Prehrávač OSD</b> — Direct Play, passthrough a ovládanie časovej osi</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="../screenshots/settings.png" alt="Nastavenia" width="100%" /><br /><sub><b>Nastavenia</b> — titulky, 9 jazykov rozhrania a voľby prehrávania</sub></td>
    <td width="50%"><img src="../screenshots/login.png" alt="Prihlásenie" width="100%" /><br /><sub><b>Prihlásenie</b> — vyhľadanie v LAN, Cloudflare URL a prepínač jazyka</sub></td>
  </tr>
</table>

---

## Hlavné funkcie

- **Moderné UI pre TV, dotyk aj myš** — plynulá navigácia D-Padom na Android TV, dotykové ovládanie (vrátane posúvania ťahom) na telefónoch, tabletoch a kioskových displejoch a podpora myši na desktope (`Shift` + koliesko, nenápadné šípky `‹`/`›`).
- **Direct Play, Direct Stream aj transkódovanie** — limit bitratu a maximálne rozlíšenie Direct Play (4K / 1080p / 720p / 480p), preferovaný HEVC pri transkódovaní a automatické prepínanie rozlíšenia / obnovovacej frekvencie TV.
- **Audio Passthrough** — AC-3, E-AC-3, TrueHD, DTS a DTS-HD bitstream s voliteľným viackanálovým PCM fallbackom a doladením posunu zvuku aj titulkov.
- **Plynulé sledovanie seriálov + ochrana pred zaspávaním** — automatické prehrávanie ďalšej epizódy **aj cez koniec série** (`S01E10 → S02E01`) a voliteľná kontrola **„Stále pozeráš?“** (predvolene 3., nastaviteľné `Vypnuté` / `2.`–`6. diel`) so 60 s odpočtom.
- **Offline sťahovanie s notifikáciami** — filmy a epizódy z detailu aj kontextového menu, s priebehom v aplikácii aj v OS.
- **Cloudflare WAF + LAN failover** — najskôr skúsi domácu LAN (2 s) a mimo domu sa automaticky prepne na vzdialenú URL s hlavičkou `X-SferaPlay-Token`.
- **Hlasové vyhľadávanie a AI asistent** — systémové rozpoznávanie reči na Androide, offline **Vosk** na Desktope. AI asistent podporuje **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (lokálny)** aj vlastné OpenAI-kompatibilné API.
- **Android TV launcher, digitálny asistent a mapovateľné tlačidlá** — `HOME` alias (`cz.sferaplay/.HomeLauncherAlias`), prehľad aplikácií, `SferaVoiceInteractionService` (`ACTION_ASSIST` pre tlačidlo mikrofónu) a premapovanie tlačidiel ovládača (vrátane G10 `TV`, režim učenia a globálne zachytávanie cez Prístupnosť).
- **Počasie a GeoIP** — obrazovka Open-Meteo s vyhľadávaním miest, °C/°F a prekryvmi hodín, dátumu a počasia v hornej lište, šetriči aj prehrávači.
- **Doplnkové funkcie** — MediaSegments (preskočenie intra/titulkov), živý náhľad na časovej osi, rýchlosť prehrávania, Sleep Timer, lokálne aj vzdialené trailery, playlisty, sťahovanie a úprava titulkov, rodičovský PIN zámok, disková cache knižnice a bezrámčekový Fullscreen na Windows.

---

## Jazyky a obrazovková klávesnica

SferaPlay obsahuje **9 vstavaných jazykov** a automatickú detekciu systému (`AUTO`, fallback angličtina) s **okamžitým prepnutím bez reštartu**:

`AUTO` · `EN` (English) · `CS` (Čeština) · `SK` (Slovenčina) · `DE` (Deutsch) · `PL` (Polski) · `ES` (Español) · `FR` (Français) · `UK` (Українська) · `RU` (Русский)

- Prepínanie v kompaktnom rozbaľovacom zozname na **prihlasovacej obrazovke** alebo v **Nastaveniach**.
- **Obrazovková klávesnica (`OnScreenKeyboard`)** obsahuje cyriliku (`UK`, `RU`), rozšírenú latinku s diakritikou a **3 režimy zobrazenia**: `AUTO` (s 3 s hotplug detekciou USB/BT klávesnice na Linuxe/RPi), `ALWAYS`, `NEVER`.

---

## Platformy a prehrávacie enginy

| Platforma | Video / Audio engine | Poznámky |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad fokus, prepínanie Hz/rozlíšenia, Audio Passthrough |
| **Android telefón / tablet** | Media3 / ExoPlayer + `nextlib-media3ext` | Dotykové UI, PiP, `POST_NOTIFICATIONS` |
| **Android Auto** | `SferaMediaLibraryService` (Media3) | **Len audio** (hudba, audioknihy, podcasty) |
| **Windows / Linux / macOS** | Pribalený **libmpv** (`MediaMP`) + fallback `libVLC` / `mpv` | D3D11VA / VideoToolbox / VAAPI, natívne Cloudflare hlavičky, Fullscreen na Windows |
| **Raspberry Pi / Linux kiosk** | Pribalený **libmpv** (`MediaMP`) arm64/x64 | Kiosk spúšťač, HDMI-CEC, dotyk, offline prvý štart, OTA aktualizácie |

---

## Vstavaný YouTube prehrávač

Integrovaný YouTube klient postavený na **NewPipeExtractor**: Trendy, Vyhľadávanie, Kanály, Playlisty, Odbery, História, **SponsorBlock**, skrytie **Shorts** a prihlásenie cez **Google OAuth 2.0 Device Flow / QR**.

---

## Samoaktualizácia v aplikácii

Kontrola a inštalácia aktualizácií s **overením SHA-256** a zrozumiteľnými chybovými správami:
- **Windows:** `.msi`
- **Linux Desktop:** `.deb` cez `pkexec`
- **Raspberry Pi kiosk:** `.tar.gz` cez [`rpi/sferaplay-update.sh`](../../rpi/sferaplay-update.sh)
- **Android:** `.apk` cez systémový inštalátor

---

## Raspberry Pi / Linux kiosk režim

Skripty v [`rpi/`](../../rpi/):
- [`rpi/build-image.sh`](../../rpi/build-image.sh) a workflow [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml) — stavba obrazu Raspberry Pi OS Lite (arm64).
- [`rpi/install-on-linux.sh`](../../rpi/install-on-linux.sh), [`rpi/install-on-rpi.sh`](../../rpi/install-on-rpi.sh) — inštalácia na existujúci systém.
- [`rpi/sferaplay-kiosk.sh`](../../rpi/sferaplay-kiosk.sh), [`rpi/sferaplay-cec.py`](../../rpi/sferaplay-cec.py) — kiosk a HDMI-CEC.
- [`rpi/sferaplay.conf.example`](../../rpi/sferaplay.conf.example) → `/boot/firmware/sferaplay.conf` (spracuje [`rpi/sferaplay-firstboot.sh`](../../rpi/sferaplay-firstboot.sh) a nahradí za `sferaplay.conf.applied` bez hesiel).
- Wi-Fi nastavenie pred prihlásením, dotykové posúvanie, [`rpi/sudoers-sferaplay`](../../rpi/sudoers-sferaplay) a [`rpi/50-sferaplay-nm.rules`](../../rpi/50-sferaplay-nm.rules). Viac v [`rpi/README.md`](../../rpi/README.md).

---

## Cloudflare WAF návod (vzdialený prístup s vlastným tokenom)

<p align="center">
  <img src="../architecture-cf.svg" alt="Schéma LAN → Cloudflare WAF → Emby Server" width="100%" />
</p>

1. Vytvor **Cloudflare Tunnel (`cloudflared`)** a nasmeruj `emby.domena.sk` → `HTTP` → `192.168.1.50:8096`.
2. V SferaPlayi zadaj vzdialenú URL, hlavičku `X-SferaPlay-Token`, klikni na **Vygenerovať** a **Kopírovať CF WAF pravidlo**.
3. V **Cloudflare Dashboard → Security → WAF → Custom rules** vytvor pravidlo **Block**:

   ```text
   (http.host eq "emby.domena.sk") and not any(http.request.headers["x-sferaplay-token"][*] eq "<TVOJ_VYGENEROVANY_TOKEN>")
   ```

4. Aplikácia vždy najskôr otestuje lokálnu LAN (2 s) a mimo domu použije vzdialenú URL s hlavičkou tokenu.

---

## Prenos konfigurácie (`SFERACFG:` a QR kód)

V **Nastaveniach → Pripojený Emby server a vzdialený prístup** naskenuj QR kód alebo skopíruj reťazec **`SFERACFG:`** a vlož ho na druhom zariadení. *Zaobchádzaj s ním ako s heslom.*

---

## Správa servera a systémové nastavenia

- **Správa Emby servera:** informácie o serveri, aktívne relácie, úlohy, knižnice, používatelia a logy.
- **Systémové nastavenia (Linux / RPi):** displej, Wi-Fi, zvuk, Bluetooth, HDMI-CEC, SSH, časové pásmo, napájanie a záloha / obnova.

---

## Ovládanie a klávesové skratky

| Kláves | Globálne | Počas prehrávania |
| --- | --- | --- |
| `↑` `↓` `←` `→` | Navigácia | `←` -10 s / `→` +30 s / `↑↓` kapitoly |
| `Enter` / `OK` | Potvrdiť | Zobraziť OSD |
| `Medzerník` | Play / Pause *(Desktop)* | Play / Pause |
| `Esc` / `Backspace` | Späť | Zastaviť prehrávanie |
| `F2` / `Search` | Hlasové vyhľadávanie | — |
| `F11` / `Alt+Enter` | Fullscreen *(Desktop)* | Fullscreen *(Desktop)* |

---

## Kompilácia a spustenie

Vyžaduje **JDK 17** a **Android SDK `android-37.1`**.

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

Pre lokálny podpis APK vytvor `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) — je v `.gitignore`.

---

## CI/CD (GitHub Actions)

- [`.github/workflows/build.yml`](../../.github/workflows/build.yml): Android APK, Windows `.msi`, Linux `.deb` + testy, macOS `.dmg` a vydanie GitHub Release na tagu `v*`.
- [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml): `SferaPlay-RPi-arm64.tar.gz` + `.img.xz` na `ubuntu-24.04-arm`.
- Secrets pre podpis Androidu: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

---

## Umiestnenie dát a cache

| Typ dát | Android | Desktop / Raspberry Pi |
| --- | --- | --- |
| **Offline sťahovanie** | `Android/data/cz.sferaplay/files/Download/SferaPlay/` | `~/Downloads/SferaPlay/` |
| **Cache knižnice** | `<app cache>/sferaplay_cache/` | `~/.sferaplay/cache/` |
| **Index** | `downloads.json` | `downloads.json` |

---

## Architektúra projektu

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS · RPi Kiosk)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Obrazovky, OSD, OSK, dialógy, QR"]
    Shared --> I18N["i18n/ — AppLanguage a 9 jazykov AppStrings"]
    Shared --> State["state/ — SferaAppViewModel"]
    Shared --> Emby["emby/ — API klient, DeviceProfile, LAN failover"]
    Shared --> Voice["voice/ — Hlasové príkazy & AI asistent"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + libVLC/mpv fallback · Vosk · LinuxSystemControls"]
```

Kľúčové knižnice: **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`, **Ktor** `3.6.2`, **Coil 3** `3.3.0`, **Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **MediaMP** `0.6.0`, **vlcj** `4.12.1`, **Vosk** `0.3.45`, **ZXing** `3.6.0`, **NewPipeExtractor** `0.27.2`.

---

## Časté problémy a FAQ

- **Chyba Skiko redraweru na staršom Windows GPU:** Spusť s `-Dskiko.renderApi=OPENGL`.
- **Fallback `libVLC` nenašiel VLC:** Nainštaluj 64-bit VLC z `videolan.org` alebo nastav cestu v **Nastaveniach**.
- **Aktualizácia vracia HTTP 404:** Repozitár musí byť verejný a obsahovať release tag so súbormi `.sha256`.
- **Chýbajúce notifikácie na Androide:** Povoľ `POST_NOTIFICATIONS` v nastaveniach systému.
- **Android Auto zobrazuje iba hudbu:** Bezpečnostné obmedzenie pre vodiča.
- **Chyba podpisu pri upgrade APK:** Raz odinštaluj starý debug build pred inštaláciou release APK.

---

## Licencia

Copyright © 2026 **Zdeněk Klabačka (Veisen)** — licencované pod **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**, viď [LICENSE](../../LICENSE).
