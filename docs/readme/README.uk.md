<p align="center">
  <img src="../screenshots/home.png" alt="SferaPlay — Головний екран" width="100%" />
</p>

<p align="center">
  <a href="../../README.md">English</a> |
  <a href="README.cs.md">Čeština</a> |
  <a href="README.sk.md">Slovenčina</a> |
  <a href="README.de.md">Deutsch</a> |
  <a href="README.pl.md">Polski</a> |
  <a href="README.es.md">Español</a> |
  <a href="README.fr.md">Français</a> |
  <strong>Українська</strong> |
  <a href="README.ru.md">Русский</a>
</p>

<p align="center">
  <img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin_Multiplatform-2.5.0-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Compose Multiplatform" src="https://img.shields.io/badge/Compose_Multiplatform-1.13.0-12B5E5?logo=jetpackcompose&logoColor=white" />
  <img alt="Android" src="https://img.shields.io/badge/Android-API_30%2B_(Compile_37.1)-3DDC84?logo=android&logoColor=white" />
  <img alt="Desktop" src="https://img.shields.io/badge/Desktop-Windows_%7C_Linux_%7C_macOS-0B85C4" />
  <img alt="Raspberry Pi Kiosk" src="https://img.shields.io/badge/Raspberry_Pi-Kiosk_arm64-C51A4A?logo=raspberrypi&logoColor=white" />
  <img alt="JDK 17" src="https://img.shields.io/badge/JDK-17-orange" />
  <img alt="Мови" src="https://img.shields.io/badge/%D0%9C%D0%BE%D0%B2%D0%B8-9-2EA44F" />
  <a href="../../LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/License-GPLv3-blue.svg" /></a>
</p>

Швидкий, сучасний мультиплатформний клієнт для **Emby Server** та **Jellyfin Server**. Спільний інтерфейс і логіка на **Kotlin Multiplatform + Compose Multiplatform** працюють на **Android (телефон, планшет, Android TV, аудіо в Android Auto)**, **Desktop (Windows, Linux, macOS)** та в режимі **кіоску Raspberry Pi / Linux** з єдиної кодової бази.

---

## Зміст

- [Скріншоти](#скріншоти)
- [Основні можливості](#основні-можливості)
- [Мови та екранна клавіатура](#мови-та-екранна-клавіатура)
- [Платформи та рушії відтворення](#платформи-та-рушії-відтворення)
- [Вбудований YouTube-плеєр](#вбудований-youtube-плеєр)
- [Самооновлення в додатку](#самооновлення-в-додатку)
- [Режим кіоску Raspberry Pi / Linux](#режим-кіоску-raspberry-pi--linux)
- [Cloudflare WAF (віддалений доступ з власним токеном)](#cloudflare-waf-віддалений-доступ-з-власним-токеном)
- [Перенесення конфігурації (`SFERACFG:` і QR-код)](#перенесення-конфігурації-sferacfg-і-qr-код)
- [Адміністрування сервера та системні налаштування](#адміністрування-сервера-та-системні-налаштування)
- [Керування та гарячі клавіші](#керування-та-гарячі-клавіші)
- [Збірка та запуск](#збірка-та-запуск)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Розташування даних та кешу](#розташування-даних-та-кешу)
- [Архітектура проєкту](#архітектура-проєкту)
- [Часті питання (FAQ)](#часті-питання-faq)

---

## Скріншоти

<table>
  <tr>
    <td width="50%"><img src="../screenshots/detail.png" alt="Деталі медіа" width="100%" /><br /><sub><b>Деталі</b> — значки 4K HDR, аудіодоріжки, субтитри та розділи</sub></td>
    <td width="50%"><img src="../screenshots/player.png" alt="Плеєр OSD" width="100%" /><br /><sub><b>Плеєр OSD</b> — Direct Play, passthrough і шкала часу</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="../screenshots/settings.png" alt="Налаштування" width="100%" /><br /><sub><b>Налаштування</b> — субтитри, 9 мов інтерфейсу та параметри відтворення</sub></td>
    <td width="50%"><img src="../screenshots/login.png" alt="Вхід" width="100%" /><br /><sub><b>Вхід</b> — пошук у LAN, URL Cloudflare і вибір мови</sub></td>
  </tr>
</table>

---

## Основні можливості

- **Адаптивний інтерфейс для ТБ, сенсора й миші** — плавна навігація D-Pad на Android TV, сенсорні жести (включно з прокруткою перетягуванням) на телефонах/планшетах/кіосках і підтримка миші на ПК (`Shift` + колесо, стрілки `‹`/`›`).
- **Direct Play, Direct Stream та транскодування** — ліміт бітрейту, макс. роздільна здатність (4K / 1080p / 720p / 480p), пріоритет HEVC та автоперемикання роздільної здатності/частоти ТБ.
- **Audio Passthrough** — AC-3, E-AC-3, TrueHD, DTS та DTS-HD з опційним PCM fallback і налаштуванням затримки аудіо/субтитрів.
- **Зручний перегляд серіалів** — автовідтворення наступної серії **навіть між сезонами** (`S01E10 → S02E01`) та опційна перевірка **«Ви ще дивитесь?»** (типово 3-тя; `Вимкнено` / `2`–`6`) з відліком 60 с.
- **Офлайн-завантаження зі сповіщеннями** — із деталей або контекстного меню, з прогресом у додатку та в ОС.
- **Cloudflare WAF + LAN failover** — спочатку перевіряє локальну мережу (2 с), а поза домом автоматично перемикається на віддалену URL із заголовком `X-SferaPlay-Token`.
- **Голосовий пошук та ШІ-асистент** — системне розпізнавання Android та офлайн **Vosk** на ПК. Асистент підтримує **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (локально)** і власні OpenAI-сумісні API.
- **Лаунчер Android TV, цифровий асистент і перепризначення кнопок** — аліас `HOME` (`cz.sferaplay/.HomeLauncherAlias`), список додатків, `SferaVoiceInteractionService` (`ACTION_ASSIST` для кнопки мікрофона) та налаштування кнопок пульта (зокрема G10 `TV`, режим захоплення та глобальне перехоплення через Спец. можливості).
- **Погода й GeoIP** — екран Open-Meteo із пошуком міста, °C/°F та оверлеями годинника/дати/погоди у верхній панелі, заставці й плеєрі.
- **Додатково** — MediaSegments (пропуск заставки й титрів), прев'ю на шкалі часу, швидкість відтворення, таймер сну, трейлери, плейлисти, завантаження та стилізація субтитрів, батьківський PIN, дисковий кеш бібліотеки та повноекранний режим без рамок на Windows.

---

## Мови та екранна клавіатура

SferaPlay підтримує **9 вбудованих мов** і автовизначення системи (`AUTO`, резервна — англійська) з **миттєвим перемиканням без перезапуску**:

`AUTO` · `EN` (English) · `CS` (Čeština) · `SK` (Slovenčina) · `DE` (Deutsch) · `PL` (Polski) · `ES` (Español) · `FR` (Français) · `UK` (Українська) · `RU` (Русский)

- Перемикання у випадному меню на **екрані входу** або в **Налаштуваннях**.
- **Екранна клавіатура (`OnScreenKeyboard`)** має **українську кирилицю** (`АБВ`, `і`, `ї`, `є`, `ґ`), російську кирилицю, розширену латиницю та **3 режими**: `AUTO` (hotplug-перевірка USB/BT клавіатур кожні 3 с на Linux/RPi), `ALWAYS`, `NEVER`.

---

## Платформи та рушії відтворення

| Платформа | Відео/аудіо рушій | Примітки |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad, перемикання роздільної здатності/Гц, Audio Passthrough |
| **Android телефон / планшет** | Media3 / ExoPlayer + `nextlib-media3ext` | Сенсорний інтерфейс, PiP, `POST_NOTIFICATIONS` |
| **Android Auto** | `SferaMediaLibraryService` (Media3) | **Тільки аудіо** (музика, аудіокниги, подкасти) |
| **Windows / Linux / macOS** | Вбудований **libmpv** (`MediaMP`) + fallback `libVLC` / `mpv` | D3D11VA / VideoToolbox / VAAPI, нативні заголовки Cloudflare, повний екран Windows |
| **Raspberry Pi / Linux Kiosk** | Вбудований **libmpv** (`MediaMP`) arm64/x64 | Лаунчер кіоску, HDMI-CEC, сенсор, офлайн-конфіг, OTA |

---

## Вбудований YouTube-плеєр

На базі **NewPipeExtractor**: Тренди, Пошук, Канали, Плейлисти, Підписки, Історія, **SponsorBlock**, **Приховати Shorts** та вхід через **Google OAuth 2.0 Device Flow / QR**.

---

## Самооновлення в додатку

Оновлення з **перевіркою SHA-256** і зрозумілими повідомленнями про помилки:
- **Windows:** `.msi`
- **Linux Desktop:** `.deb` через `pkexec`
- **Raspberry Pi Kiosk:** `.tar.gz` через [`rpi/sferaplay-update.sh`](../../rpi/sferaplay-update.sh)
- **Android:** `.apk` через системний інсталятор

---

## Режим кіоску Raspberry Pi / Linux

Скрипти в [`rpi/`](../../rpi/):
- [`rpi/build-image.sh`](../../rpi/build-image.sh) та [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml) — образ Raspberry Pi OS Lite (arm64).
- [`rpi/install-on-linux.sh`](../../rpi/install-on-linux.sh) та [`rpi/install-on-rpi.sh`](../../rpi/install-on-rpi.sh) — інсталяція на наявний Linux.
- [`rpi/sferaplay-kiosk.sh`](../../rpi/sferaplay-kiosk.sh) і [`rpi/sferaplay-cec.py`](../../rpi/sferaplay-cec.py) — кіоск і HDMI-CEC.
- [`rpi/sferaplay.conf.example`](../../rpi/sferaplay.conf.example) → `/boot/firmware/sferaplay.conf` (застосовується [`rpi/sferaplay-firstboot.sh`](../../rpi/sferaplay-firstboot.sh) і замінюється на `sferaplay.conf.applied` без паролів).
- Налаштування Wi-Fi до входу, сенсорне прокручування, [`rpi/sudoers-sferaplay`](../../rpi/sudoers-sferaplay) та [`rpi/50-sferaplay-nm.rules`](../../rpi/50-sferaplay-nm.rules). Детальніше в [`rpi/README.md`](../../rpi/README.md).

---

## Cloudflare WAF (віддалений доступ з власним токеном)

<p align="center">
  <img src="../architecture-cf.svg" alt="LAN → Cloudflare WAF → Emby Server" width="100%" />
</p>

1. Створіть **Cloudflare Tunnel (`cloudflared`)** із маршрутом `emby.domain.ua` → `HTTP` → `192.168.1.50:8096`.
2. В SferaPlay вкажіть віддалений URL і заголовок `X-SferaPlay-Token`, натисніть **Згенерувати** та **Копіювати правило CF WAF**.
3. У **Cloudflare Dashboard → Security → WAF → Custom rules** створіть правило **Block**:

   ```text
   (http.host eq "emby.domain.ua") and not any(http.request.headers["x-sferaplay-token"][*] eq "<ВАШ_ТОКЕН>")
   ```

4. Додаток спочатку перевіряє локальну LAN (2 с), а поза домом використовує Cloudflare.

---

## Перенесення конфігурації (`SFERACFG:` і QR-код)

У **Налаштуваннях → Підключений Emby сервер і віддалений доступ** відскануйте **QR-код** або скопіюйте рядок **`SFERACFG:`** і імпортуйте на іншому пристрої. *Ставтеся до нього як до пароля.*

---

## Адміністрування сервера та системні налаштування

- **Адміністрування Emby:** інформація про сервер, активні сесії, завдання, бібліотеки, користувачі та логи.
- **Системні налаштування (Linux / RPi):** дисплей, Wi-Fi, аудіо, Bluetooth, HDMI-CEC, SSH, часовий пояс, живлення та резервна копія / відновлення.

---

## Керування та гарячі клавіші

| Клавіша | Глобально | Під час відтворення |
| --- | --- | --- |
| `↑` `↓` `←` `→` | Навігація | `←` -10 с / `→` +30 с / `↑↓` розділи |
| `Enter` / `OK` | Підтвердити | Показати OSD |
| `Пробіл` | Пауза / Відтворення *(ПК)* | Пауза / Відтворення |
| `Esc` / `Backspace` | Назад | Зупинити відтворення |
| `F2` / `Search` | Голосовий пошук | — |
| `F11` / `Alt+Enter` | Повний екран *(ПК)* | Повний екран *(ПК)* |

---

## Збірка та запуск

Потрібні **JDK 17** і **Android SDK `android-37.1`**.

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

Для локального підпису APK створіть `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`, у `.gitignore`).

---

## CI/CD (GitHub Actions)

- [`.github/workflows/build.yml`](../../.github/workflows/build.yml): Android APK, Windows `.msi`, Linux `.deb` + тести, macOS `.dmg` та GitHub Release для тегів `v*`.
- [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml): `SferaPlay-RPi-arm64.tar.gz` + `.img.xz` на `ubuntu-24.04-arm`.
- Secrets Android: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

---

## Розташування даних та кешу

| Тип даних | Android | Desktop / Raspberry Pi |
| --- | --- | --- |
| **Офлайн-завантаження** | `Android/data/cz.sferaplay/files/Download/SferaPlay/` | `~/Downloads/SferaPlay/` |
| **Кеш бібліотеки** | `<app cache>/sferaplay_cache/` | `~/.sferaplay/cache/` |
| **Індекс** | `downloads.json` | `downloads.json` |

---

## Архітектура проєкту

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS · RPi Kiosk)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Екрани, OSD, OSK, діалоги, QR"]
    Shared --> I18N["i18n/ — AppLanguage і 9 мов AppStrings"]
    Shared --> State["state/ — SferaAppViewModel"]
    Shared --> Emby["emby/ — API клієнт, DeviceProfile, LAN failover"]
    Shared --> Voice["voice/ — Голосові команди й ШІ-асистент"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + fallback libVLC/mpv · Vosk · LinuxSystemControls"]
```

Ключові бібліотеки: **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`, **Ktor** `3.6.2`, **Coil 3** `3.3.0`, **Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **MediaMP** `0.6.0`, **vlcj** `4.12.1`, **Vosk** `0.3.45`, **ZXing** `3.6.0`, **NewPipeExtractor** `0.27.2`.

---

## Часті питання (FAQ)

- **Помилка Skiko redrawer на старому GPU Windows:** Запустіть із параметром `-Dskiko.renderApi=OPENGL`.
- **Fallback `libVLC` не знаходить VLC:** Встановіть 64-бітний VLC з `videolan.org` або вкажіть шлях у **Налаштуваннях**.
- **Оновлення повертає HTTP 404:** Репозиторій GitHub має бути публічним і містити реліз із файлами `.sha256`.
- **Немає сповіщень про завантаження на Android:** Увімкніть `POST_NOTIFICATIONS` у системних налаштуваннях.
- **Android Auto показує лише аудіо:** Обмеження безпеки для водія.
- **Помилка підпису під час оновлення APK:** Один раз видаліть debug-збірку перед встановленням підписаного release APK.

---

## Ліцензія

Copyright © 2026 **Zdeněk Klabačka (Veisen)** — за ліцензією **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**, див. [LICENSE](../../LICENSE).
