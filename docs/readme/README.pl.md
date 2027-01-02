<p align="center">
  <img src="../screenshots/home.png" alt="SferaPlay — Ekran główny" width="100%" />
</p>

<p align="center">
  <a href="../../README.md">English</a> |
  <a href="README.cs.md">Čeština</a> |
  <a href="README.sk.md">Slovenčina</a> |
  <a href="README.de.md">Deutsch</a> |
  <strong>Polski</strong> |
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
  <img alt="Języki" src="https://img.shields.io/badge/J%C4%99zyki-9-2EA44F" />
  <a href="../../LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/License-GPLv3-blue.svg" /></a>
</p>

Szybki, nowoczesny wieloplatformowy klient dla **Emby Server** i **Jellyfin Server**. Wspólny interfejs i logika w **Kotlin Multiplatform + Compose Multiplatform** napędzają **Androida (telefon, tablet, Android TV, Android Auto — audio)**, **Desktop (Windows, Linux, macOS)** oraz gotowy **kiosk Raspberry Pi / Linux** z jednej bazy kodu.

---

## Spis treści

- [Zrzuty ekranu](#zrzuty-ekranu)
- [Główne funkcje](#główne-funkcje)
- [Języki i klawiatura ekranowa](#języki-i-klawiatura-ekranowa)
- [Platformy i silniki odtwarzania](#platformy-i-silniki-odtwarzania)
- [Wbudowany odtwarzacz YouTube](#wbudowany-odtwarzacz-youtube)
- [Aktualizator w aplikacji](#aktualizator-w-aplikacji)
- [Tryb kiosku Raspberry Pi / Linux](#tryb-kiosku-raspberry-pi--linux)
- [Cloudflare WAF (zdalny dostęp z własnym tokenem)](#cloudflare-waf-zdalny-dostęp-z-własnym-tokenem)
- [Transfer konfiguracji (`SFERACFG:` i kod QR)](#transfer-konfiguracji-sferacfg-i-kod-qr)
- [Panel administratora i ustawienia systemowe](#panel-administratora-i-ustawienia-systemowe)
- [Sterowanie i skróty klawiszowe](#sterowanie-i-skróty-klawiszowe)
- [Kompilacja i uruchamianie](#kompilacja-i-uruchamianie)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Lokalizacja danych i cache](#lokalizacja-danych-i-cache)
- [Architektura projektu](#architektura-projektu)
- [FAQ i rozwiązywanie problemów](#faq-i-rozwiązywanie-problemów)

---

## Zrzuty ekranu

<table>
  <tr>
    <td width="50%"><img src="../screenshots/detail.png" alt="Szczegóły tytułu" width="100%" /><br /><sub><b>Szczegóły tytułu</b> — znaczniki 4K HDR, ścieżki audio/napisów i rozdziały</sub></td>
    <td width="50%"><img src="../screenshots/player.png" alt="Odtwarzacz OSD" width="100%" /><br /><sub><b>Odtwarzacz OSD</b> — Direct Play, passthrough i sterowanie osią czasu</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="../screenshots/settings.png" alt="Ustawienia" width="100%" /><br /><sub><b>Ustawienia</b> — napisy, 9 języków interfejsu i opcje odtwarzania</sub></td>
    <td width="50%"><img src="../screenshots/login.png" alt="Logowanie" width="100%" /><br /><sub><b>Logowanie</b> — wyszukiwanie w LAN, URL Cloudflare i wybór języka</sub></td>
  </tr>
</table>

---

## Główne funkcje

- **Adaptacyjny interfejs dla TV, dotyku i myszy** — płynna nawigacja D-Pad na Android TV, gesty dotykowe (w tym przewijanie przeciąganiem) na telefonach, tabletach i ekranach kioskowych oraz obsługa myszy na desktopie (`Shift` + kółko, dyskretne strzałki `‹`/`›`).
- **Direct Play, Direct Stream i transkodowanie** — limit bitrate i maksymalna rozdzielczość Direct Play (4K / 1080p / 720p / 480p), preferowane HEVC oraz automatyczne przełączanie rozdzielczości i odświeżania TV.
- **Audio Passthrough** — bitstream AC-3, E-AC-3, TrueHD, DTS i DTS-HD z opcjonalnym fallbackiem PCM oraz regulacją opóźnienia dźwięku i napisów.
- **Wygodne oglądanie seriali** — automatyczne odtwarzanie kolejnego odcinka **także między sezonami** (`S01E10 → S02E01`) i opcjonalna kontrola **„Nadal oglądasz?”** (domyślnie po 3., wybór `Wyłączone` / `2`–`6`) z 60-sekundowym odliczaniem.
- **Pobieranie offline z powiadomieniami** — z ekranu szczegółów i menu kontekstowego, z postępem w aplikacji oraz w systemie.
- **Cloudflare WAF + LAN failover** — najpierw sprawdza lokalny LAN (2 s), a poza domem automatycznie przełącza się na zdalny URL z nagłówkiem `X-SferaPlay-Token`.
- **Wyszukiwanie głosowe i asystent AI** — rozpoznawanie mowy Androida oraz offline **Vosk** na Desktopie. Asystent AI obsługuje **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (lokalnie)** i własne API kompatybilne z OpenAI.
- **Launcher Android TV, asystent cyfrowy i mapowanie przycisków** — alias `HOME` (`cz.sferaplay/.HomeLauncherAlias`), lista aplikacji, `SferaVoiceInteractionService` (`ACTION_ASSIST` dla przycisku mikrofonu) oraz mapowanie przycisków pilota (w tym G10 `TV`, tryb uczenia i globalne przechwytywanie przez Ułatwienia dostępu).
- **Pogoda i GeoIP** — ekran Open-Meteo z wyszukiwaniem miasta, °C/°F oraz nakładkami zegara, daty i pogody na górnym pasku, wygaszaczu i w odtwarzaczu.
- **Dodatki** — MediaSegments (pomijanie intra/napisów końcowych), podgląd osi czasu, prędkość odtwarzania, Sleep Timer, zwiastuny, playlisty, pobieranie i stylizacja napisów, blokada rodzicielska (PIN), cache biblioteki oraz bezramkowy tryb pełnoekranowy na Windows.

---

## Języki i klawiatura ekranowa

SferaPlay zawiera **9 wbudowanych języków** oraz automatyczne wykrywanie systemu (`AUTO`, fallback: angielski) z **natychmiastowym przełączaniem bez restartu**:

`AUTO` · `EN` (English) · `CS` (Čeština) · `SK` (Slovenčina) · `DE` (Deutsch) · `PL` (Polski) · `ES` (Español) · `FR` (Français) · `UK` (Українська) · `RU` (Русский)

- Zmiana języka z listy rozwijanej na **ekranie logowania** lub w **Ustawieniach**.
- **Klawiatura ekranowa (`OnScreenKeyboard`)** z cyrylicą (`UK`, `RU`), rozszerzonymi znakami łacińskimi (`ł ń ś ź ż ...`) i **3 trybami**: `AUTO` (wykrywanie hotplug klawiatur USB/BT co 3 s na Linux/RPi), `ALWAYS`, `NEVER`.

---

## Platformy i silniki odtwarzania

| Platforma | Silnik wideo / audio | Uwagi |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad, przełączanie rozdzielczości/Hz, Audio Passthrough |
| **Android telefon / tablet** | Media3 / ExoPlayer + `nextlib-media3ext` | Dotykowe UI, PiP, `POST_NOTIFICATIONS` |
| **Android Auto** | `SferaMediaLibraryService` (Media3) | **Tylko audio** (muzyka, audiobooki, podcasty) |
| **Windows / Linux / macOS** | Wbudowany **libmpv** (`MediaMP`) + fallback `libVLC` / `mpv` | D3D11VA / VideoToolbox / VAAPI, natywne nagłówki Cloudflare, fullscreen na Windows |
| **Raspberry Pi / Linux Kiosk** | Wbudowany **libmpv** (`MediaMP`) arm64/x64 | Launcher kiosku, HDMI-CEC, dotyk, konfiguracja offline, aktualizacje OTA |

---

## Wbudowany odtwarzacz YouTube

Zintegrowany klient YouTube oparty na **NewPipeExtractor**: Na czasie, Wyszukiwanie, Kanały, Playlisty, Subskrypcje, Historia, **SponsorBlock**, ukrywanie **Shorts** oraz logowanie **Google OAuth 2.0 Device Flow / QR**.

---

## Aktualizator w aplikacji

Sprawdzanie i instalacja aktualizacji z **weryfikacją sumy SHA-256** i czytelnymi komunikatami błędów:
- **Windows:** `.msi`
- **Linux Desktop:** `.deb` przez `pkexec`
- **Raspberry Pi Kiosk:** `.tar.gz` przez [`rpi/sferaplay-update.sh`](../../rpi/sferaplay-update.sh)
- **Android:** `.apk` przez instalator systemowy

---

## Tryb kiosku Raspberry Pi / Linux

Skrypty w katalogu [`rpi/`](../../rpi/):
- [`rpi/build-image.sh`](../../rpi/build-image.sh) i [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml) — obraz Raspberry Pi OS Lite (arm64).
- [`rpi/install-on-linux.sh`](../../rpi/install-on-linux.sh) i [`rpi/install-on-rpi.sh`](../../rpi/install-on-rpi.sh) — instalacja na istniejącym systemie.
- [`rpi/sferaplay-kiosk.sh`](../../rpi/sferaplay-kiosk.sh) oraz [`rpi/sferaplay-cec.py`](../../rpi/sferaplay-cec.py) — kiosk i HDMI-CEC.
- [`rpi/sferaplay.conf.example`](../../rpi/sferaplay.conf.example) → `/boot/firmware/sferaplay.conf` (przetwarzany przez [`rpi/sferaplay-firstboot.sh`](../../rpi/sferaplay-firstboot.sh) i zastępowany plikiem `sferaplay.conf.applied` bez haseł).
- Konfiguracja Wi-Fi przed logowaniem, przewijanie dotykiem, [`rpi/sudoers-sferaplay`](../../rpi/sudoers-sferaplay) oraz [`rpi/50-sferaplay-nm.rules`](../../rpi/50-sferaplay-nm.rules). Szczegóły w [`rpi/README.md`](../../rpi/README.md).

---

## Cloudflare WAF (zdalny dostęp z własnym tokenem)

<p align="center">
  <img src="../architecture-cf.svg" alt="LAN → Cloudflare WAF → Emby Server" width="100%" />
</p>

1. Utwórz **Cloudflare Tunnel (`cloudflared`)** i przekieruj `emby.domena.pl` → `HTTP` → `192.168.1.50:8096`.
2. W SferaPlay wpisz zdalny URL, nagłówek `X-SferaPlay-Token`, kliknij **Generuj** i **Kopiuj regułę CF WAF**.
3. W **Cloudflare Dashboard → Security → WAF → Custom rules** utwórz regułę **Block**:

   ```text
   (http.host eq "emby.domena.pl") and not any(http.request.headers["x-sferaplay-token"][*] eq "<TWOJ_TOKEN>")
   ```

4. Aplikacja najpierw sprawdza lokalny LAN (2 s), a poza domem używa zdalnego URL z nagłówkiem tokenu.

---

## Transfer konfiguracji (`SFERACFG:` i kod QR)

W **Ustawieniach → Połączony serwer Emby i dostęp zdalny** zeskanuj **kod QR** lub skopiuj ciąg **`SFERACFG:`** i zaimportuj go na drugim urządzeniu. *Traktuj go jak hasło.*

---

## Panel administratora i ustawienia systemowe

- **Panel administratora Emby:** informacje o serwerze, aktywne sesje, zadania, biblioteki, użytkownicy i logi.
- **Ustawienia systemowe (Linux / RPi):** ekran, Wi-Fi, audio, Bluetooth, HDMI-CEC, SSH, strefa czasowa, zasilanie oraz kopia zapasowa / przywracanie.

---

## Sterowanie i skróty klawiszowe

| Klawisz | Globalnie | Podczas odtwarzania |
| --- | --- | --- |
| `↑` `↓` `←` `→` | Nawigacja | `←` -10 s / `→` +30 s / `↑↓` rozdziały |
| `Enter` / `OK` | Zatwierdź | Pokaż OSD |
| `Spacja` | Play / Pause *(Desktop)* | Play / Pause |
| `Esc` / `Backspace` | Wstecz | Zatrzymaj odtwarzanie |
| `F2` / `Search` | Wyszukiwanie głosowe | — |
| `F11` / `Alt+Enter` | Pełny ekran *(Desktop)* | Pełny ekran *(Desktop)* |

---

## Kompilacja i uruchamianie

Wymaga **JDK 17** oraz **Android SDK `android-37.1`**.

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

Do lokalnego podpisywania APK utwórz `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`, plik jest w `.gitignore`).

---

## CI/CD (GitHub Actions)

- [`.github/workflows/build.yml`](../../.github/workflows/build.yml): Android APK, Windows `.msi`, Linux `.deb` + testy, macOS `.dmg` oraz publikacja Release dla tagów `v*`.
- [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml): `SferaPlay-RPi-arm64.tar.gz` + `.img.xz` na `ubuntu-24.04-arm`.
- Secrets Androida: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

---

## Lokalizacja danych i cache

| Typ danych | Android | Desktop / Raspberry Pi |
| --- | --- | --- |
| **Pliki offline** | `Android/data/cz.sferaplay/files/Download/SferaPlay/` | `~/Downloads/SferaPlay/` |
| **Cache biblioteki** | `<app cache>/sferaplay_cache/` | `~/.sferaplay/cache/` |
| **Indeks** | `downloads.json` | `downloads.json` |

---

## Architektura projektu

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS · RPi Kiosk)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Ekrany, OSD, OSK, okna, QR"]
    Shared --> I18N["i18n/ — AppLanguage i 9 języków AppStrings"]
    Shared --> State["state/ — SferaAppViewModel"]
    Shared --> Emby["emby/ — klient API, DeviceProfile, LAN failover"]
    Shared --> Voice["voice/ — polecenia głosowe i asystent AI"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + fallback libVLC/mpv · Vosk · LinuxSystemControls"]
```

Główne biblioteki: **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`, **Ktor** `3.6.2`, **Coil 3** `3.3.0`, **Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **MediaMP** `0.6.0`, **vlcj** `4.12.1`, **Vosk** `0.3.45`, **ZXing** `3.6.0`, **NewPipeExtractor** `0.27.2`.

---

## FAQ i rozwiązywanie problemów

- **Błąd Skiko redrawera na starszym GPU Windows:** Uruchom z parametrem `-Dskiko.renderApi=OPENGL`.
- **Fallback `libVLC` nie znajduje VLC:** Zainstaluj 64-bitowe VLC z `videolan.org` lub podaj ścieżkę w **Ustawieniach**.
- **Aktualizator zwraca HTTP 404:** Repozytorium GitHub musi być publiczne i zawierać release z plikami `.sha256`.
- **Brak powiadomień o pobieraniu na Androidzie:** Włącz uprawnienie `POST_NOTIFICATIONS` w ustawieniach systemu.
- **Android Auto pokazuje tylko audio:** Ograniczenie bezpieczeństwa dla kierowcy.
- **Błąd podpisu przy aktualizacji APK:** Raz odinstaluj wersję debug przed instalacją podpisanego release APK.

---

## Licencja

Copyright © 2026 **Zdeněk Klabačka (Veisen)** — na licencji **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**, zobacz [LICENSE](../../LICENSE).
