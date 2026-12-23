<p align="center">
  <img src="docs/banner.svg" alt="EmbyPlayer — multiplatformní klient pro Emby" width="100%" />
</p>

<p align="center">
  <img alt="Kotlin Multiplatform" src="https://img.shields.io/badge/Kotlin_Multiplatform-2.5.0-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="Compose Multiplatform" src="https://img.shields.io/badge/Compose_Multiplatform-1.13.0-12B5E5?logo=jetpackcompose&logoColor=white" />
  <img alt="Android" src="https://img.shields.io/badge/Android-API_30%2B_(Compile_37.1)-3DDC84?logo=android&logoColor=white" />
  <img alt="Desktop" src="https://img.shields.io/badge/Desktop-Windows_%7C_Linux_%7C_macOS-0B85C4" />
  <img alt="JDK 17" src="https://img.shields.io/badge/JDK-17-orange" />
</p>

Rychlý, moderní multiplatformní klient pro **Emby Server**. Sdílené UI a logika v **Kotlin Multiplatform + Compose Multiplatform** pohání **Android (telefon, tablet, Android TV, Android Auto — audio)** i **Desktop (Windows, Linux, macOS)** z jedné kódové základny.

---

## Obsah

- [Hlavní funkce](#hlavní-funkce)
- [Platformy a přehrávací enginy](#platformy-a-přehrávací-enginy)
- [Cloudflare návod (vzdálený přístup s vlastním tokenem)](#cloudflare-návod-vzdálený-přístup-s-vlastním-tokenem)
- [Přenos konfigurace (`EMBYCFG:` a QR kód)](#přenos-konfigurace-embycfg-a-qr-kód)
- [Ovládání a klávesové zkratky](#ovládání-a-klávesové-zkratky)
- [Kompilace a spuštění](#kompilace-a-spuštění)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Umístění dat a cache](#umístění-dat-a-cache)
- [Architektura projektu](#architektura-projektu)
- [Časté problémy a FAQ](#časté-problémy-a-faq)

---

## Hlavní funkce

- **Moderní UI pro TV, mobil i myš** — plynulá navigace D-Padem na Android TV, dotykové ovládání na telefonech/tabletech a podpora myši na desktopu (vodorovné tažení i `Shift` + kolečko, nenápadné šipky `‹`/`›` v řadách).
- **Direct Play, Direct Stream i transkódování** — podpora limitu bitratu a maximálního rozlišení Direct Play (4K / 1080p / 720p / 480p), preferovaný HEVC při transkódování a automatické přepínání rozlišení / obnovovací frekvence TV.
- **Audio Passthrough** — AC-3, E-AC-3, TrueHD, DTS a DTS-HD bitstream s volitelným vícekanálovým PCM fallbackem a doladěním posunu zvuku i titulků.
- **Plynulé sledování seriálů + ochrana před usnutím** — automatické přehrávání dalšího dílu **i přes konec série** (`S01E10 → S02E01`) a volitelná kontrola **„Stále sleduješ?“** po nastaveném počtu automaticky spuštěných epizod (výchozí 3., nastavitelné `Vypnuto` / `2.`–`6. díl`) se 60s odpočtem a zobrazením `SxxEyy • Název`.
- **Offline stahování s notifikacemi** — filmy a epizody lze stáhnout z detailu položky i z kontextového menu. Notifikace se zobrazují přímo v aplikaci (plovoucí karta + `%` odznak u *Nastavení*) i na úrovni OS (Android notifikace s průběhem / Desktop system tray).
- **Cloudflare WAF + LAN failover** — aplikace zkusí nejdříve domácí LAN (2 s) a mimo domov se automaticky přepne na vzdálenou URL s vlastní HTTP hlavičkou (`X-EmbyPlayer-Token`).
- **Hlasové vyhledávání a AI asistent** — na Androidu systémové rozpoznávání řeči, na Desktopu offline **Vosk** (`vosk-model-small-cs-0.4-rhasspy`, fallback EN). Volitelný AI asistent podporuje presety **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (lokální)** i vlastní OpenAI-kompatibilní API.
- **Doplňkové funkce** — náhled na časové ose (live scrub preview), Sleep Timer, místní i vzdálené trailery, playlisty na domovské obrazovce, stahování titulků, úprava vzhledu titulků, rodičovský zámek (PIN), disková cache knihovny a na Windows bezrámečkový Fullscreen s uložením posledního stavu.

---

## Platformy a přehrávací enginy

| Platforma | Video / Audio engine | Poznámky |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad fokus, automatické přepínání rozlišení a Hz TV, Audio Passthrough |
| **Android telefon / tablet** | Media3 / ExoPlayer + `nextlib-media3ext` | Dotykové UI, PiP, `POST_NOTIFICATIONS` pro offline stahování |
| **Android Auto** | `EmbyMediaLibraryService` (Media3) | **Pouze audio** (hudba, audioknihy, podcasty) — klasické Android Auto veřejně neumožňuje přehrávání videa |
| **Windows / Linux / macOS** | Přibalený **libmpv** (`MediaMP`) s fallbackem na `libVLC` / externí `mpv` | Všechny kodeky (`FFmpeg` + `dav1d` + `libass`), D3D11VA / VideoToolbox / VAAPI, Cloudflare HTTP hlavičky přímo v okně, bezrámečkový Fullscreen na Windows (`F11` / `Alt+Enter`) |

> **Poznámka k Desktopu:** Na Windows (x64/arm64), macOS (x64/arm64) a Linuxu (x64) je **`libmpv` přibalený přímo v aplikaci** — není nutné instalovat externí VLC ani `mpv`, a to ani pro vzdálené streamování s Cloudflare WAF tokenem. `libVLC` a externí `mpv` zůstávají jen jako záložní fallback. *(Pozn.: Windows a macOS `libmpv` runtime je LGPL, Linux x64 runtime je GPL-3.0.)*

---

## Cloudflare návod (vzdálený přístup s vlastním tokenem)

<p align="center">
  <img src="docs/architecture-cf.svg" alt="Schéma LAN → Cloudflare WAF → Emby Server" width="100%" />
</p>

EmbyPlayer umožňuje zabezpečit Emby server vystavený přes **Cloudflare** (Tunnel nebo proxied DNS záznam) pomocí tajného tokenu v vlastní HTTP hlavičce. Tím odfiltruješ boty, skenery i neoprávněné přístupy ještě na okraji sítě Cloudflare — bez potřeby otevírat porty na routeru a bez interaktivní přihlašovací stránky, která by rozbíjela video streamery.

### 1. Zpřístupni Emby přes Cloudflare

Nejjednodušší a nejbezpečnější varianta je **Cloudflare Tunnel (`cloudflared`)**:

1. V [Cloudflare Zero Trust Dashboard](https://one.dash.cloudflare.com/) přejdi do **Networks → Tunnels** a vytvoř nový tunnel (např. `home-emby`).
2. Nainstaluj `cloudflared` na server v domácí síti (Docker, Linux systemd, Windows service).
3. V záložce **Public Hostname** přidej směrování:
   - **Subdomain / Domain:** např. `emby.domena.cz`
   - **Service Type:** `HTTP`
   - **URL:** lokální adresa Emby serveru, např. `192.168.1.50:8096`

> Alternativně lze použít klasický `A`/`AAAA` nebo `CNAME` DNS záznam s zapnutým **Proxy (oranžový obláček)** a TLS (např. před Nginx / Caddy / Traefik).

### 2. Vygeneruj tajný token v EmbyPlayeru

1. Otevři **EmbyPlayer** → na přihlašovací obrazovce rozbal **„Vzdálená adresa a vlastní token (Cloudflare)“** (nebo po přihlášení v **Nastavení → Připojený Emby server a vzdálený přístup**).
2. Vyplň:
   - **Vzdálená adresa:** `https://emby.domena.cz`
   - **Název HTTP hlavičky:** výchozí je `X-EmbyPlayer-Token` (lze změnit)
3. Klikni na **„Vygenerovat“** a ulož nastavení.
4. Klikni na **„Kopírovat CF WAF pravidlo“** — aplikace ti do schránky složí přesný výraz.

### 3. Vytvoř WAF Custom Rule v Cloudflare

1. V [Cloudflare Dashboard](https://dash.cloudflare.com/) vyber svou doménu.
2. Jdi do **Security → WAF → Custom rules → Create rule**.
3. Pojmenuj pravidlo např. `EmbyPlayer Token Guard`.
4. Klikni na **Edit expression** a vlož zkopírovaný výraz:

   ```text
   not any(http.request.headers["x-embyplayer-token"][*] eq "<TVŮJ_VYGENEROVANÝ_TOKEN>")
   ```

   > **Doporučení:** Pokud na stejné doméně provozuješ i jiné weby/služby, omez pravidlo pouze na subdoménu Emby:
   >
   > ```text
   > (http.host eq "emby.domena.cz") and not any(http.request.headers["x-embyplayer-token"][*] eq "<TVŮJ_VYGENEROVANÝ_TOKEN>")
   > ```

5. **Choose action:** vyber **Block**.
6. Klikni na **Deploy**.

> **Pozor na velikost písmen:** Cloudflare ve WAF výrazech normalizuje názvy hlaviček na **malá písmena** (`x-embyplayer-token`). EmbyPlayer na to myslí a výraz generuje rovnou správně.

### 4. Jak funguje přepínání LAN ↔ Remote

- Aplikace vždy nejdříve otestuje **lokální LAN adresu** s limitem **2 s**.
- Doma na Wi-Fi / Ethernetu tedy komunikuje přímo s Emby serverem maximální rychlostí a bez posílání tokenu přes internet.
- Mimo domácí síť (mobilní data, cizí Wi-Fi) automaticky přepne na **vzdálenou Cloudflare URL** a ke všem API požadavkům i video/audio/titulkovým streamům přiloží hlavičku `X-EmbyPlayer-Token`.

### 5. Desktop (Windows / Linux / macOS) + Cloudflare

Díky přibalenému **`libmpv` (`MediaMP`)** předává desktopový klient vlastní HTTP hlavičku (`X-EmbyPlayer-Token`) **nativně přímo uvnitř okna** — bez nutnosti cokoliv doinstalovávat. Pokud by se z jakéhokoliv důvodu aktivoval záložní `libVLC`/externí fallback, pro vzdálený stream s tokenem se použije systémový `mpv` (`winget install mpv` / `brew install mpv` / `sudo apt install mpv`).

### 6. Bezpečnostní tipy

- Token **nikdy** necommituj do veřejného repozitáře ani neposílej v URL query parametrech.
- Token můžeš kdykoliv obnovit kliknutím na **Vygenerovat** v Nastavení — poté aktualizuj WAF pravidlo v Cloudflare a přenes novou konfiguraci do ostatních zařízení (viz níže).
- Přístup přes standardní prohlížeč na `https://emby.domena.cz` bude po zapnutí pravidla zablokován (HTTP `403`). Pokud jej občas potřebuješ, zvaž přidání dočasné výjimky na svou IP nebo samostatné aplikace přes Cloudflare Access.

---

## Přenos konfigurace (`EMBYCFG:` a QR kód)

Aby nebylo nutné zdlouhavě opisovat adresy, token (a případně i nastavení AI asistenta) na telefonu nebo televizi:

1. Na již nastaveném zařízení otevři **Nastavení → Připojený Emby server a vzdálený přístup**.
2. Buď:
   - **naskenuj zobrazený QR kód** telefonem, nebo
   - zkopíruj textový kód začínající na **`EMBYCFG:`**.
3. Na druhém zařízení vlož kód do pole **„Import konfigu (EMBYCFG:...)“** (na přihlašovací obrazovce nebo v Nastavení) a potvrď **Import**.

> Kód `EMBYCFG:` obsahuje URL, hlavičku, tajný token i případný AI API klíč v Base64URL formátu — **zacházej s ním jako s heslem**.

---

## Ovládání a klávesové zkratky

### Globálně (Desktop & TV)

| Klávesa | Akce |
| --- | --- |
| `↑` `↓` `←` `→` | Navigace po dlaždicích a panelech |
| `Enter` / `OK` | Potvrzení / otevření položky |
| `Menu` / `Info` / dlouhé podržení | Kontextové menu (včetně offline stahování) |
| `Esc` / `Backspace` / `Zpět` | Návrat zpět / zavření dialogu |
| `F2` / `Search` / `VoiceAssist` | Hlasové vyhledávání |
| `F11` nebo `Alt+Enter` *(Desktop)* | Přepnutí Fullscreen (poslední stav se pamatuje) |
| `Alt+F4` *(Desktop)* | Ukončení aplikace s uložením pozice přehrávání a stavu okna |
| `Mezerník` *(Desktop, při přehrávání)* | Play / Pause |

### Během přehrávání videa

| Klávesa | Akce |
| --- | --- |
| `Mezerník` / `MediaPlayPause` | Play / Pause |
| `←` / `MediaRewind` *(skryté OSD)* | Skok zpět o **10 s** |
| `→` / `MediaFastForward` *(skryté OSD)* | Skok vpřed o **30 s** |
| `↑` / `↓` *(skryté OSD, více kapitol)* | Přesun po kapitolách (jinak zobrazí OSD) |
| `MediaPrevious` / `MediaNext` | Předchozí / další kapitola nebo položka |
| `Enter` / `OK` / `Info` / `Menu` | Zobrazení OSD ovládání |
| `Backspace` / `MediaStop` | Zastavení přehrávání |

---

## Kompilace a spuštění

### Požadavky

- **JDK 17** (např. Eclipse Temurin 17)
- **Android SDK** s platformou **`android-37.1`** (pro modul `:app` a Android část `:shared`)
- *(Volitelně pro Desktop)* **VLC Media Player** (`libvlc`) a/nebo **mpv**
- *(Volitelně pro nativní balíčky)*
  - Windows `.msi`: Gradle/jpackage využívá **WiX Toolset** (při prvním běhu na Windows jej Gradle/jpackage vyžaduje v systému)
  - Linux `.deb`: `sudo apt install fakeroot binutils`
  - macOS `.dmg`: `hdiutil` a `codesign` (součást macOS)

### Klonování

```bash
git clone https://github.com/Veisen/EmbyPlayer.git
cd EmbyPlayer
```

### Android APK

```bash
# Debug APK
./gradlew :app:assembleDebug

# Release APK (podepsané, pokud je nastaven keystore — viz níže)
./gradlew :app:assembleRelease
```

*(Na Windows použij `.\gradlew.bat` místo `./gradlew`.)*

Výstupní soubory:
- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`

Instalace na připojené zařízení / Android TV přes ADB se zachováním dat:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

#### Podpis Release APK (lokálně)

Pro podepsané release buildy vytvoř v kořeni repozitáře soubor **`keystore.properties`** *(je v `.gitignore`, nikdy ho necommituj!)*:

```properties
storeFile=embyplayer-release.jks
storePassword=<HESLO_KEYSTORU>
keyAlias=<ALIAS_KLICE>
keyPassword=<HESLO_KLICE>
```

Stejné údaje lze předat i přes proměnné prostředí `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` a `ANDROID_KEY_PASSWORD` (tuto cestu používá CI). Pokud nejsou nastaveny, release build se vytvoří nepodepsaný.

### Desktop (Windows, Linux, macOS)

```bash
# Spuštění přímo z Gradle
./gradlew :desktopApp:run

# Pouze kompilace
./gradlew :desktopApp:compileKotlin

# Nativní instalátory (každý se staví na cílovém OS)
./gradlew :desktopApp:packageMsi       # Windows
./gradlew :desktopApp:packageDeb       # Linux
./gradlew :desktopApp:createDistributable  # macOS (.app pro zabalení do .dmg)
```

Výstupy nativních balíčků jsou v `desktopApp/build/compose/binaries/main/`.

### Testy

```bash
./gradlew :shared:desktopTest
```

> **Poznámka k Windows:** Pokud uživatelský profil nebo cesta obsahuje diakritiku (např. `C:\Users\Jméno Příjmení`), může `:shared:desktopTest` lokálně selhat kvůli cestě k JVM/souborům — na Linux CI prochází bez potíží.

---

## CI/CD (GitHub Actions)

Workflow [`.github/workflows/build.yml`](.github/workflows/build.yml) běží při každém pushi do `main`, na tagu `v*`, u pull requestů i ručně (`workflow_dispatch`) a staví 4 artefakty (uchovávané 14 dní):

| Job | Runner | Artefakt |
| --- | --- | --- |
| `android` | `ubuntu-latest` | `EmbyPlayer-Android-Release-APK` (fallback `EmbyPlayer-Android-Debug-APK`) |
| `windows` | `windows-latest` | `EmbyPlayer-Windows-MSI` |
| `linux` | `ubuntu-latest` | `:shared:desktopTest` + `EmbyPlayer-Linux-DEB` |
| `macos` | `macos-15` | `EmbyPlayer-macOS-DMG` (ad-hoc podepsané `codesign` + `hdiutil`) |

### GitHub Secrets pro podepsané Android APK

Pokud chceš, aby CI vydávalo podepsané release APK místo debug fallbacku, nastav v **Settings → Secrets and variables → Actions**:

- `ANDROID_KEYSTORE_BASE64` — obsah `.jks` souboru zakódovaný v Base64 (na jednom řádku)
- `ANDROID_KEYSTORE_PASSWORD` — heslo ke keystoru
- `ANDROID_KEY_ALIAS` — alias klíče
- `ANDROID_KEY_PASSWORD` — heslo ke klíči

---

## Umístění dat a cache

| Typ dat | Android | Desktop (Windows / Linux / macOS) |
| --- | --- | --- |
| **Offline stažené soubory** | `Android/data/cz.embyplayer/files/Download/EmbyPlayer/` | `~/Downloads/EmbyPlayer/` |
| **Cache knihovny** | `<app cache>/emby_player_cache/` | `~/.embyplayer/cache/` |
| **Index stažených souborů** | `downloads.json` ve složce stahování | `downloads.json` ve složce stahování |

---

## Architektura projektu

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Obrazovky, OSD, dialogy, QR"]
    Shared --> State["state/ — EmbyAppViewModel"]
    Shared --> Emby["emby/ — API klient, DeviceProfile, LAN failover"]
    Shared --> Voice["voice/ — Hlasové příkazy & AI asistent"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + libVLC/mpv fallback · Vosk"]
```

```text
EmbyPlayer/
├── shared/src/commonMain/kotlin/cz/embyplayer/
│   ├── emby/      # EmbyApiClient, EmbyDeviceProfileBuilder, RemoteAuthHeaderStore, LanServerDiscovery
│   ├── model/     # AppSettings, EmbyModels, ConfigTransfer (EMBYCFG:)
│   ├── player/    # Sdílené rozhraní PlayerController a PlayerUiState
│   ├── state/     # EmbyAppViewModel (fronta, auto-play, StillWatching, download toast)
│   ├── storage/   # Rozhraní pro preferences, cache a offline stahování
│   ├── ui/        # Home, Library, Detail, Search, Login, Settings, PlayerOverlay, Modals, QrCode
│   └── voice/     # VoiceCommandProcessor, AiAssistantClient, WebMovieSearchClient
├── app/src/main/java/cz/embyplayer/
│   ├── MainActivity.kt, AndroidExoPlayerController.kt, AndroidAudioCapabilityDetector.kt
│   ├── AndroidOfflineDownloadStorage.kt, AndroidLibraryCacheStorage.kt, AndroidPreferencesStorage.kt
│   ├── AndroidVoiceSearchController.kt
│   └── EmbyMediaLibraryService.kt, CarAwarePlayer.kt   # Android Auto (audio)
├── desktopApp/src/main/kotlin/cz/embyplayer/desktop/
│   ├── Main.kt, WindowsBorderlessFullscreen.kt
│   ├── DesktopMediampPlayerController.kt               # Primární přibalený libmpv (MediaMP)
│   ├── DesktopEmbeddedPlayerController.kt, DesktopMpvPlayerController.kt  # Fallback
│   ├── DesktopOfflineDownloadStorage.kt, DesktopLibraryCacheStorage.kt, DesktopPreferencesStorage.kt
│   └── DesktopVoiceSearchController.kt
└── docs/
    ├── banner.svg
    └── architecture-cf.svg
```

### Použité klíčové knihovny

- **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`
- **Ktor** `3.6.2` (OkHttp na Androidu, CIO na Desktopu), **Coil 3** `3.3.0`
- **kotlinx.coroutines** `1.11.0`, **kotlinx.serialization** `1.13.0`, **kotlinx.datetime** `0.8.0`
- **AndroidX Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **Car App** `1.7.0`, **TV Material** `1.1.0`, **DataStore** `1.3.0`
- **MediaMP (`libmpv`)** `0.6.0`, **vlcj** `4.12.1` (fallback), **Vosk** `0.3.45`, **ZXing core** `3.6.0`

---

## Časté problémy a FAQ

- **Na starším Windows GPU se při přehrávání v `libmpv` objeví chyba Skiko redraweru:** Spusť desktop aplikaci s JVM parametrem `-Dskiko.renderApi=OPENGL` (přepne na OpenGL readback se zachováním D3D11VA dekódování).
- **Záložní `libVLC` fallback hlásí, že VLC nebylo nalezeno:** Pokud se z nějakého důvodu nenačte přibalený `libmpv`, nainstaluj VLC Media Player (64-bit) z `videolan.org` nebo zadej vlastní cestu v **Nastavení**.
- **Na Androidu se nezobrazují notifikace o stahování:** Na Androidu 13+ aplikace požádá o oprávnění `POST_NOTIFICATIONS` při prvním stahování. Pokud jsi ho zamítl, povol ho ručně v nastavení aplikace v systému.
- **V Android Auto je vidět jen hudba, ne video:** Klasické Android Auto omezuje aplikace na audio režim (`MediaLibraryService`) a video aktivity pro bezpečnost řidiče skrývá. Přehrávání hudby, audioknih a podcastů funguje plně.
- **Při upgradu APK na Androidu dojde k chybě podpisu:** Pokud byl na zařízení dříve nainstalovaný debug build, odinstaluj ho jednou a poté instaluj podepsaný release build (pak už budou upgrady přes `adb install -r` fungovat bez ztráty dat).
