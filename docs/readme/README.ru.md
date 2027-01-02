<p align="center">
  <img src="../screenshots/home.png" alt="SferaPlay — Главный экран" width="100%" />
</p>

<p align="center">
  <a href="../../README.md">English</a> |
  <a href="README.cs.md">Čeština</a> |
  <a href="README.sk.md">Slovenčina</a> |
  <a href="README.de.md">Deutsch</a> |
  <a href="README.pl.md">Polski</a> |
  <a href="README.es.md">Español</a> |
  <a href="README.fr.md">Français</a> |
  <a href="README.uk.md">Українська</a> |
  <strong>Русский</strong>
</p>

<p align="center">
  <img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin_Multiplatform-2.5.0-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Compose Multiplatform" src="https://img.shields.io/badge/Compose_Multiplatform-1.13.0-12B5E5?logo=jetpackcompose&logoColor=white" />
  <img alt="Android" src="https://img.shields.io/badge/Android-API_30%2B_(Compile_37.1)-3DDC84?logo=android&logoColor=white" />
  <img alt="Desktop" src="https://img.shields.io/badge/Desktop-Windows_%7C_Linux_%7C_macOS-0B85C4" />
  <img alt="Raspberry Pi Kiosk" src="https://img.shields.io/badge/Raspberry_Pi-Kiosk_arm64-C51A4A?logo=raspberrypi&logoColor=white" />
  <img alt="JDK 17" src="https://img.shields.io/badge/JDK-17-orange" />
  <img alt="Языки" src="https://img.shields.io/badge/%D0%AF%D0%B7%D1%8B%D0%BA%D0%B8-9-2EA44F" />
  <a href="../../LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/License-GPLv3-blue.svg" /></a>
</p>

Быстрый, современный мультиплатформенный клиент для **Emby Server** и **Jellyfin Server**. Общий интерфейс и логика на **Kotlin Multiplatform + Compose Multiplatform** работают на **Android (телефон, планшет, Android TV, аудио в Android Auto)**, **Desktop (Windows, Linux, macOS)** и в режиме **киоска Raspberry Pi / Linux** из единой кодовой базы.

---

## Содержание

- [Скриншоты](#скриншоты)
- [Основные возможности](#основные-возможности)
- [Языки и экранная клавиатура](#языки-и-экранная-клавиатура)
- [Платформы и движки воспроизведения](#платформы-и-движки-воспроизведения)
- [Встроенный YouTube-плеер](#встроенный-youtube-плеер)
- [Самообновление в приложении](#самообновление-в-приложении)
- [Режим киоска Raspberry Pi / Linux](#режим-киоска-raspberry-pi--linux)
- [Cloudflare WAF (удалённый доступ со своим токеном)](#cloudflare-waf-удалённый-доступ-со-своим-токеном)
- [Перенос конфигурации (`SFERACFG:` и QR-код)](#перенос-конфигурации-sferacfg-и-qr-код)
- [Администрирование сервера и системные настройки](#администрирование-сервера-и-системные-настройки)
- [Управление и горячие клавиши](#управление-и-горячие-клавиши)
- [Сборка и запуск](#сборка-и-запуск)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Расположение данных и кэша](#расположение-данных-и-кэша)
- [Архитектура проекта](#архитектура-проекта)
- [Частые вопросы (FAQ)](#частые-вопросы-faq)

---

## Скриншоты

<table>
  <tr>
    <td width="50%"><img src="../screenshots/detail.png" alt="Карточка медиа" width="100%" /><br /><sub><b>Детали</b> — значки 4K HDR, аудиодорожки, субтитры и главы</sub></td>
    <td width="50%"><img src="../screenshots/player.png" alt="Плеер OSD" width="100%" /><br /><sub><b>Плеер OSD</b> — Direct Play, passthrough и шкала времени</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="../screenshots/settings.png" alt="Настройки" width="100%" /><br /><sub><b>Настройки</b> — субтитры, 9 языков интерфейса и параметры воспроизведения</sub></td>
    <td width="50%"><img src="../screenshots/login.png" alt="Вход" width="100%" /><br /><sub><b>Вход</b> — поиск в LAN, URL Cloudflare и выбор языка</sub></td>
  </tr>
</table>

---

## Основные возможности

- **Адаптивный интерфейс для ТВ, сенсора и мыши** — плавная навигация D-Pad на Android TV, сенсорные жесты (включая прокрутку перетаскиванием) на телефонах/планшетах/киосках и поддержка мыши на ПК (`Shift` + колесо, стрелки `‹`/`›`).
- **Direct Play, Direct Stream и транскодирование** — лимит битрейта, макс. разрешение (4K / 1080p / 720p / 480p), приоритет HEVC и автопереключение разрешения/частоты ТВ.
- **Audio Passthrough** — AC-3, E-AC-3, TrueHD, DTS и DTS-HD с опциональным PCM fallback и настройкой задержки аудио/субтитров.
- **Удобный просмотр сериалов** — автовоспроизведение следующей серии **даже между сезонами** (`S01E10 → S02E01`) и опциональная проверка **«Вы ещё смотрите?»** (по умолчанию 3-я; `Выключено` / `2`–`6`) с отсчётом 60 с.
- **Офлайн-загрузки с уведомлениями** — из деталей и контекстного меню, с прогрессом в приложении и в ОС.
- **Cloudflare WAF + LAN failover** — сначала проверяет локальную сеть (2 с), а вне дома автоматически переключается на удалённый URL с заголовком `X-SferaPlay-Token`.
- **Голосовой поиск и ИИ-ассистент** — системное распознавание Android и офлайн **Vosk** на ПК. Ассистент поддерживает **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (локально)** и свои OpenAI-совместимые API.
- **Лаунчер Android TV, цифровой ассистент и переназначение кнопок** — алиас `HOME` (`cz.sferaplay/.HomeLauncherAlias`), список приложений, `SferaVoiceInteractionService` (`ACTION_ASSIST` для кнопки микрофона) и настройка кнопок пульта (включая G10 `TV`, режим захвата и глобальный перехват через Спец. возможности).
- **Погода и GeoIP** — экран Open-Meteo с поиском города, °C/°F и оверлеями часов/даты/погоды в верхней панели, заставке и плеере.
- **Дополнительно** — MediaSegments (пропуск заставки и титров), превью на шкале времени, скорость воспроизведения, таймер сна, трейлеры, плейлисты, загрузка и стилизация субтитров, родительский PIN, дисковый кэш библиотеки и безрамочный полноэкранный режим на Windows.

---

## Языки и экранная клавиатура

SferaPlay поддерживает **9 встроенных языков** и автоопределение системы (`AUTO`, резервный — английский) с **мгновенным переключением без перезапуска**:

`AUTO` · `EN` (English) · `CS` (Čeština) · `SK` (Slovenčina) · `DE` (Deutsch) · `PL` (Polski) · `ES` (Español) · `FR` (Français) · `UK` (Українська) · `RU` (Русский)

- Переключение в выпадающем меню на **экране входа** или в **Настройках**.
- **Экранная клавиатура (`OnScreenKeyboard`)** имеет **русскую кириллицу** (`АБВ`, `ы`, `э`, `ё`, `ъ`), украинскую кириллицу, расширенную латиницу и **3 режима**: `AUTO` (hotplug-проверка USB/BT клавиатур каждые 3 с на Linux/RPi), `ALWAYS`, `NEVER`.

---

## Платформы и движки воспроизведения

| Платформа | Видео/аудио движок | Примечания |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad, переключение разрешения/Гц, Audio Passthrough |
| **Android телефон / планшет** | Media3 / ExoPlayer + `nextlib-media3ext` | Сенсорный интерфейс, PiP, `POST_NOTIFICATIONS` |
| **Android Auto** | `SferaMediaLibraryService` (Media3) | **Только аудио** (музыка, аудиокниги, подкасты) |
| **Windows / Linux / macOS** | Встроенный **libmpv** (`MediaMP`) + fallback `libVLC` / `mpv` | D3D11VA / VideoToolbox / VAAPI, нативные заголовки Cloudflare, полный экран Windows |
| **Raspberry Pi / Linux Kiosk** | Встроенный **libmpv** (`MediaMP`) arm64/x64 | Лаунчер киоска, HDMI-CEC, сенсор, офлайн-конфиг, OTA |

---

## Встроенный YouTube-плеер

На базе **NewPipeExtractor**: Тренды, Поиск, Каналы, Плейлисты, Подписки, История, **SponsorBlock**, **Скрыть Shorts** и вход через **Google OAuth 2.0 Device Flow / QR**.

---

## Самообновление в приложении

Обновления с **проверкой SHA-256** и понятными сообщениями об ошибках:
- **Windows:** `.msi`
- **Linux Desktop:** `.deb` через `pkexec`
- **Raspberry Pi Kiosk:** `.tar.gz` через [`rpi/sferaplay-update.sh`](../../rpi/sferaplay-update.sh)
- **Android:** `.apk` через системный установщик

---

## Режим киоска Raspberry Pi / Linux

Скрипты в [`rpi/`](../../rpi/):
- [`rpi/build-image.sh`](../../rpi/build-image.sh) и [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml) — образ Raspberry Pi OS Lite (arm64).
- [`rpi/install-on-linux.sh`](../../rpi/install-on-linux.sh) и [`rpi/install-on-rpi.sh`](../../rpi/install-on-rpi.sh) — установка на существующий Linux.
- [`rpi/sferaplay-kiosk.sh`](../../rpi/sferaplay-kiosk.sh) и [`rpi/sferaplay-cec.py`](../../rpi/sferaplay-cec.py) — киоск и HDMI-CEC.
- [`rpi/sferaplay.conf.example`](../../rpi/sferaplay.conf.example) → `/boot/firmware/sferaplay.conf` (применяется [`rpi/sferaplay-firstboot.sh`](../../rpi/sferaplay-firstboot.sh) и заменяется на `sferaplay.conf.applied` без паролей).
- Настройка Wi-Fi до входа, сенсорная прокрутка, [`rpi/sudoers-sferaplay`](../../rpi/sudoers-sferaplay) и [`rpi/50-sferaplay-nm.rules`](../../rpi/50-sferaplay-nm.rules). Подробнее в [`rpi/README.md`](../../rpi/README.md).

---

## Cloudflare WAF (удалённый доступ со своим токеном)

<p align="center">
  <img src="../architecture-cf.svg" alt="LAN → Cloudflare WAF → Emby Server" width="100%" />
</p>

1. Создайте **Cloudflare Tunnel (`cloudflared`)** с маршрутом `emby.domain.ru` → `HTTP` → `192.168.1.50:8096`.
2. В SferaPlay укажите удалённый URL и заголовок `X-SferaPlay-Token`, нажмите **Сгенерировать** и **Копировать правило CF WAF**.
3. В **Cloudflare Dashboard → Security → WAF → Custom rules** создайте правило **Block**:

   ```text
   (http.host eq "emby.domain.ru") and not any(http.request.headers["x-sferaplay-token"][*] eq "<ВАШ_ТОКЕН>")
   ```

4. Приложение сначала проверяет локальную LAN (2 с), а вне дома использует Cloudflare.

---

## Перенос конфигурации (`SFERACFG:` и QR-код)

В **Настройках → Подключённый сервер Emby и удалённый доступ** отсканируйте **QR-код** или скопируйте строку **`SFERACFG:`** и импортируйте на другом устройстве. *Относитесь к нему как к паролю.*

---

## Администрирование сервера и системные настройки

- **Администрирование Emby:** информация о сервере, активные сессии, задачи, библиотеки, пользователи и логи.
- **Системные настройки (Linux / RPi):** дисплей, Wi-Fi, аудио, Bluetooth, HDMI-CEC, SSH, часовой пояс, питание и резервная копия / восстановление.

---

## Управление и горячие клавиши

| Клавиша | Глобально | Во время воспроизведения |
| --- | --- | --- |
| `↑` `↓` `←` `→` | Навигация | `←` -10 с / `→` +30 с / `↑↓` главы |
| `Enter` / `OK` | Подтвердить | Показать OSD |
| `Пробел` | Пауза / Воспроизведение *(ПК)* | Пауза / Воспроизведение |
| `Esc` / `Backspace` | Назад | Остановить воспроизведение |
| `F2` / `Search` | Голосовой поиск | — |
| `F11` / `Alt+Enter` | Полный экран *(ПК)* | Полный экран *(ПК)* |

---

## Сборка и запуск

Требуются **JDK 17** и **Android SDK `android-37.1`**.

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

Для локальной подписи APK создайте `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`, в `.gitignore`).

---

## CI/CD (GitHub Actions)

- [`.github/workflows/build.yml`](../../.github/workflows/build.yml): Android APK, Windows `.msi`, Linux `.deb` + тесты, macOS `.dmg` и GitHub Release для тегов `v*`.
- [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml): `SferaPlay-RPi-arm64.tar.gz` + `.img.xz` на `ubuntu-24.04-arm`.
- Secrets Android: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

---

## Расположение данных и кэша

| Тип данных | Android | Desktop / Raspberry Pi |
| --- | --- | --- |
| **Офлайн-загрузки** | `Android/data/cz.sferaplay/files/Download/SferaPlay/` | `~/Downloads/SferaPlay/` |
| **Кэш библиотеки** | `<app cache>/sferaplay_cache/` | `~/.sferaplay/cache/` |
| **Индекс** | `downloads.json` | `downloads.json` |

---

## Архитектура проекта

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS · RPi Kiosk)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Экраны, OSD, OSK, диалоги, QR"]
    Shared --> I18N["i18n/ — AppLanguage и 9 языков AppStrings"]
    Shared --> State["state/ — SferaAppViewModel"]
    Shared --> Emby["emby/ — API клиент, DeviceProfile, LAN failover"]
    Shared --> Voice["voice/ — Голосовые команды и ИИ-ассистент"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + fallback libVLC/mpv · Vosk · LinuxSystemControls"]
```

Ключевые библиотеки: **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`, **Ktor** `3.6.2`, **Coil 3** `3.3.0`, **Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **MediaMP** `0.6.0`, **vlcj** `4.12.1`, **Vosk** `0.3.45`, **ZXing** `3.6.0`, **NewPipeExtractor** `0.27.2`.

---

## Частые вопросы (FAQ)

- **Ошибка Skiko redrawer на старом GPU Windows:** Запустите с параметром `-Dskiko.renderApi=OPENGL`.
- **Fallback `libVLC` не находит VLC:** Установите 64-битный VLC с `videolan.org` или укажите путь в **Настройках**.
- **Обновление возвращает HTTP 404:** Репозиторий GitHub должен быть публичным и содержать релиз с файлами `.sha256`.
- **Нет уведомлений о загрузке на Android:** Включите `POST_NOTIFICATIONS` в системных настройках.
- **Android Auto показывает только аудио:** Ограничение безопасности для водителя.
- **Ошибка подписи при обновлении APK:** Один раз удалите debug-сборку перед установкой подписанного release APK.

---

## Лицензия

Copyright © 2026 **Zdeněk Klabačka (Veisen)** — под лицензией **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**, см. [LICENSE](../../LICENSE).
