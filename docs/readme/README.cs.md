<p align="center">
  <img src="../screenshots/home.png" alt="SferaPlay — Domovská obrazovka" width="100%" />
</p>

<p align="center">
  <a href="../../README.md">English</a> |
  <strong>Čeština</strong> |
  <a href="README.sk.md">Slovenčina</a> |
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

Rychlý, moderní multiplatformní klient pro **Emby Server** a **Jellyfin Server**. Sdílené UI a logika v **Kotlin Multiplatform + Compose Multiplatform** pohání **Android (telefon, tablet, Android TV, Android Auto — audio)**, **Desktop (Windows, Linux, macOS)** i hotový **Raspberry Pi / Linux kiosk** z jedné kódové základny.

---

## Obsah

- [Ukázky z aplikace](#ukázky-z-aplikace)
- [Hlavní funkce](#hlavní-funkce)
- [Jazyky a obrazovková klávesnice](#jazyky-a-obrazovková-klávesnice)
- [Platformy a přehrávací enginy](#platformy-a-přehrávací-enginy)
- [Vestavěný YouTube přehrávač](#vestavěný-youtube-přehrávač)
- [Dvoupanelový správce souborů](#dvoupanelový-správce-souborů)
- [Počasí a GeoIP lokalizace](#počasí-a-geoip-lokalizace)
- [Výchozí launcher na Android TV, digitální asistent a mapovatelná tlačítka](#výchozí-launcher-na-android-tv-digitální-asistent-a-mapovatelná-tlačítka)
- [Samoaktualizace v aplikaci](#samoaktualizace-v-aplikaci)
- [Raspberry Pi / Linux kiosk režim](#raspberry-pi--linux-kiosk-režim)
- [Cloudflare WAF návod (vzdálený přístup s vlastním tokenem)](#cloudflare-waf-návod-vzdálený-přístup-s-vlastním-tokenem)
- [Přenos konfigurace (`SFERACFG:` a QR kód)](#přenos-konfigurace-sferacfg-a-qr-kód)
- [Správa serveru a systémová nastavení](#správa-serveru-a-systémová-nastavení)
- [Ovládání a klávesové zkratky](#ovládání-a-klávesové-zkratky)
- [Kompilace a spuštění](#kompilace-a-spuštění)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Umístění dat a cache](#umístění-dat-a-cache)
- [Architektura projektu](#architektura-projektu)
- [Časté problémy a FAQ](#časté-problémy-a-faq)

---

## Ukázky z aplikace

<table>
  <tr>
    <td width="50%"><img src="../screenshots/detail.png" alt="Detail filmu" width="100%" /><br /><sub><b>Detail titulu</b> — 4K HDR štítky, zvukové a titulkové stopy i kapitoly</sub></td>
    <td width="50%"><img src="../screenshots/player.png" alt="Přehrávač OSD" width="100%" /><br /><sub><b>Přehrávač OSD</b> — Direct Play, passthrough a ovládání časové osy</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="../screenshots/settings.png" alt="Nastavení" width="100%" /><br /><sub><b>Nastavení</b> — titulky, 9 jazyků rozhraní a volby přehrávání</sub></td>
    <td width="50%"><img src="../screenshots/login.png" alt="Přihlášení" width="100%" /><br /><sub><b>Přihlášení</b> — vyhledání v LAN, Cloudflare URL a přepínač jazyka</sub></td>
  </tr>
</table>

---

## Hlavní funkce

- **Podpora Emby i Jellyfin + MediaSegments** — funguje jak s **Emby Serverem**, tak s **Jellyfin Serverem**, včetně přeskočení úvodu/titulků (**Skip Intro / Credits**) přes `MediaSegments`.
- **Moderní UI pro TV, dotyk i myš** — plynulá navigace D-Padem na Android TV, dotykové ovládání (včetně posouvání tahem) na telefonech, tabletech i kioskových displejích a podpora myši na desktopu (vodorovné tažení, `Shift` + kolečko, nenápadné šipky `‹`/`›` v řadách).
- **Direct Play, Direct Stream i transkódování** — limit bitratu a maximální rozlišení Direct Play (4K / 1080p / 720p / 480p), preferovaný HEVC při transkódování, nastavení rychlosti přehrávání a automatické přepínání rozlišení / obnovovací frekvence TV.
- **Audio Passthrough** — AC-3, E-AC-3, TrueHD, DTS a DTS-HD bitstream s volitelným vícekanálovým PCM fallbackem a živým doladěním posunu zvuku i titulků.
- **Plynulé sledování seriálů + ochrana před usnutím** — automatické přehrávání dalšího dílu **i přes konec série** (`S01E10 → S02E01`) a volitelná kontrola **„Stále sleduješ?“** po nastaveném počtu automaticky spuštěných epizod (výchozí 3., nastavitelné `Vypnuto` / `2.`–`6. díl`) se 60s odpočtem a zobrazením `SxxEyy • Název`.
- **Offline stahování s notifikacemi** — filmy a epizody lze stáhnout z detailu i z kontextového menu do výchozí nebo **vlastní složky** (Android SAF / Desktop výběr složky). Notifikace se zobrazují v aplikaci (plovoucí karta + `%` odznak u *Nastavení*) i v OS (Android notifikace s průběhem / Desktop system tray).
- **Cloudflare WAF + LAN failover** — aplikace nejdříve otestuje domácí LAN adresu (2 s) a mimo domov se automaticky přepne na vzdálenou URL s vlastní HTTP hlavičkou (`X-SferaPlay-Token`).
- **Hlasové vyhledávání, digitální asistent a AI asistent** — na Androidu systémové rozpoznávání řeči (`SferaVoiceInteractionService` / `ACTION_ASSIST`), na Desktopu offline **Vosk** (malý CS model, fallback EN). Volitelný AI asistent podporuje **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (lokální)** i vlastní OpenAI-kompatibilní API.
- **Menu aplikací a mapovatelná tlačítka ovladače** — spouštění nainstalovaných Android aplikací přímo ze SferaPlay a vlastní přemapování tlačítek ovladače (včetně G10 `TV` / televizky, `TV Input`, barevných a streamovacích tlačítek) na funkce SferaPlay nebo libovolnou aplikaci s režimem učení.
- **Počasí a GeoIP lokalizace** — samostatná obrazovka počasí (Open-Meteo) s ručním vyhledáváním měst, °C/°F, 9 jazyky a volitelnými překryvy hodin, data a počasí v horní liště, spořiči obrazovky i rohu přehrávače.
- **Vyladěná TV navigace a překryvné vrstvy** — sjednocené průsvitné tlačítko `EstuaryBackButton` dosažitelné D-Padem na všech podobrazovkách, plný D-Pad fokus v chybovém banneru přehrávače (*Zkusit znovu* / *Úsporný stream*) a **spořič obrazovky i režim uspání v celoobrazovkovém `Dialog`u**, takže se vždy zobrazí *nad* otevřenými kontextovými menu a modály.
- **Doplňkové funkce** — náhled na časové ose (live scrub preview), Sleep Timer, lokální i vzdálené trailery, playlisty na domovské obrazovce, stahování a stylování titulků, rodičovský zámek (PIN), disková cache knihovny a na Windows bezrámečkový Fullscreen s uložením stavu okna.

---

## Jazyky a obrazovková klávesnice

SferaPlay obsahuje **9 vestavěných jazyků** a automatickou detekci systému (`AUTO`, fallback angličtina) s **okamžitým přepnutím bez restartu**:

| Kód | Jazyk | Vlastní název | Rozšířené rozložení OSK |
| --- | --- | --- | --- |
| `AUTO` | Dle systému | System (fallback: English) | Podle zvoleného jazyka |
| `EN` | Angličtina | English | Latinka s diakritikou |
| `CS` | Čeština | Čeština | Latinka s diakritikou (`á č ď é ě í ň ó ř š ...`) |
| `SK` | Slovenština | Slovenčina | Latinka s diakritikou |
| `DE` | Němčina | Deutsch | Latinka s diakritikou (`ä ö ü ß ...`) |
| `PL` | Polština | Polski | Latinka s diakritikou (`ł ń ś ź ż ...`) |
| `ES` | Španělština | Español | Latinka s diakritikou (`ñ ...`) |
| `FR` | Francouzština | Français | Latinka s diakritikou (`ç à è ...`) |
| `UK` | Ukrajinština | Українська | Ukrajinská cyrilice (`АБВ`, `і`, `ї`, `є`, `ґ`) |
| `RU` | Ruština | Русский | Ruská cyrilice (`АБВ`, `ы`, `э`, `ё`, `ъ`) |

- Jazyk lze přepnout kdykoli v kompaktním rozbalovacím seznamu na **přihlašovací obrazovce** nebo v **Nastavení**.
- **Obrazovková klávesnice (`OnScreenKeyboard`)** nabízí **3 režimy zobrazení**:
  - `AUTO` — zobrazí se automaticky na dotykových/kioskových zařízeních, pokud není připojena hardwarová USB/Bluetooth klávesnice (na Linuxu/RPi se kontroluje každé 3 s včetně hotplugu).
  - `ALWAYS` — vždy se zobrazí při fokusu do textového pole.
  - `NEVER` — nikdy se nezobrazuje.

---

## Platformy a přehrávací enginy

| Platforma | Video / Audio engine | Poznámky |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad fokus, přepínání rozlišení a Hz TV, Audio Passthrough |
| **Android telefon / tablet** | Media3 / ExoPlayer + `nextlib-media3ext` | Dotykové UI, PiP, `POST_NOTIFICATIONS` pro offline stahování |
| **Android Auto** | `SferaMediaLibraryService` (Media3) | **Pouze audio** (hudba, audioknihy, podcasty) — bezpečnostní omezení Android Auto |
| **Windows / Linux / macOS** | Přibalený **libmpv** (`MediaMP`) s fallbackem na `libVLC` / externí `mpv` | Všechny kodeky (`FFmpeg` + `dav1d` + `libass`), D3D11VA / VideoToolbox / VAAPI, Cloudflare HTTP hlavičky přímo v okně, bezrámečkový Fullscreen na Windows (`F11` / `Alt+Enter`) |
| **Raspberry Pi / Linux kiosk** | Přibalený **libmpv** (`MediaMP`) pro arm64/x64 | Kiosk spouštěč, HDMI-CEC, dotykové posouvání, offline první start, OTA aktualizace |

> **Poznámka k Desktopu:** Na Windows (x64/arm64), macOS (x64/arm64) a Linuxu (x64) je **`libmpv` přibalený přímo v aplikaci** — není nutné instalovat externí VLC ani `mpv`, a to ani pro vzdálené streamování s Cloudflare WAF tokenem. *(Windows a macOS `libmpv` runtime je LGPL, Linux x64 runtime je GPL-3.0.)*

---

## Vestavěný YouTube přehrávač

Integrovaný YouTube přehrávač postavený na **NewPipeExtractor**:

- **Trendy**, **Vyhledávání**, **Kanály**, **Playlisty**, **Odběry** a **Historie sledování** ve sjednocené **3sloupcové mřížce karet Estuary** stejně jako Domů a Aplikace.
- **Okamžité přehrání i kontextové menu:** klik / `OK` spustí video rovnou; **podržení `OK` / `Menu` / pravé tlačítko** otevře sjednocený průsvitný kontextový dialog (jednotná `40.dp` tlačítka, automatický fokus na **Přehrát**, čistý text popisků a komentářů bez syrového HTML, volba kvality, kapitoly, komentáře a související videa).
- **Hlavičky podle klienta streamu (`VISIONOS` / `WEB`)** přes `YoutubeParsingHelper` proti chybám HTTP `403` v ExoPlayeru/mpv + přímé obnovení streamu a úsporný fallback (`≤480p`) z chybového banneru přehrávače.
- **SponsorBlock** pro automatické přeskakování sponzorovaných úseků a volitelné skrytí **Shorts**.
- **Google OAuth 2.0 Device Flow / QR přihlášení** pro synchronizaci odběrů bez opisování hesla na TV.

---

## Dvoupanelový správce souborů

Vestavěný **dvoupanelový správce souborů** inspirovaný Kodi v průsvitném Estuary glass stylu s plným ovládáním D-Padem, dotykem i myší:

- Procházení **lokálního úložiště** i **síťových sdílení SMB/CIFS** (`smbj`) vedle sebe, snadné přepínání panelů a operace **kopírovat, přesunout, přejmenovat, smazat a vytvořit složku** přímo ovladačem.
- **Vestavěný přenos přes QR kód** pro nahrávání a stahování souborů mezi telefonem/PC a TV boxem v lokální síti.
- Vlastní **náhledový panel** při najetí na položku *Soubory* v menu a kompaktní horní lišta tlačítek vedle odznaku audia.

---

## Počasí a GeoIP lokalizace

SferaPlay obsahuje samostatnou obrazovku **Počasí** (`WeatherScreen`) napojenou na **Open-Meteo** s automatickým určením polohy přes GeoIP:

- **Ruční vyhledávání města** a přepínání **°C / °F** v všech **9 jazycích rozhraní**.
- Volitelné kompaktní **hodiny, datum a počasí** v **horní liště**, **spořiči obrazovky** a **rohu přehrávače** (zkratka na ovladači: `Notification` / `TvTeletext`).

---

## Výchozí launcher na Android TV, digitální asistent a mapovatelná tlačítka

SferaPlay obsahuje vlastní `HOME` alias (`cz.sferaplay/.HomeLauncherAlias`, režim `singleTask` — stisknutí **Domů** vždy zastaví přehrávání, zavře otevřené modály a bezpečně vrátí na Domovskou obrazovku) a vestavěný přehled **Aplikace** pro spouštění ostatních aplikací.

### Digitální asistent (hlasové tlačítko / mikrofon)

SferaPlay registruje `SferaVoiceInteractionService` (včetně `SferaVoiceInteractionSessionService` a `SferaRecognitionService`) a zpracovává `ACTION_ASSIST` / `VOICE_COMMAND`. V **Nastavení** lze SferaPlay jedním tlačítkem nastavit jako výchozího **digitálního asistenta** (`RoleManager.ROLE_ASSISTANT`), aby tlačítko mikrofonu na ovladači otevíralo přímo SferaPlay.

### Mapovatelná tlačítka ovladače

V sekci **Nastavení → Ovladač a mapování tlačítek** lze přemapovat tlačítka různých TV ovladačů (včetně G10 `TV` / televizky, `TV Input`, `Bookmark`, `Button 13/14`, barevných a streamovacích tlačítek YouTube/Netflix/Prime/Disney+):

- **Režim učení (zachycení tlačítka)** — stačí stisknout libovolné nechráněné tlačítko na ovladači (navigace, `Zpět`, `Domů`, `Napájení` a hlasitost jsou chráněny z bezpečnostních důvodů).
- **19 přednastavených tlačítek** pro rychlý výběr bez učení.
- **Přiřazení akce nebo aplikace** — vybrané tlačítko může spustit funkci SferaPlay (Domů, Hledání, Oblíbené, AI asistent, YouTube, Počasí, Aplikace/Soubory, Nastavení…) nebo **libovolnou nainstalovanou aplikaci**.
- **Globální zachytávání** přes službu přístupnosti `SferaSleepAccessibilityService` (`flagRequestFilterKeyEvents`) — funguje v aplikaci i kdekoli v systému.

### Vypnutí originálního Google TV launcheru (volitelné)

Na Android TV boxech, kde má originální Google TV launcher (`com.google.android.tvlauncher`) vyšší prioritu (`priority=2`), ho lze bez rootu a bez odinstalace vypnout přes ADB pro uživatele `0`:

> **Bezpečnostní kontrola:** Vždy se nejdřív ujisti, že je `cz.sferaplay/.HomeLauncherAlias` povolený, než vypneš originální launcher — ať box nezůstane bez `HOME` obrazovky.

```bash
# 1. Připojení k TV boxu po síti (nahraď IP adresou boxu)
adb connect <IP_BOXU>:5555

# 2. Ověř, že je HOME alias SferaPlayu aktivní
adb -s <IP_BOXU>:5555 shell cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME
adb -s <IP_BOXU>:5555 shell dumpsys package cz.sferaplay | findstr /C:"enabledComponents" /C:"HomeLauncherAlias"

# 3. Vypni originální Google TV launcher pro uživatele 0 (vratný krok)
adb -s <IP_BOXU>:5555 shell pm disable-user --user 0 com.google.android.tvlauncher

# 4. Ověř, že výchozí HOME je teď SferaPlay
adb -s <IP_BOXU>:5555 shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Očekávaný výstup kroku 4:

```text
cz.sferaplay/.HomeLauncherAlias
```

Kdykoli můžeš originální Google TV launcher zase zapnout:

```bash
adb -s <IP_BOXU>:5555 shell pm enable com.google.android.tvlauncher
```

> **Poznámka:** Na mnoha Android TV boxech se síťové ADB (port `5555`) po restartu nebo odpojení Wi-Fi samo vypne — v případě potřeby ho znovu zapni ve *Vývojářských možnostech*.

---

## Samoaktualizace v aplikaci

Kontrola a instalace aktualizací přímo z aplikace včetně **ověření kontrolního součtu SHA-256** a srozumitelných lokalizovaných chybových hlášek:

| Platforma | Balíček | Způsob instalace |
| --- | --- | --- |
| **Windows** | `.msi` | Stažení, ověření SHA-256 a spuštění instalátoru |
| **Linux Desktop** | `.deb` | Stažení, ověření SHA-256 a instalace přes `pkexec` |
| **Raspberry Pi kiosk** | `.tar.gz` | Stažení, ověření SHA-256 a atomická aktualizace přes [`rpi/sferaplay-update.sh`](../../rpi/sferaplay-update.sh) |
| **Android** | `.apk` | Stažení APK a předání systémovému instalátoru |

> **Poznámka:** GitHub repozitář použitý pro aktualizace musí být veřejný (nebo přístupný) a obsahovat release tagy (`v*`) se soubory `.sha256`.

---

## Raspberry Pi / Linux kiosk režim

Proměň Raspberry Pi 4/5 (64-bit) nebo Linux mini-PC v dedikované multimediální centrum pomocí skriptů ve složce [`rpi/`](../../rpi/):

- **Tvorba SD obrazu:** [`rpi/build-image.sh`](../../rpi/build-image.sh) vytváří bootovatelný kiosk obraz Raspberry Pi OS Lite (arm64) — automatizováno v [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml).
- **Instalace na existující systém:** [`rpi/install-on-linux.sh`](../../rpi/install-on-linux.sh) a [`rpi/install-on-rpi.sh`](../../rpi/install-on-rpi.sh).
- **Kiosk spouštěč a HDMI-CEC:** [`rpi/sferaplay-kiosk.sh`](../../rpi/sferaplay-kiosk.sh) a [`rpi/sferaplay-cec.py`](../../rpi/sferaplay-cec.py) pro ovládání TV ovladačem přes HDMI.
- **Offline konfigurace prvního spuštění:** Zkopíruj [`rpi/sferaplay.conf.example`](../../rpi/sferaplay.conf.example) na `/boot/firmware/sferaplay.conf` (Wi-Fi země/SSID/heslo, časové pásmo, SSH, HDMI-CEC a volitelně Emby účet). [`rpi/sferaplay-firstboot.sh`](../../rpi/sferaplay-firstboot.sh) soubor aplikuje a nahradí za `sferaplay.conf.applied` bez hesel.
- **Wi-Fi před přihlášením a dotykové ovládání:** Nastavení Wi-Fi rovnou z přihlašovací obrazovky, tažení prstem v seznamech a automatická detekce USB/BT klávesnice.
- **Systémová oprávnění a OTA:** [`rpi/sudoers-sferaplay`](../../rpi/sudoers-sferaplay) a [`rpi/50-sferaplay-nm.rules`](../../rpi/50-sferaplay-nm.rules) udělují jen minimální oprávnění pro NetworkManager, napájení a [`rpi/sferaplay-update.sh`](../../rpi/sferaplay-update.sh).

Podrobnosti viz [`rpi/README.md`](../../rpi/README.md).

---

## Cloudflare WAF návod (vzdálený přístup s vlastním tokenem)

<p align="center">
  <img src="../architecture-cf.svg" alt="Schéma LAN → Cloudflare WAF → Emby Server" width="100%" />
</p>

Zabezpeč Emby server vystavený přes **Cloudflare** (Tunnel nebo proxied DNS) tajným tokenem ve vlastní HTTP hlavičce. Boti, skenery a neoprávněné přístupy se zablokují na okraji sítě Cloudflare — bez otevírání portů na routeru.

### 1. Zpřístupni Emby přes Cloudflare

1. V [Cloudflare Zero Trust Dashboard](https://one.dash.cloudflare.com/) přejdi do **Networks → Tunnels** a vytvoř tunnel (např. `home-emby`).
2. Nainstaluj `cloudflared` na svůj domácí server.
3. V **Public Hostname** nastav směrování `emby.domena.cz` → `HTTP` → `192.168.1.50:8096`.

### 2. Vygeneruj token v SferaPlayu

1. Otevři **SferaPlay** → na přihlašovací obrazovce rozbal **Vzdálená adresa a vlastní token (Cloudflare)** (nebo v **Nastavení → Připojený Emby server a vzdálený přístup**).
2. Vyplň vzdálenou adresu (např. `https://emby.domena.cz`), ponech hlavičku `X-SferaPlay-Token` a klikni na **Vygenerovat**.
3. Klikni na **Kopírovat CF WAF pravidlo**.

### 3. Vytvoř WAF Custom Rule v Cloudflare

1. V [Cloudflare Dashboard](https://dash.cloudflare.com/) vyber doménu → **Security → WAF → Custom rules → Create rule**.
2. Vlož výraz (názvy hlaviček Cloudflare normalizuje na malá písmena):

   ```text
   (http.host eq "emby.domena.cz") and not any(http.request.headers["x-sferaplay-token"][*] eq "<TVŮJ_VYGENEROVANÝ_TOKEN>")
   ```

3. Vyber akci **Block** a klikni na **Deploy**.

### 4. Automatické přepínání LAN ↔ Remote

- Aplikace vždy nejdříve vyzkouší **lokální LAN** (limit **2 s**).
- Doma komunikuje přímo po LAN bez odesílání tokenu přes internet; mimo domov se automaticky přepne na **vzdálenou URL** s hlavičkou `X-SferaPlay-Token`.

---

## Přenos konfigurace (`SFERACFG:` a QR kód)

1. Na nastaveném zařízení otevři **Nastavení → Připojený Emby server a vzdálený přístup**.
2. **Naskenuj QR kód** telefonem nebo zkopíruj kód začínající **`SFERACFG:`**.
3. Na druhém zařízení jej vlož do pole **Import konfigu (`SFERACFG:...`)** a potvrď **Import**.

> Kód `SFERACFG:` obsahuje URL, název hlavičky, token i případný AI API klíč v Base64URL — **zacházej s ním jako s heslem**.

---

## Správa serveru a systémová nastavení

- **Správa Emby serveru:** přehled serveru, aktivních relací, naplánovaných úloh, knihoven, uživatelů a logů přímo v aplikaci.
- **Systémová nastavení (Linux / Raspberry Pi):** zobrazení, Wi-Fi, zvuk, Bluetooth, HDMI-CEC, SSH, časové pásmo, režim spánku / napájení a záloha / obnova konfigurace.

---

## Ovládání a klávesové zkratky

### Globálně (Desktop & TV)

| Klávesa | Akce |
| --- | --- |
| `↑` `↓` `←` `→` | Navigace po dlaždicích a panelech |
| `Enter` / `OK` | Potvrzení / otevření položky |
| `Home` / `Tv` / `Guide` | Zastavení přehrávání, zavření dialogů a návrat Domů |
| `Menu` / `Settings` / `Button13` | Otevření Nastavení / kontextového menu (na položce) |
| `Info` | Kontextové menu / informace o položce (včetně offline stahování) |
| `Bookmark` | Přidat / odebrat z oblíbených |
| `Esc` / `Backspace` / `Zpět` | Návrat zpět / zavření dialogu |
| `F2` / `Search` / `VoiceAssist` / `Assist` | Hlasové vyhledávání (jako digitální asistent funguje globálně) |
| `ProgRed` / `ProgGreen` / `ProgYellow` / `ProgBlue` | Hledání / Oblíbené / AI asistent / Aplikace a Soubory |
| `Button4` / `AllApps` | Vestavěný YouTube / Aplikace a Soubory |
| `Notification` / `TvTeletext` | Otevření obrazovky Počasí |
| `ChannelUp` / `PageUp` a `ChannelDown` / `PageDown` | Posun po stránkách nahoru / dolů |
| `MediaPlayPause` / `MediaPlay` | Play / Pause |
| `F11` nebo `Alt+Enter` *(Desktop)* | Přepnutí Fullscreen (stav se pamatuje) |
| `Alt+F4` *(Desktop)* | Ukončení s uložením pozice přehrávání a stavu okna |
| `Mezerník` *(Desktop, přehrávání)* | Play / Pause |

> **Tip:** Většinu ne-navigačních tlačítek na ovladači lze přemapovat na vlastní akci nebo libovolnou aplikaci v **Nastavení → Ovladač a mapování tlačítek**.

### Během přehrávání videa

| Klávesa | Akce |
| --- | --- |
| `Mezerník` / `MediaPlayPause` / `MediaPlay` / `MediaPause` | Play / Pause |
| `←` / `MediaRewind` *(skryté OSD)* | Skok zpět o **10 s** |
| `→` / `MediaFastForward` *(skryté OSD)* | Skok vpřed o **30 s** |
| `↑` / `↓` *(skryté OSD, více kapitol)* | Přesun po kapitolách (jinak zobrazí OSD) |
| `ChannelUp` / `PageUp` a `ChannelDown` / `PageDown` | Další / předchozí kapitola nebo epizoda |
| `MediaPrevious` / `MediaNext` | Předchozí / další kapitola nebo položka |
| `0`–`9` / `NumPad0`–`9` | Skok na **0 %** – **90 %** délky videa |
| `Enter` / `OK` / `Info` | Zobrazení OSD ovládání / informací |
| `Menu` / `Settings` / `Button13` | Otevření nabídky nástrojů přehrávání |
| `Captions` / `TvTeletext` / `ProgGreen` | Výběr titulků |
| `MediaAudioTrack` / `ProgRed` | Výběr zvukové stopy |
| `ProgYellow` | Přeskočit intro (v okně intra), jinak synchronizace zvuku/titulků |
| `ProgBlue` | Kapitoly / OSD |
| `Bookmark` | Přidat / odebrat z oblíbených |
| `Backspace` / `MediaStop` | Zastavení přehrávání |

---

## Kompilace a spuštění

### Požadavky

- **JDK 17** (Eclipse Temurin 17)
- **Android SDK** s platformou **`android-37.1`**
- *(Volitelně)* **VLC Media Player** / **mpv** jako záložní přehrávač na Desktopu
- *(Volitelně pro instalátory)* WiX Toolset (Windows `.msi`), `fakeroot binutils` (Linux `.deb`), `hdiutil`/`codesign` (macOS `.dmg`)

### Příkazy

```bash
git clone https://github.com/Veisen/SferaPlay.git
cd SferaPlay

# Android APK
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk

# Desktop
./gradlew :desktopApp:run
./gradlew :desktopApp:compileKotlin
./gradlew :desktopApp:packageMsi           # Windows
./gradlew :desktopApp:packageDeb           # Linux
./gradlew :desktopApp:createDistributable  # macOS

# Testy
./gradlew :shared:desktopTest
```

*(Na Windows použij `.\gradlew.bat`. Pokud má uživatelský profil diakritiku, `:shared:desktopTest` může lokálně selhat kvůli cestě k JVM; na Linux CI prochází.)*

### Lokální podpis Release APK

Vytvoř v kořeni projektu soubor `keystore.properties` *(v `.gitignore`, necommituj!)*:

```properties
storeFile=sferaplay-release.jks
storePassword=<HESLO_KEYSTORU>
keyAlias=<ALIAS_KLICE>
keyPassword=<HESLO_KLICE>
```

---

## CI/CD (GitHub Actions)

- **[`.github/workflows/build.yml`](../../.github/workflows/build.yml):** staví Android APK (`release` při nastavených secrets, jinak `debug`), Windows `.msi` + `.sha256`, Linux `.deb` + `.sha256` (včetně `:shared:desktopTest`) a macOS `.dmg` (ad-hoc podpis). Na tagu `v*` publikuje GitHub Release.
- **[`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml):** na `ubuntu-24.04-arm` staví `SferaPlay-RPi-arm64.tar.gz` (+ `.sha256`) a bootovatelný obraz `SferaPlay-RPi-arm64.img.xz`.
- **Android secrets:** `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

---

## Umístění dat a cache

| Typ dat | Android | Desktop / Raspberry Pi |
| --- | --- | --- |
| **Offline stahování** | `Android/data/cz.sferaplay/files/Download/SferaPlay/` | `~/Downloads/SferaPlay/` |
| **Cache knihovny** | `<app cache>/sferaplay_cache/` | `~/.sferaplay/cache/` |
| **Index stažených souborů** | `downloads.json` | `downloads.json` |

---

## Architektura projektu

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS · RPi Kiosk)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Obrazovky, OSD, OSK, dialogy, QR"]
    Shared --> I18N["i18n/ — AppLanguage a 9 jazyků AppStrings"]
    Shared --> State["state/ — SferaAppViewModel"]
    Shared --> Emby["emby/ — API klient, DeviceProfile, LAN failover"]
    Shared --> Voice["voice/ — Hlasové příkazy & AI asistent"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + libVLC/mpv fallback · Vosk · LinuxSystemControls"]
```

### Klíčové knihovny

- **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`
- **Ktor** `3.6.2`, **Coil 3** `3.3.0`, **kotlinx.coroutines** `1.11.0`, **kotlinx.serialization** `1.13.0`, **kotlinx.datetime** `0.8.0`
- **AndroidX Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **Car App** `1.7.0`, **TV Material** `1.1.0`, **DataStore** `1.3.0`
- **MediaMP (`libmpv`)** `0.6.0`, **vlcj** `4.12.1` (fallback), **Vosk** `0.3.45`, **ZXing core** `3.6.0`, **NewPipeExtractor** `0.27.2`, **smbj** `0.15.0`

---

## Časté problémy a FAQ

- **Chyba Skiko redraweru na starším Windows GPU při `libmpv`:** Spusť aplikaci s `-Dskiko.renderApi=OPENGL` (zachová D3D11VA dekódování).
- **`libVLC` fallback hlásí chybějící VLC:** Nainstaluj 64-bit VLC z `videolan.org` nebo zadej cestu v **Nastavení**.
- **Aktualizace vrací HTTP 404:** GitHub repozitář musí být veřejný a obsahovat publikovaný release tag se správnými artefakty.
- **Na Androidu nechodí notifikace o stahování:** Povol oprávnění `POST_NOTIFICATIONS` v systémovém nastavení aplikace.
- **V Android Auto je jen hudba:** Bezpečnostní omezení Android Auto dovoluje pouze audio (`MediaLibraryService`).
- **Chyba podpisu při upgradu APK:** Pokud byl dříve nainstalován debug build, odinstaluj jej jednou a poté nainstaluj podepsaný release build.

---

## Licence

Copyright © 2026 **Zdeněk Klabačka (Veisen)**

Tento projekt je licencován pod **GNU General Public License v3.0 nebo novější (`GPL-3.0-or-later`)** — úplné znění najdeš v souboru [LICENSE](../../LICENSE).

> Knihovny třetích stran si zachovávají své původní licence (včetně GPL-3.0 pro `NewPipeExtractor`, `vlcj` a Linux x64 runtime `libmpv`; LGPL pro Windows/macOS `libmpv`; Apache-2.0 pro `Vosk`, Ktor, Coil, AndroidX a Kotlin/Compose knihovny).
