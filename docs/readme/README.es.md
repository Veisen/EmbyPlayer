<p align="center">
  <img src="../screenshots/home.png" alt="SferaPlay — Pantalla de inicio" width="100%" />
</p>

<p align="center">
  <a href="../../README.md">English</a> |
  <a href="README.cs.md">Čeština</a> |
  <a href="README.sk.md">Slovenčina</a> |
  <a href="README.de.md">Deutsch</a> |
  <a href="README.pl.md">Polski</a> |
  <strong>Español</strong> |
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
  <img alt="Idiomas" src="https://img.shields.io/badge/Idiomas-9-2EA44F" />
  <a href="../../LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/License-GPLv3-blue.svg" /></a>
</p>

Un cliente multiplataforma rápido y moderno para **Emby Server** y **Jellyfin Server**. La interfaz y la lógica compartidas en **Kotlin Multiplatform + Compose Multiplatform** impulsan **Android (teléfono, tableta, Android TV, audio en Android Auto)**, **Escritorio (Windows, Linux, macOS)** y un modo **kiosco Raspberry Pi / Linux** desde una única base de código.

---

## Índice

- [Capturas de pantalla](#capturas-de-pantalla)
- [Funciones principales](#funciones-principales)
- [Idiomas y teclado en pantalla](#idiomas-y-teclado-en-pantalla)
- [Plataformas y motores de reproducción](#plataformas-y-motores-de-reproducción)
- [Reproductor de YouTube integrado](#reproductor-de-youtube-integrado)
- [Actualizador integrado](#actualizador-integrado)
- [Modo kiosco Raspberry Pi / Linux](#modo-kiosco-raspberry-pi--linux)
- [Guía de Cloudflare WAF (acceso remoto con token)](#guía-de-cloudflare-waf-acceso-remoto-con-token)
- [Transferencia de configuración (`SFERACFG:` y código QR)](#transferencia-de-configuración-sferacfg-y-código-qr)
- [Administración del servidor y controles del sistema](#administración-del-servidor-y-controles-del-sistema)
- [Controles y atajos de teclado](#controles-y-atajos-de-teclado)
- [Compilación y ejecución](#compilación-y-ejecución)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Ubicación de datos y caché](#ubicación-de-datos-y-caché)
- [Arquitectura del proyecto](#arquitectura-del-proyecto)
- [Preguntas frecuentes](#preguntas-frecuentes)

---

## Capturas de pantalla

<table>
  <tr>
    <td width="50%"><img src="../screenshots/detail.png" alt="Detalle" width="100%" /><br /><sub><b>Detalle</b> — etiquetas 4K HDR, pistas de audio/subtítulos y capítulos</sub></td>
    <td width="50%"><img src="../screenshots/player.png" alt="Reproductor OSD" width="100%" /><br /><sub><b>Reproductor OSD</b> — Direct Play, passthrough y línea de tiempo</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="../screenshots/settings.png" alt="Ajustes" width="100%" /><br /><sub><b>Ajustes</b> — subtítulos, 9 idiomas y opciones de reproducción</sub></td>
    <td width="50%"><img src="../screenshots/login.png" alt="Inicio de sesión" width="100%" /><br /><sub><b>Inicio de sesión</b> — descubrimiento LAN, URL de Cloudflare y selector de idioma</sub></td>
  </tr>
</table>

---

## Funciones principales

- **Interfaz adaptativa para TV, táctil y ratón** — navegación fluida con D-Pad en Android TV, gestos táctiles (incluido arrastre) en móviles, tabletas y kioscos, y soporte de ratón en escritorio (`Shift` + rueda, flechas `‹`/`›`).
- **Direct Play, Direct Stream y transcodificación** — límite de bitrate, resolución máxima (4K / 1080p / 720p / 480p), HEVC preferido y cambio automático de resolución/frecuencia en TV.
- **Audio Passthrough** — AC-3, E-AC-3, TrueHD, DTS y DTS-HD con fallback PCM multicanal y ajuste de retardo de audio/subtítulos.
- **Series sin interrupciones** — reproducción automática del siguiente episodio **incluso entre temporadas** (`S01E10 → S02E01`) y comprobación opcional **«¿Sigues viendo?»** (por defecto 3.º; `Desactivado` / `2`–`6`) con cuenta atrás de 60 s.
- **Descargas sin conexión con notificaciones** — desde el detalle o el menú contextual, con progreso en la app y en el sistema.
- **Cloudflare WAF + conmutación LAN** — prueba primero la red LAN local (2 s) y cambia automáticamente a la URL remota con `X-SferaPlay-Token`.
- **Búsqueda por voz y asistente de IA** — reconocimiento de Android en móvil/TV y **Vosk** sin conexión en escritorio. Asistente compatible con **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (local)** y APIs compatibles con OpenAI.
- **Launcher de Android TV, asistente digital y botones remapeables** — alias `HOME` (`cz.sferaplay/.HomeLauncherAlias`), cajón de apps, `SferaVoiceInteractionService` (`ACTION_ASSIST` para el botón de micrófono) y mapeo personalizable de botones del mando (incl. `TV` G10, modo captura e intercepción global por Accesibilidad).
- **Clima y GeoIP** — pantalla Open-Meteo con búsqueda de ciudad, °C/°F y superposiciones de hora/fecha/clima en la barra superior, salvapantallas y reproductor.
- **Extras** — MediaSegments (saltar intro/créditos), vista previa en línea de tiempo, velocidad de reproducción, temporizador de apagado, tráilers, listas de reproducción, descarga y estilo de subtítulos, control parental (PIN), caché en disco y pantalla completa sin bordes en Windows.

---

## Idiomas y teclado en pantalla

SferaPlay incluye **9 idiomas** más detección automática del sistema (`AUTO`, inglés como respaldo) con **cambio en vivo sin reiniciar**:

`AUTO` · `EN` (English) · `CS` (Čeština) · `SK` (Slovenčina) · `DE` (Deutsch) · `PL` (Polski) · `ES` (Español) · `FR` (Français) · `UK` (Українська) · `RU` (Русский)

- Selector desplegable en la **pantalla de inicio de sesión** y en **Ajustes**.
- **Teclado en pantalla (`OnScreenKeyboard`)** con cirílico (`UK`, `RU`), diacríticos latinos extendidos (`ñ ...`) y **3 modos**: `AUTO` (detección hotplug USB/BT cada 3 s en Linux/RPi), `ALWAYS`, `NEVER`.

---

## Plataformas y motores de reproducción

| Plataforma | Motor de vídeo / audio | Notas |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad, cambio de resolución/Hz, Audio Passthrough |
| **Android teléfono / tableta** | Media3 / ExoPlayer + `nextlib-media3ext` | Interfaz táctil, PiP, `POST_NOTIFICATIONS` |
| **Android Auto** | `SferaMediaLibraryService` (Media3) | **Solo audio** (música, audiolibros, pódcasts) |
| **Windows / Linux / macOS** | **libmpv** incluido (`MediaMP`) + fallback `libVLC` / `mpv` | D3D11VA / VideoToolbox / VAAPI, cabeceras Cloudflare nativas, pantalla completa en Windows |
| **Raspberry Pi / Linux Kiosk** | **libmpv** incluido (`MediaMP`) arm64/x64 | Lanzador kiosco, HDMI-CEC, táctil, configuración inicial offline, OTA |

---

## Reproductor de YouTube integrado

Basado en **NewPipeExtractor**: Tendencias, Búsqueda, Canales, Listas, Suscripciones, Historial, **SponsorBlock**, **Ocultar Shorts** e inicio de sesión **Google OAuth 2.0 Device Flow / QR**.

---

## Actualizador integrado

Actualizaciones con **verificación SHA-256** y mensajes de error claros:
- **Windows:** `.msi`
- **Linux Desktop:** `.deb` mediante `pkexec`
- **Raspberry Pi Kiosk:** `.tar.gz` mediante [`rpi/sferaplay-update.sh`](../../rpi/sferaplay-update.sh)
- **Android:** `.apk` mediante el instalador del sistema

---

## Modo kiosco Raspberry Pi / Linux

Scripts en [`rpi/`](../../rpi/):
- [`rpi/build-image.sh`](../../rpi/build-image.sh) y [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml) — imagen Raspberry Pi OS Lite (arm64).
- [`rpi/install-on-linux.sh`](../../rpi/install-on-linux.sh) y [`rpi/install-on-rpi.sh`](../../rpi/install-on-rpi.sh) — instalación en sistemas existentes.
- [`rpi/sferaplay-kiosk.sh`](../../rpi/sferaplay-kiosk.sh) y [`rpi/sferaplay-cec.py`](../../rpi/sferaplay-cec.py) — kiosco y HDMI-CEC.
- [`rpi/sferaplay.conf.example`](../../rpi/sferaplay.conf.example) → `/boot/firmware/sferaplay.conf` (aplicado por [`rpi/sferaplay-firstboot.sh`](../../rpi/sferaplay-firstboot.sh) y renombrado a `sferaplay.conf.applied` sin contraseñas).
- Wi-Fi antes de iniciar sesión, desplazamiento táctil, [`rpi/sudoers-sferaplay`](../../rpi/sudoers-sferaplay) y [`rpi/50-sferaplay-nm.rules`](../../rpi/50-sferaplay-nm.rules). Más detalles en [`rpi/README.md`](../../rpi/README.md).

---

## Guía de Cloudflare WAF (acceso remoto con token)

<p align="center">
  <img src="../architecture-cf.svg" alt="LAN → Cloudflare WAF → Emby Server" width="100%" />
</p>

1. Crea un **Cloudflare Tunnel (`cloudflared`)** apuntando `emby.dominio.com` → `HTTP` → `192.168.1.50:8096`.
2. En SferaPlay introduce la URL remota y `X-SferaPlay-Token`, pulsa **Generar** y **Copiar regla CF WAF**.
3. En **Cloudflare Dashboard → Security → WAF → Custom rules** crea una regla **Block**:

   ```text
   (http.host eq "emby.dominio.com") and not any(http.request.headers["x-sferaplay-token"][*] eq "<TU_TOKEN>")
   ```

4. La app prueba primero la LAN local (2 s) y cambia automáticamente a Cloudflare fuera de casa.

---

## Transferencia de configuración (`SFERACFG:` y código QR)

En **Ajustes → Servidor Emby conectado y acceso remoto**, escanea el **código QR** o copia el código **`SFERACFG:`** para importarlo en otro dispositivo. *Trátalo como una contraseña.*

---

## Administración del servidor y controles del sistema

- **Administración Emby:** información del servidor, sesiones activas, tareas, bibliotecas, usuarios y registros.
- **Controles del sistema (Linux / RPi):** pantalla, Wi-Fi, audio, Bluetooth, HDMI-CEC, SSH, zona horaria, energía y copia/restauración.

---

## Controles y atajos de teclado

| Tecla | Global | Durante reproducción |
| --- | --- | --- |
| `↑` `↓` `←` `→` | Navegación | `←` -10 s / `→` +30 s / `↑↓` capítulos |
| `Enter` / `OK` | Confirmar | Mostrar OSD |
| `Espacio` | Reproducir / Pausa *(Escritorio)* | Reproducir / Pausa |
| `Esc` / `Backspace` | Atrás | Detener reproducción |
| `F2` / `Search` | Búsqueda por voz | — |
| `F11` / `Alt+Enter` | Pantalla completa *(Escritorio)* | Pantalla completa *(Escritorio)* |

---

## Compilación y ejecución

Requiere **JDK 17** y **Android SDK `android-37.1`**.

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

Para firmar APK localmente, crea `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`, incluido en `.gitignore`).

---

## CI/CD (GitHub Actions)

- [`.github/workflows/build.yml`](../../.github/workflows/build.yml): APK Android, `.msi` Windows, `.deb` Linux + tests, `.dmg` macOS y GitHub Release en tags `v*`.
- [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml): `SferaPlay-RPi-arm64.tar.gz` + `.img.xz` en `ubuntu-24.04-arm`.
- Secrets de Android: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

---

## Ubicación de datos y caché

| Tipo de datos | Android | Escritorio / Raspberry Pi |
| --- | --- | --- |
| **Descargas offline** | `Android/data/cz.sferaplay/files/Download/SferaPlay/` | `~/Downloads/SferaPlay/` |
| **Caché de biblioteca** | `<app cache>/sferaplay_cache/` | `~/.sferaplay/cache/` |
| **Índice** | `downloads.json` | `downloads.json` |

---

## Arquitectura del proyecto

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS · RPi Kiosk)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Pantallas, OSD, OSK, diálogos, QR"]
    Shared --> I18N["i18n/ — AppLanguage y 9 idiomas AppStrings"]
    Shared --> State["state/ — SferaAppViewModel"]
    Shared --> Emby["emby/ — Cliente API, DeviceProfile, LAN failover"]
    Shared --> Voice["voice/ — Comandos de voz y asistente IA"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + fallback libVLC/mpv · Vosk · LinuxSystemControls"]
```

Librerías clave: **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`, **Ktor** `3.6.2`, **Coil 3** `3.3.0`, **Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **MediaMP** `0.6.0`, **vlcj** `4.12.1`, **Vosk** `0.3.45`, **ZXing** `3.6.0`, **NewPipeExtractor** `0.27.2`.

---

## Preguntas frecuentes

- **Error de Skiko redrawer en GPU antigua de Windows:** Inicia con `-Dskiko.renderApi=OPENGL`.
- **El fallback `libVLC` no encuentra VLC:** Instala VLC de 64 bits desde `videolan.org` o define la ruta en **Ajustes**.
- **El actualizador devuelve HTTP 404:** El repositorio de GitHub debe ser público y tener un release con archivos `.sha256`.
- **Sin notificaciones de descarga en Android:** Activa `POST_NOTIFICATIONS` en los ajustes del sistema.
- **Android Auto solo muestra audio:** Restricción de seguridad vial de Android Auto.
- **Error de firma al actualizar APK:** Desinstala la versión debug una vez antes de instalar el APK release firmado.

---

## Licencia

Copyright © 2026 **Zdeněk Klabačka (Veisen)** — bajo la **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**, ver [LICENSE](../../LICENSE).
