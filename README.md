<p align="center">
  <img src="docs/sferaplay-banner.png" alt="SferaPlay — Universal Emby & Jellyfin Client" width="100%" />
</p>

<p align="center">
  <img src="docs/screenshots/home.png" alt="SferaPlay — Home Screen" width="100%" />
</p>

<p align="center">
  <strong>English</strong> |
  <a href="docs/readme/README.cs.md">Čeština</a> |
  <a href="docs/readme/README.sk.md">Slovenčina</a> |
  <a href="docs/readme/README.de.md">Deutsch</a> |
  <a href="docs/readme/README.pl.md">Polski</a> |
  <a href="docs/readme/README.es.md">Español</a> |
  <a href="docs/readme/README.fr.md">Français</a> |
  <a href="docs/readme/README.uk.md">Українська</a> |
  <a href="docs/readme/README.ru.md">Русский</a>
</p>

<p align="center">
  <img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin_Multiplatform-2.5.0-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Compose Multiplatform" src="https://img.shields.io/badge/Compose_Multiplatform-1.13.0-12B5E5?logo=jetpackcompose&logoColor=white" />
  <img alt="Android" src="https://img.shields.io/badge/Android-API_30%2B_(Compile_37.1)-3DDC84?logo=android&logoColor=white" />
  <img alt="Desktop" src="https://img.shields.io/badge/Desktop-Windows_%7C_Linux_%7C_macOS-0B85C4" />
  <img alt="Raspberry Pi Kiosk" src="https://img.shields.io/badge/Raspberry_Pi-Kiosk_arm64-C51A4A?logo=raspberrypi&logoColor=white" />
  <img alt="JDK 17" src="https://img.shields.io/badge/JDK-17-orange" />
  <img alt="Languages" src="https://img.shields.io/badge/Languages-9-2EA44F" />
  <a href="LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/License-GPLv3-blue.svg" /></a>
</p>

A fast, modern multiplatform client for **Emby Server** and **Jellyfin Server**. Shared UI and business logic built with **Kotlin Multiplatform + Compose Multiplatform** power **Android (phone, tablet, Android TV, Android Auto audio)**, **Desktop (Windows, Linux, macOS)**, and a turnkey **Raspberry Pi / Linux kiosk** from a single codebase.

---

## Table of Contents

- [Screenshots](#screenshots)
- [Key Features](#key-features)
- [Languages & On-Screen Keyboard](#languages--on-screen-keyboard)
- [Platforms & Playback Engines](#platforms--playback-engines)
- [Built-in YouTube Player](#built-in-youtube-player)
- [Dual-Pane File Manager](#dual-pane-file-manager)
- [Weather & GeoIP Localization](#weather--geoip-localization)
- [Android TV Default Launcher, Digital Assistant & Remappable Buttons](#android-tv-default-launcher-digital-assistant--remappable-buttons)
- [In-App Self-Updater](#in-app-self-updater)
- [Raspberry Pi / Linux Kiosk Mode](#raspberry-pi--linux-kiosk-mode)
- [Cloudflare WAF Guide (Remote Access with Custom Token)](#cloudflare-waf-guide-remote-access-with-custom-token)
- [Configuration Transfer (`SFERACFG:` & QR Code)](#configuration-transfer-sferacfg--qr-code)
- [Server Admin & System Controls](#server-admin--system-controls)
- [Controls & Keyboard Shortcuts](#controls--keyboard-shortcuts)
- [Build & Run](#build--run)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Data & Cache Locations](#data--cache-locations)
- [Project Architecture](#project-architecture)
- [FAQ & Troubleshooting](#faq--troubleshooting)

---

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/detail.png" alt="Media detail screen" width="100%" /><br /><sub><b>Media Detail</b> — 4K HDR badges, audio/subtitle tracks & chapters</sub></td>
    <td width="50%"><img src="docs/screenshots/player.png" alt="Video player OSD" width="100%" /><br /><sub><b>Player OSD</b> — Direct Play, passthrough & timeline controls</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="docs/screenshots/settings.png" alt="Settings screen" width="100%" /><br /><sub><b>Settings</b> — subtitles, 9 UI languages & playback options</sub></td>
    <td width="50%"><img src="docs/screenshots/login.png" alt="Login screen" width="100%" /><br /><sub><b>Login</b> — LAN discovery, Cloudflare URL & language switcher</sub></td>
  </tr>
</table>

---

## Key Features

- **Emby & Jellyfin dual support + MediaSegments** — works with both **Emby Server** and **Jellyfin Server**, including **Skip Intro / Skip Credits** via `MediaSegments` (with automatic fallback prompt and player shortcut).
- **Adaptive UI for TV, touch, and mouse** — smooth D-Pad focus navigation on Android TV, touch gestures (including drag scrolling) on phones, tablets, and kiosk touchscreens, and desktop mouse support (horizontal drag, `Shift` + wheel, subtle `‹`/`›` row arrows).
- **Direct Play, Direct Stream & Transcoding** — configurable bitrate limit and max Direct Play resolution (4K / 1080p / 720p / 480p), preferred HEVC transcoding, playback speed control, and automatic TV display resolution / refresh-rate matching.
- **Audio Passthrough** — AC-3, E-AC-3, TrueHD, DTS, and DTS-HD bitstream with optional multi-channel PCM fallback plus live audio and subtitle delay sync.
- **Binge-watching & "Still Watching?" protection** — automatic next-episode playback **across seasons** (`S01E10 → S02E01`) and an optional **"Still Watching?"** check after a configurable number of auto-played episodes (default 3; `Off` / `2`–`6`) with a 60 s countdown showing `SxxEyy • Title`.
- **Offline downloads with notifications** — movies and episodes from detail screens or context menus to the default folder or a **custom folder** (Android SAF / Desktop picker). Progress is shown both in-app (floating card + `%` badge on *Settings*) and at the OS level (Android progress notifications / Desktop system tray).
- **Cloudflare WAF + LAN failover** — probes your local LAN URL first (2 s timeout) and automatically switches to the remote Cloudflare URL with a custom HTTP header (`X-SferaPlay-Token`) when away from home.
- **Voice search, Digital Assistant & AI assistant** — Android system speech recognition (`SferaVoiceInteractionService` / `ACTION_ASSIST`) on mobile/TV, offline **Vosk** on Desktop (`cs` small model with `en` fallback). Optional AI assistant supports **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (local)**, and custom OpenAI-compatible APIs.
- **Apps Drawer & customizable remote buttons** — launch installed Android apps from SferaPlay and remap remote buttons (including G10 `TV` / `TV Input`, color keys, and streaming keys) to SferaPlay actions or any installed app, with live button capture and global Accessibility interception.
- **Weather & GeoIP localization** — dedicated Weather screen powered by Open-Meteo with manual city search, °C/°F toggle, 9 UI languages, and compact clock, date & weather overlays in the top bar, screensaver, and player corner.
- **Polished TV navigation & overlays** — unified translucent `EstuaryBackButton` reachable via D-Pad across all sub-screens, full D-Pad focus and navigation inside the player error banner (*Retry* / *Low-bitrate / Transcode*), and **full-screen `Dialog`-hosted screensaver & display sleep overlays** that always appear above open context menus and modals without losing state on dismiss.
- **Extras** — live timeline scrub preview, Sleep Timer, local & remote trailers, Home playlists, subtitle downloads & styling, parental PIN lock, disk library cache, and borderless fullscreen on Windows with saved window state.

---

## Languages & On-Screen Keyboard

SferaPlay includes **9 built-in UI languages** plus automatic OS detection (`AUTO`, falls back to English) with **instant live switching** — no app restart required:

| Code | Language | Native Name | Extended OSK Layout |
| --- | --- | --- | --- |
| `AUTO` | System default | System (fallback: English) | Depends on resolved language |
| `EN` | English | English | Latin diacritics |
| `CS` | Czech | Čeština | Latin diacritics (`á č ď é ě í ň ó ř š ...`) |
| `SK` | Slovak | Slovenčina | Latin diacritics |
| `DE` | German | Deutsch | Latin diacritics (`ä ö ü ß ...`) |
| `PL` | Polish | Polski | Latin diacritics (`ł ń ś ź ż ...`) |
| `ES` | Spanish | Español | Latin diacritics (`ñ ...`) |
| `FR` | French | Français | Latin diacritics (`ç à è ...`) |
| `UK` | Ukrainian | Українська | Ukrainian Cyrillic (`АБВ`, `і`, `ї`, `є`, `ґ`) |
| `RU` | Russian | Русский | Russian Cyrillic (`АБВ`, `ы`, `э`, `ё`, `ъ`) |

- Switch language anytime from the compact dropdown button on the **Login screen** or in **Settings**.
- **Built-in On-Screen Keyboard (`OnScreenKeyboard`)** supports **3 visibility modes**:
  - `AUTO` — automatically shown on touch/kiosk devices when no hardware USB/Bluetooth keyboard is attached (with 3 s hotplug polling on Linux/RPi).
  - `ALWAYS` — always open when focusing text fields.
  - `NEVER` — never shown (for dedicated physical keyboards/remotes).

---

## Platforms & Playback Engines

| Platform | Video / Audio Engine | Notes |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad focus, TV resolution/Hz switching, Audio Passthrough |
| **Android phone / tablet** | Media3 / ExoPlayer + `nextlib-media3ext` | Touch UI, PiP, `POST_NOTIFICATIONS` for offline downloads |
| **Android Auto** | `SferaMediaLibraryService` (Media3) | **Audio only** (music, audiobooks, podcasts) — Android Auto restricts video playback while driving |
| **Windows / Linux / macOS** | Bundled **libmpv** (`MediaMP`) with `libVLC` / external `mpv` fallback | Full codec support (`FFmpeg` + `dav1d` + `libass`), D3D11VA / VideoToolbox / VAAPI, native Cloudflare HTTP headers, Windows borderless fullscreen (`F11` / `Alt+Enter`) |
| **Raspberry Pi / Linux Kiosk** | Bundled **libmpv** (`MediaMP`) on arm64/x64 | Dedicated kiosk launcher, HDMI-CEC, touchscreen drag, offline first-boot config, OTA tarball updater |

> **Desktop note:** On Windows (x64/arm64), macOS (x64/arm64), and Linux (x64), **`libmpv` is bundled directly inside the app** — no external VLC or `mpv` installation is required, even for Cloudflare WAF remote streams. `libVLC` and external `mpv` serve only as fallbacks. *(Windows and macOS `libmpv` runtimes are LGPL; Linux x64 runtime is GPL-3.0.)*

---

## Built-in YouTube Player

SferaPlay ships an integrated YouTube experience powered by **NewPipeExtractor**:

- Browse **Trending**, **Search**, **Channels**, **Playlists**, **Subscriptions**, and **Watch History** in a unified **Estuary 3-column tile grid** matching Home & Apps.
- **Instant play & context menu:** click / `OK` starts playback immediately; **long-press `OK` / `Menu` / right-click** opens the unified translucent Estuary context/detail dialog (consistent `40.dp` buttons, auto-focused **Play**, clean HTML-decoded descriptions & comments, quality picker, chapters, comments, and related videos).
- **Per-URL `VISIONOS` / `WEB` stream headers** via `YoutubeParsingHelper` to prevent HTTP `403` rejections in ExoPlayer/mpv, plus direct YouTube retry and lower-quality muxed fallback (`≤480p`) from the player error banner.
- **SponsorBlock** automatic segment skipping and optional **Hide Shorts** filter.
- **Google OAuth 2.0 Device Flow / QR login** for syncing subscriptions and account data without typing passwords on a TV.

---

## Dual-Pane File Manager

SferaPlay includes a Kodi-inspired **dual-pane File Manager** styled in the translucent Estuary glass theme with full D-Pad, touch, and mouse support:

- Browse **local storage** and **SMB/CIFS network shares** (`smbj`) side by side, switch panels seamlessly, and perform **copy, move, rename, delete, and folder creation** directly from the TV remote.
- **Built-in QR code transfer** for uploading/downloading files between a phone/PC and the TV box over the local network.
- Dedicated **File Manager preview pane** when highlighted in the sidebar and a compact top-bar action toolbar aligned next to the audio status badge.

---

## Weather & GeoIP Localization

SferaPlay includes a dedicated **Weather** screen (`WeatherScreen`) powered by **Open-Meteo** with automatic GeoIP location detection:

- **Manual city search** and **°C / °F** unit switching, localized across all **9 UI languages**.
- Optional compact **clock, date, and weather overlays** in the **top bar**, **screensaver**, and **player corner** (shortcut: `Notification` / `TvTeletext` on TV remotes).

---

## Android TV Default Launcher, Digital Assistant & Remappable Buttons

SferaPlay exposes an Android TV `HOME` launcher alias (`cz.sferaplay/.HomeLauncherAlias`, `singleTask` launch mode so pressing **Home** always stops playback, closes open dialogs, and returns cleanly to the Home screen), plus an integrated **Apps Drawer** for launching other installed Android apps.

### Digital Assistant (Voice / Mic Button)

SferaPlay registers `SferaVoiceInteractionService` (with `SferaVoiceInteractionSessionService` and `SferaRecognitionService`) and handles `ACTION_ASSIST` / `VOICE_COMMAND`. You can assign SferaPlay as the device's **Default Digital Assistant** (`RoleManager.ROLE_ASSISTANT`) directly from **Settings** so pressing the remote's microphone/assistant button opens SferaPlay voice search.

### Customizable / Remappable Remote Control Buttons

In **Settings → Remote & Button Mapping**, you can remap hardware buttons on different TV remotes (including the G10 `TV`, `TV Input`, `Bookmark`, `Button 13/14`, color keys, and streaming keys like YouTube/Netflix/Prime/Disney+):

- **Live key capture ("learn mode")** — press any non-reserved button on your remote to capture its key code (navigation, `Back`, `Home`, `Power`, and volume keys remain protected for safety).
- **19 built-in preset buttons** for quick selection without capturing.
- **Target actions** — assign each button to a SferaPlay action (Home, Search, Favorites, AI Assistant, YouTube, Weather, Apps/File Manager, Settings, etc.) or launch **any installed Android app**.
- **Global interception** via `SferaSleepAccessibilityService` (`flagRequestFilterKeyEvents`) so mapped buttons work both inside SferaPlay and system-wide when enabled.

### Replacing the Stock Google TV Launcher (Optional)

On Android TV boxes where the stock Google TV launcher (`com.google.android.tvlauncher`) takes priority (`priority=2`), you can disable it per user over ADB — **without uninstalling it or needing root**:

> **Safety check:** Always verify that `cz.sferaplay/.HomeLauncherAlias` is enabled **before** disabling the stock launcher so the device always has an active `HOME` screen.

```bash
# 1. Connect over network ADB (replace with your TV box IP)
adb connect <TV_BOX_IP>:5555

# 2. Verify SferaPlay HOME alias is registered and enabled
adb -s <TV_BOX_IP>:5555 shell cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME
adb -s <TV_BOX_IP>:5555 shell dumpsys package cz.sferaplay | grep -A3 enabledComponents

# 3. Disable the stock Google TV launcher for user 0 (reversible)
adb -s <TV_BOX_IP>:5555 shell pm disable-user --user 0 com.google.android.tvlauncher

# 4. Confirm SferaPlay is now the default HOME activity
adb -s <TV_BOX_IP>:5555 shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Expected output of step 4:

```text
cz.sferaplay/.HomeLauncherAlias
```

To restore the original Google TV launcher at any time:

```bash
adb -s <TV_BOX_IP>:5555 shell pm enable com.google.android.tvlauncher
```

> **Note:** On many Android TV boxes, network ADB (`5555`) turns itself off after a reboot or Wi-Fi drop unless persisted by the firmware; re-enable it in **Developer Options** when needed.

---

## In-App Self-Updater

Check for and install updates directly from the app with **SHA-256 checksum verification** and friendly, localized HTTP/network error messages:

| Platform | Package | Install Mechanism |
| --- | --- | --- |
| **Windows** | `.msi` | Downloads, verifies SHA-256, and launches the installer |
| **Linux Desktop** | `.deb` | Downloads, verifies SHA-256, and installs via `pkexec` |
| **Raspberry Pi Kiosk** | `.tar.gz` | Downloads, verifies SHA-256, and applies atomically via [`rpi/sferaplay-update.sh`](rpi/sferaplay-update.sh) |
| **Android** | `.apk` | Downloads release APK and hands off to the system installer |

> **Note:** When pointing the updater at a GitHub repository, the repository must be public (or accessible) and contain tagged releases (`v*`) with matching checksum assets.

---

## Raspberry Pi / Linux Kiosk Mode

Turn a Raspberry Pi 4/5 (64-bit) or Linux mini-PC into a dedicated SferaPlay media appliance using the scripts in [`rpi/`](rpi/):

- **Turnkey SD image builder:** [`rpi/build-image.sh`](rpi/build-image.sh) builds a bootable Raspberry Pi OS Lite (arm64) kiosk image (automated in [`.github/workflows/build-rpi-image.yml`](.github/workflows/build-rpi-image.yml)).
- **Existing Linux / RPi installer:** [`rpi/install-on-linux.sh`](rpi/install-on-linux.sh) and [`rpi/install-on-rpi.sh`](rpi/install-on-rpi.sh).
- **Kiosk launcher & HDMI-CEC:** [`rpi/sferaplay-kiosk.sh`](rpi/sferaplay-kiosk.sh) and [`rpi/sferaplay-cec.py`](rpi/sferaplay-cec.py) let you control SferaPlay with your TV remote over HDMI.
- **Headless first-boot config:** Copy [`rpi/sferaplay.conf.example`](rpi/sferaplay.conf.example) to `/boot/firmware/sferaplay.conf` to pre-configure Wi-Fi country/SSID/password, timezone, SSH, HDMI-CEC, and optional Emby server credentials before first boot. [`rpi/sferaplay-firstboot.sh`](rpi/sferaplay-firstboot.sh) applies it automatically and replaces it with `sferaplay.conf.applied` (without passwords).
- **Pre-login Wi-Fi & touchscreen friendly:** Configure Wi-Fi directly from the login screen, drag-scroll rows and lists on touchscreens, and rely on automatic USB/Bluetooth keyboard hotplug detection for the on-screen keyboard.
- **Privileged system actions & OTA updates:** [`rpi/sudoers-sferaplay`](rpi/sudoers-sferaplay) and [`rpi/50-sferaplay-nm.rules`](rpi/50-sferaplay-nm.rules) grant minimal scoped permissions for NetworkManager, power actions, and [`rpi/sferaplay-update.sh`](rpi/sferaplay-update.sh).

See [`rpi/README.md`](rpi/README.md) for detailed appliance setup notes.

---

## Cloudflare WAF Guide (Remote Access with Custom Token)

<p align="center">
  <img src="docs/architecture-cf.svg" alt="LAN → Cloudflare WAF → Emby Server architecture" width="100%" />
</p>

Secure an Emby server exposed through **Cloudflare** (Tunnel or proxied DNS) using a secret token sent in a custom HTTP header. Bots, scanners, and unauthorized requests are blocked at the Cloudflare edge — no router port forwarding and no interactive login wall breaking video streamers.

### 1. Expose Emby via Cloudflare

The recommended option is a **Cloudflare Tunnel (`cloudflared`)**:

1. In [Cloudflare Zero Trust Dashboard](https://one.dash.cloudflare.com/), go to **Networks → Tunnels** and create a tunnel (e.g., `home-emby`).
2. Install `cloudflared` on your home server (Docker, Linux systemd, or Windows service).
3. Under **Public Hostname**, route:
   - **Subdomain / Domain:** e.g., `emby.example.com`
   - **Service Type:** `HTTP`
   - **URL:** your local Emby address, e.g., `192.168.1.50:8096`

> Alternatively, use a proxied (orange cloud) `A`/`AAAA`/`CNAME` DNS record behind a TLS reverse proxy (Nginx, Caddy, Traefik).

### 2. Generate a Secret Token in SferaPlay

1. Open **SferaPlay** → on the Login screen expand **Remote URL & Custom Token (Cloudflare)** (or go to **Settings → Connected Emby Server & Remote Access**).
2. Fill in:
   - **Remote URL:** `https://emby.example.com`
   - **HTTP Header Name:** defaults to `X-SferaPlay-Token` (customizable)
3. Click **Generate** and save settings.
4. Click **Copy CF WAF Rule** to copy the exact expression to your clipboard.

### 3. Create a WAF Custom Rule in Cloudflare

1. Select your domain in the [Cloudflare Dashboard](https://dash.cloudflare.com/).
2. Go to **Security → WAF → Custom rules → Create rule**.
3. Name it e.g. `SferaPlay Token Guard`.
4. Click **Edit expression** and paste:

   ```text
   not any(http.request.headers["x-sferaplay-token"][*] eq "<YOUR_GENERATED_TOKEN>")
   ```

   > **Tip:** If other services share the same domain, scope the rule to your Emby hostname:
   >
   > ```text
   > (http.host eq "emby.example.com") and not any(http.request.headers["x-sferaplay-token"][*] eq "<YOUR_GENERATED_TOKEN>")
   > ```

5. **Choose action:** **Block**.
6. Click **Deploy**.

> **Case sensitivity:** Cloudflare normalizes HTTP header names to **lowercase** (`x-sferaplay-token`) in WAF expressions. SferaPlay generates the expression in lowercase automatically.

### 4. Automatic LAN ↔ Remote Failover

- SferaPlay always probes the **local LAN URL** first with a **2 s** timeout.
- At home it connects directly to Emby at full LAN speed without sending the token over the internet.
- Away from home it seamlessly switches to the **remote Cloudflare URL** and attaches `X-SferaPlay-Token` to all API calls and video/audio/subtitle streams.

### 5. Security Tips

- **Never** commit your token to a public repository or pass it in URL query strings.
- Rotate your token anytime via **Generate** in Settings, update your Cloudflare WAF rule, and re-transfer config to your other devices.
- Direct browser visits to `https://emby.example.com` will receive HTTP `403`. Use a temporary IP exception or Cloudflare Access if you occasionally need web UI access.

---

## Configuration Transfer (`SFERACFG:` & QR Code)

Avoid typing URLs, tokens, and optional AI keys on a TV or phone:

1. On a configured device, open **Settings → Connected Emby Server & Remote Access**.
2. Either **scan the QR code** with your phone or copy the text string starting with **`SFERACFG:`**.
3. On the target device, paste it into **Import config (`SFERACFG:...`)** on the Login screen or in Settings and confirm **Import**.

> An `SFERACFG:` code contains your URLs, header name, secret token, and optional AI API key in Base64URL format — **treat it like a password**.

---

## Server Admin & System Controls

Built-in management panels (when signed in with appropriate permissions or running on Linux/RPi kiosk):

- **Emby Server Admin:** browse server info, active sessions, scheduled tasks, libraries, users, and logs directly inside the app.
- **System Controls (Linux / Raspberry Pi):** manage Display settings, Wi-Fi, Audio output, Bluetooth, HDMI-CEC, SSH, Timezone, Sleep/Power actions, and Backup/Restore.

---

## Controls & Keyboard Shortcuts

### Global (Desktop & TV)

| Key | Action |
| --- | --- |
| `↑` `↓` `←` `→` | Navigate tiles and panels |
| `Enter` / `OK` | Confirm / open item |
| `Home` / `Tv` / `Guide` | Stop playback, close dialogs & return to Home |
| `Menu` / `Settings` / `Button13` | Open Settings / context menu (on focused items) |
| `Info` | Context menu / item details (including offline download) |
| `Bookmark` | Toggle favorite / bookmark |
| `Esc` / `Backspace` / `Back` | Go back / close dialog |
| `F2` / `Search` / `VoiceAssist` / `Assist` | Voice search (when assigned as Digital Assistant, works globally) |
| `ProgRed` / `ProgGreen` / `ProgYellow` / `ProgBlue` | Search / Favorites / AI Assistant / Apps & File Manager |
| `Button4` / `AllApps` | Built-in YouTube / Apps & File Manager |
| `Notification` / `TvTeletext` | Open Weather screen |
| `ChannelUp` / `PageUp` & `ChannelDown` / `PageDown` | Page up / down |
| `MediaPlayPause` / `MediaPlay` | Play / Pause |
| `F11` or `Alt+Enter` *(Desktop)* | Toggle fullscreen (state is persisted) |
| `Alt+F4` *(Desktop)* | Quit while saving playback position & window state |
| `Space` *(Desktop, during playback)* | Play / Pause |

> **Tip:** Almost all non-navigation remote buttons can be reassigned to custom SferaPlay actions or any installed app in **Settings → Remote & Button Mapping**.

### During Video Playback

| Key | Action |
| --- | --- |
| `Space` / `MediaPlayPause` / `MediaPlay` / `MediaPause` | Play / Pause |
| `←` / `MediaRewind` *(OSD hidden)* | Seek back **10 s** |
| `→` / `MediaFastForward` *(OSD hidden)* | Seek forward **30 s** |
| `↑` / `↓` *(OSD hidden, multiple chapters)* | Jump chapters (otherwise shows OSD) |
| `ChannelUp` / `PageUp` & `ChannelDown` / `PageDown` | Next / previous chapter or episode |
| `MediaPrevious` / `MediaNext` | Previous / next chapter or item |
| `0`–`9` / `NumPad0`–`9` | Jump to **0%** – **90%** of video duration |
| `Enter` / `OK` / `Info` | Show OSD controls / playback info |
| `Menu` / `Settings` / `Button13` | Open playback tools dialog |
| `Captions` / `TvTeletext` / `ProgGreen` | Subtitle track picker |
| `MediaAudioTrack` / `ProgRed` | Audio track picker |
| `ProgYellow` | Skip intro (when in intro window), otherwise audio/subtitle sync dialog |
| `ProgBlue` | Chapters / OSD |
| `Bookmark` | Toggle favorite |
| `Backspace` / `MediaStop` | Stop playback |

---

## Build & Run

### Prerequisites

- **JDK 17** (e.g., Eclipse Temurin 17)
- **Android SDK** with platform **`android-37.1`** (for `:app` and the Android target of `:shared`)
- *(Optional for Desktop fallback)* **VLC Media Player** (`libvlc`) and/or **mpv**
- *(Optional for native installers)*
  - Windows `.msi`: WiX Toolset
  - Linux `.deb`: `sudo apt install fakeroot binutils`
  - macOS `.dmg`: `hdiutil` and `codesign` (built into macOS)

### Clone

```bash
git clone https://github.com/Veisen/SferaPlay.git
cd SferaPlay
```

### Android APK

```bash
# Debug APK
./gradlew :app:assembleDebug

# Release APK (signed when keystore is configured — see below)
./gradlew :app:assembleRelease
```

*(On Windows, use `.\gradlew.bat` instead of `./gradlew`.)*

Outputs:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`

Install over ADB while preserving app data:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

#### Local Release Signing

Create **`keystore.properties`** in the repository root *(git-ignored — never commit it!)*:

```properties
storeFile=sferaplay-release.jks
storePassword=<KEYSTORE_PASSWORD>
keyAlias=<KEY_ALIAS>
keyPassword=<KEY_PASSWORD>
```

You can also pass `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` as environment variables (used by CI).

### Desktop (Windows, Linux, macOS)

```bash
# Run directly from Gradle
./gradlew :desktopApp:run

# Compile only
./gradlew :desktopApp:compileKotlin

# Native installers (build on each target OS)
./gradlew :desktopApp:packageMsi           # Windows
./gradlew :desktopApp:packageDeb           # Linux
./gradlew :desktopApp:createDistributable  # macOS (.app for .dmg packaging)
```

Outputs are written under `desktopApp/build/compose/binaries/main/`.

### Tests

```bash
./gradlew :shared:desktopTest
```

> **Windows note:** If your Windows user profile path contains non-ASCII characters (diacritics), `:shared:desktopTest` may fail locally due to JVM path handling; it passes on Linux CI.

---

## CI/CD (GitHub Actions)

### Main App Workflow — [`.github/workflows/build.yml`](.github/workflows/build.yml)

Runs on pushes to `main`, `v*` tags, pull requests, and `workflow_dispatch` (artifacts retained for 14 days; `v*` tags publish a GitHub Release):

| Job | Runner | Artifact |
| --- | --- | --- |
| `android` | `ubuntu-latest` | `SferaPlay-Android-Release-APK` (falls back to `SferaPlay-Android-Debug-APK` if unsigned) |
| `windows` | `windows-latest` | `SferaPlay-Windows-MSI` (`.msi` + `.sha256`) |
| `linux` | `ubuntu-latest` | `:shared:desktopTest` + `SferaPlay-Linux-DEB` (`.deb` + `.sha256`) |
| `macos` | `macos-15` | `SferaPlay-macOS-DMG` (ad-hoc signed via `codesign` + `hdiutil`) |

### Raspberry Pi Image Workflow — [`.github/workflows/build-rpi-image.yml`](.github/workflows/build-rpi-image.yml)

Runs on `v*` and `rpi-v*` tags or manually (`workflow_dispatch`) on `ubuntu-24.04-arm`:

- Builds the Linux ARM64 distributable and packages `SferaPlay-RPi-arm64.tar.gz` + `.sha256`.
- Builds the flashable Raspberry Pi OS Lite kiosk image `SferaPlay-RPi-arm64.img.xz` via [`rpi/build-image.sh`](rpi/build-image.sh).
- Uploads artifact `SferaPlay-RPi-arm64-img` and attaches all three files to the GitHub Release on tag pushes.

### Android Signing Secrets

To produce signed release APKs in CI, configure in **Settings → Secrets and variables → Actions**:

- `ANDROID_KEYSTORE_BASE64` — single-line Base64-encoded `.jks` file
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

---

## Data & Cache Locations

| Data Type | Android | Desktop / Raspberry Pi |
| --- | --- | --- |
| **Offline downloads** | `Android/data/cz.sferaplay/files/Download/SferaPlay/` | `~/Downloads/SferaPlay/` |
| **Library cache** | `<app cache>/sferaplay_cache/` | `~/.sferaplay/cache/` |
| **Download index** | `downloads.json` inside the download folder | `downloads.json` inside the download folder |

---

## Project Architecture

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS · RPi Kiosk)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Screens, OSD, OSK, Modals, QR"]
    Shared --> I18N["i18n/ — AppLanguage & 9 AppStrings"]
    Shared --> State["state/ — SferaAppViewModel"]
    Shared --> Emby["emby/ — API client, DeviceProfile, LAN failover"]
    Shared --> Voice["voice/ — Voice commands & AI assistant"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + libVLC/mpv fallback · Vosk · LinuxSystemControls"]
```

```text
SferaPlay/
├── shared/src/commonMain/kotlin/cz/sferaplay/
│   ├── emby/      # EmbyApiClient, EmbyDeviceProfileBuilder, RemoteAuthHeaderStore, LanServerDiscovery
│   ├── i18n/      # AppLanguage, AppStrings, Strings{En,Cs,Sk,De,Pl,Es,Fr,Uk,Ru}
│   ├── model/     # AppSettings, EmbyModels, ConfigTransfer (SFERACFG:)
│   ├── player/    # Shared PlayerController interface & PlayerUiState
│   ├── state/     # SferaAppViewModel (queue, auto-play, StillWatching, download toast)
│   ├── storage/   # Preferences, library cache, and offline download interfaces
│   ├── ui/        # Home, Library, Detail, Search, Login, Settings, YouTube, FileManager, AppsDrawer, ServerAdmin, SystemControls, OSK, PlayerOverlay, ScreensaverOverlay, Modals, QrCode
│   └── voice/     # VoiceCommandProcessor, AiAssistantClient, WebMovieSearchClient
├── app/src/main/java/cz/sferaplay/
│   ├── MainActivity.kt, AndroidExoPlayerController.kt, AndroidAudioCapabilityDetector.kt
│   ├── AndroidOfflineDownloadStorage.kt, AndroidLibraryCacheStorage.kt, AndroidPreferencesStorage.kt
│   ├── AndroidVoiceSearchController.kt, TvLauncherPublisher.kt
│   └── SferaMediaLibraryService.kt, CarAwarePlayer.kt   # Android Auto (audio)
├── desktopApp/src/main/kotlin/cz/sferaplay/desktop/
│   ├── Main.kt, WindowsBorderlessFullscreen.kt, LinuxSystemControls.kt
│   ├── DesktopMediampPlayerController.kt               # Primary bundled libmpv (MediaMP)
│   ├── DesktopEmbeddedPlayerController.kt, DesktopMpvPlayerController.kt  # Fallbacks
│   ├── DesktopOfflineDownloadStorage.kt, DesktopLibraryCacheStorage.kt, DesktopPreferencesStorage.kt
│   └── DesktopVoiceSearchController.kt
├── rpi/           # Kiosk image builder, installers, CEC bridge, first-boot config, OTA updater
└── docs/
    ├── banner.svg
    ├── architecture-cf.svg
    └── readme/    # Localized READMEs (cs, sk, de, pl, es, fr, uk, ru)
```

### Key Libraries

- **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`
- **Ktor** `3.6.2` (OkHttp on Android, CIO on Desktop), **Coil 3** `3.3.0`
- **kotlinx.coroutines** `1.11.0`, **kotlinx.serialization** `1.13.0`, **kotlinx.datetime** `0.8.0`
- **AndroidX Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **Car App** `1.7.0`, **TV Material** `1.1.0`, **DataStore** `1.3.0`
- **MediaMP (`libmpv`)** `0.6.0`, **vlcj** `4.12.1` (fallback), **Vosk** `0.3.45`, **ZXing core** `3.6.0`, **NewPipeExtractor** `0.27.2`, **smbj** `0.15.0`

---

## FAQ & Troubleshooting

- **Older Windows GPU throws a Skiko redrawer error during `libmpv` playback:** Launch with `-Dskiko.renderApi=OPENGL` to use OpenGL readback while keeping D3D11VA hardware decoding.
- **`libVLC` fallback reports VLC not found:** If bundled `libmpv` fails to load, install 64-bit VLC Media Player from `videolan.org` or set a custom path in **Settings**.
- **In-app updater returns HTTP 404:** Ensure the configured GitHub repository is public and has a published release tag matching the expected asset names.
- **No download notifications on Android:** Android 13+ requests `POST_NOTIFICATIONS` on your first download. If denied, re-enable it in system app settings.
- **Android Auto only shows audio, not video:** Android Auto restricts apps to audio (`MediaLibraryService`) and hides video activities for driver safety. Music, audiobooks, and podcasts work in full.
- **Android APK signature mismatch on upgrade:** If a debug build was previously installed, uninstall it once before installing the signed release APK (subsequent `adb install -r` upgrades preserve data).

---

## License

Copyright © 2026 **Zdeněk Klabačka (Veisen)**

This project is licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** — see the [LICENSE](LICENSE) file for the full text.

> Third-party components retain their respective licenses (including GPL-3.0 for `NewPipeExtractor`, `vlcj`, and the Linux x64 `libmpv` runtime; LGPL for Windows/macOS `libmpv` runtimes; Apache-2.0 for `Vosk`, Ktor, Coil, AndroidX, and Kotlin/Compose libraries).
