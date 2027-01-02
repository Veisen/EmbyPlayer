<p align="center">
  <img src="../screenshots/home.png" alt="SferaPlay — Écran d'accueil" width="100%" />
</p>

<p align="center">
  <a href="../../README.md">English</a> |
  <a href="README.cs.md">Čeština</a> |
  <a href="README.sk.md">Slovenčina</a> |
  <a href="README.de.md">Deutsch</a> |
  <a href="README.pl.md">Polski</a> |
  <a href="README.es.md">Español</a> |
  <strong>Français</strong> |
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
  <img alt="Langues" src="https://img.shields.io/badge/Langues-9-2EA44F" />
  <a href="../../LICENSE"><img alt="License: GPL v3" src="https://img.shields.io/badge/License-GPLv3-blue.svg" /></a>
</p>

Un client multiplateforme rapide et moderne pour **Emby Server** et **Jellyfin Server**. L'interface et la logique partagées en **Kotlin Multiplatform + Compose Multiplatform** alimentent **Android (téléphone, tablette, Android TV, audio Android Auto)**, **Bureau (Windows, Linux, macOS)** et un **kiosque Raspberry Pi / Linux** depuis une seule base de code.

---

## Sommaire

- [Captures d'écran](#captures-décran)
- [Fonctionnalités principales](#fonctionnalités-principales)
- [Langues et clavier visuel](#langues-et-clavier-visuel)
- [Plateformes et moteurs de lecture](#plateformes-et-moteurs-de-lecture)
- [Lecteur YouTube intégré](#lecteur-youtube-intégré)
- [Mise à jour intégrée](#mise-à-jour-intégrée)
- [Mode kiosque Raspberry Pi / Linux](#mode-kiosque-raspberry-pi--linux)
- [Guide Cloudflare WAF (accès distant avec jeton)](#guide-cloudflare-waf-accès-distant-avec-jeton)
- [Transfert de configuration (`SFERACFG:` et QR code)](#transfert-de-configuration-sferacfg-et-qr-code)
- [Administration serveur et contrôles système](#administration-serveur-et-contrôles-système)
- [Contrôles et raccourcis clavier](#contrôles-et-raccourcis-clavier)
- [Compilation et exécution](#compilation-et-exécution)
- [CI/CD (GitHub Actions)](#cicd-github-actions)
- [Emplacement des données et du cache](#emplacement-des-données-et-du-cache)
- [Architecture du projet](#architecture-du-projet)
- [FAQ et dépannage](#faq-et-dépannage)

---

## Captures d'écran

<table>
  <tr>
    <td width="50%"><img src="../screenshots/detail.png" alt="Détail du média" width="100%" /><br /><sub><b>Détail</b> — badges 4K HDR, pistes audio/sous-titres et chapitres</sub></td>
    <td width="50%"><img src="../screenshots/player.png" alt="Lecteur OSD" width="100%" /><br /><sub><b>Lecteur OSD</b> — Direct Play, passthrough et barre de progression</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="../screenshots/settings.png" alt="Paramètres" width="100%" /><br /><sub><b>Paramètres</b> — sous-titres, 9 langues et options de lecture</sub></td>
    <td width="50%"><img src="../screenshots/login.png" alt="Connexion" width="100%" /><br /><sub><b>Connexion</b> — découverte LAN, URL Cloudflare et sélecteur de langue</sub></td>
  </tr>
</table>

---

## Fonctionnalités principales

- **Interface adaptative TV, tactile et souris** — navigation D-Pad fluide sur Android TV, gestes tactiles (glisser pour défiler) sur téléphones/tablettes/kiosques et prise en charge de la souris sur bureau (`Shift` + molette, flèches `‹`/`›`).
- **Direct Play, Direct Stream et transcodage** — limite de débit, résolution max (4K / 1080p / 720p / 480p), HEVC préféré et changement automatique de résolution/fréquence TV.
- **Audio Passthrough** — AC-3, E-AC-3, TrueHD, DTS et DTS-HD avec fallback PCM multicanal et décalage audio/sous-titres.
- **Enchaînement de séries** — lecture automatique de l'épisode suivant **même entre les saisons** (`S01E10 → S02E01`) et option **« Vous regardez toujours ? »** (3e par défaut ; `Désactivé` / `2`–`6`) avec compte à rebours de 60 s.
- **Téléchargements hors ligne avec notifications** — depuis les détails et le menu contextuel, suivis dans l'application et dans l'OS.
- **Cloudflare WAF + bascule LAN** — teste d'abord le LAN local (2 s) puis bascule automatiquement sur l'URL distante avec `X-SferaPlay-Token`.
- **Recherche vocale et assistant IA** — reconnaissance vocale Android et **Vosk** hors ligne sur bureau. Assistant compatible **Gemini**, **Groq**, **OpenAI**, **OpenRouter**, **Ollama (local)** et APIs compatibles OpenAI.
- **Lanceur Android TV, assistant numérique & boutons remappables** — alias `HOME` (`cz.sferaplay/.HomeLauncherAlias`), tiroir d'applications, `SferaVoiceInteractionService` (`ACTION_ASSIST` pour le bouton micro) et remappage personnalisable des touches de télécommande (dont `TV` G10, apprentissage et interception globale via Accessibilité).
- **Météo & GeoIP** — écran Open-Meteo avec recherche de ville, °C/°F et affichages heure/date/météo en barre supérieure, écran de veille et lecteur.
- **Extras** — MediaSegments (passer l'intro/générique), aperçu de la timeline, vitesse de lecture, minuterie de veille, bandes-annonces, listes de lecture, téléchargement et style des sous-titres, verrouillage parental (PIN), cache disque et plein écran sans bordure sur Windows.

---

## Langues et clavier visuel

SferaPlay intègre **9 langues** plus la détection automatique du système (`AUTO`, repli sur l'anglais) avec **changement instantané sans redémarrage** :

`AUTO` · `EN` (English) · `CS` (Čeština) · `SK` (Slovenčina) · `DE` (Deutsch) · `PL` (Polski) · `ES` (Español) · `FR` (Français) · `UK` (Українська) · `RU` (Русский)

- Sélection via le menu déroulant sur l'**écran de connexion** ou dans les **Paramètres**.
- **Clavier visuel (`OnScreenKeyboard`)** avec cyrillique (`UK`, `RU`), diacritiques latins (`ç à è ...`) et **3 modes** : `AUTO` (détection hotplug clavier USB/BT toutes les 3 s sous Linux/RPi), `ALWAYS`, `NEVER`.

---

## Plateformes et moteurs de lecture

| Plateforme | Moteur vidéo / audio | Notes |
| --- | --- | --- |
| **Android TV** | Media3 / ExoPlayer + `nextlib-media3ext` (FFmpeg) | D-Pad, changement résolution/Hz, Audio Passthrough |
| **Android téléphone / tablette** | Media3 / ExoPlayer + `nextlib-media3ext` | Interface tactile, PiP, `POST_NOTIFICATIONS` |
| **Android Auto** | `SferaMediaLibraryService` (Media3) | **Audio uniquement** (musique, livres audio, podcasts) |
| **Windows / Linux / macOS** | **libmpv** intégré (`MediaMP`) + fallback `libVLC` / `mpv` | D3D11VA / VideoToolbox / VAAPI, en-têtes Cloudflare natifs, plein écran Windows |
| **Raspberry Pi / Linux Kiosk** | **libmpv** intégré (`MediaMP`) arm64/x64 | Lanceur kiosque, HDMI-CEC, tactile, config hors ligne, OTA |

---

## Lecteur YouTube intégré

Basé sur **NewPipeExtractor** : Tendances, Recherche, Chaînes, Playlists, Abonnements, Historique, **SponsorBlock**, **Masquer les Shorts** et connexion **Google OAuth 2.0 Device Flow / QR**.

---

## Mise à jour intégrée

Vérification et installation des mises à jour avec **contrôle SHA-256** et messages d'erreur clairs :
- **Windows :** `.msi`
- **Linux Desktop :** `.deb` via `pkexec`
- **Raspberry Pi Kiosk :** `.tar.gz` via [`rpi/sferaplay-update.sh`](../../rpi/sferaplay-update.sh)
- **Android :** `.apk` via l'installateur système

---

## Mode kiosque Raspberry Pi / Linux

Scripts dans [`rpi/`](../../rpi/) :
- [`rpi/build-image.sh`](../../rpi/build-image.sh) et [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml) — image Raspberry Pi OS Lite (arm64).
- [`rpi/install-on-linux.sh`](../../rpi/install-on-linux.sh) et [`rpi/install-on-rpi.sh`](../../rpi/install-on-rpi.sh) — installation sur un Linux existant.
- [`rpi/sferaplay-kiosk.sh`](../../rpi/sferaplay-kiosk.sh) et [`rpi/sferaplay-cec.py`](../../rpi/sferaplay-cec.py) — kiosque et HDMI-CEC.
- [`rpi/sferaplay.conf.example`](../../rpi/sferaplay.conf.example) → `/boot/firmware/sferaplay.conf` (appliqué par [`rpi/sferaplay-firstboot.sh`](../../rpi/sferaplay-firstboot.sh) puis renommé en `sferaplay.conf.applied` sans mots de passe).
- Wi-Fi avant connexion, défilement tactile, [`rpi/sudoers-sferaplay`](../../rpi/sudoers-sferaplay) et [`rpi/50-sferaplay-nm.rules`](../../rpi/50-sferaplay-nm.rules). Voir [`rpi/README.md`](../../rpi/README.md).

---

## Guide Cloudflare WAF (accès distant avec jeton)

<p align="center">
  <img src="../architecture-cf.svg" alt="LAN → Cloudflare WAF → Emby Server" width="100%" />
</p>

1. Créez un **Cloudflare Tunnel (`cloudflared`)** redirigeant `emby.domaine.fr` → `HTTP` → `192.168.1.50:8096`.
2. Dans SferaPlay, saisissez l'URL distante et l'en-tête `X-SferaPlay-Token`, cliquez sur **Générer** puis **Copier la règle CF WAF**.
3. Dans **Cloudflare Dashboard → Security → WAF → Custom rules**, créez une règle **Block** :

   ```text
   (http.host eq "emby.domaine.fr") and not any(http.request.headers["x-sferaplay-token"][*] eq "<VOTRE_JETON>")
   ```

4. L'application teste d'abord le LAN local (2 s) puis bascule sur Cloudflare à l'extérieur.

---

## Transfert de configuration (`SFERACFG:` et QR code)

Dans **Paramètres → Serveur Emby connecté et accès distant**, scannez le **QR code** ou copiez le code **`SFERACFG:`** puis importez-le sur un autre appareil. *Traitez-le comme un mot de passe.*

---

## Administration serveur et contrôles système

- **Admin serveur Emby :** infos serveur, sessions actives, tâches planifiées, bibliothèques, utilisateurs et journaux.
- **Contrôles système (Linux / RPi) :** affichage, Wi-Fi, audio, Bluetooth, HDMI-CEC, SSH, fuseau horaire, alimentation et sauvegarde/restauration.

---

## Contrôles et raccourcis clavier

| Touche | Global | Pendant la lecture |
| --- | --- | --- |
| `↑` `↓` `←` `→` | Navigation | `←` -10 s / `→` +30 s / `↑↓` chapitres |
| `Entrée` / `OK` | Confirmer | Afficher l'OSD |
| `Espace` | Lecture / Pause *(Bureau)* | Lecture / Pause |
| `Échap` / `Retour` | Retour | Arrêter la lecture |
| `F2` / `Search` | Recherche vocale | — |
| `F11` / `Alt+Entrée` | Plein écran *(Bureau)* | Plein écran *(Bureau)* |

---

## Compilation et exécution

Requiert **JDK 17** et **Android SDK `android-37.1`**.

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

Pour signer les APK localement, créez `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`, ignoré par git).

---

## CI/CD (GitHub Actions)

- [`.github/workflows/build.yml`](../../.github/workflows/build.yml) : APK Android, `.msi` Windows, `.deb` Linux + tests, `.dmg` macOS et GitHub Release sur les tags `v*`.
- [`.github/workflows/build-rpi-image.yml`](../../.github/workflows/build-rpi-image.yml) : `SferaPlay-RPi-arm64.tar.gz` + `.img.xz` sur `ubuntu-24.04-arm`.
- Secrets Android : `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

---

## Emplacement des données et du cache

| Type de données | Android | Bureau / Raspberry Pi |
| --- | --- | --- |
| **Téléchargements hors ligne** | `Android/data/cz.sferaplay/files/Download/SferaPlay/` | `~/Downloads/SferaPlay/` |
| **Cache de bibliothèque** | `<app cache>/sferaplay_cache/` | `~/.sferaplay/cache/` |
| **Index** | `downloads.json` | `downloads.json` |

---

## Architecture du projet

```mermaid
flowchart TD
    Shared[":shared<br/>(Kotlin Multiplatform + Compose UI)"]
    App[":app<br/>(Android · TV · Auto Audio)"]
    Desktop[":desktopApp<br/>(Windows · Linux · macOS · RPi Kiosk)"]

    App --> Shared
    Desktop --> Shared

    Shared --> UI["ui/ — Écrans, OSD, OSK, modales, QR"]
    Shared --> I18N["i18n/ — AppLanguage et 9 langues AppStrings"]
    Shared --> State["state/ — SferaAppViewModel"]
    Shared --> Emby["emby/ — Client API, DeviceProfile, bascule LAN"]
    Shared --> Voice["voice/ — Commandes vocales & assistant IA"]
    App --> Media3["Media3 / ExoPlayer + nextlib · MediaLibraryService"]
    Desktop --> MPV["MediaMP (bundled libmpv) + fallback libVLC/mpv · Vosk · LinuxSystemControls"]
```

Bibliothèques clés : **Kotlin** `2.5.0`, **AGP** `9.5.3`, **Compose Multiplatform** `1.13.0`, **Ktor** `3.6.2`, **Coil 3** `3.3.0`, **Media3** `1.11.1` + **nextlib-media3ext** `1.11.1-0.19.0`, **MediaMP** `0.6.0`, **vlcj** `4.12.1`, **Vosk** `0.3.45`, **ZXing** `3.6.0`, **NewPipeExtractor** `0.27.2`.

---

## FAQ et dépannage

- **Erreur Skiko redrawer sur un ancien GPU Windows :** Lancez avec `-Dskiko.renderApi=OPENGL`.
- **Le fallback `libVLC` ne trouve pas VLC :** Installez VLC 64 bits depuis `videolan.org` ou définissez le chemin dans les **Paramètres**.
- **La mise à jour renvoie HTTP 404 :** Le dépôt GitHub doit être public et contenir une release avec les fichiers `.sha256`.
- **Pas de notifications de téléchargement sous Android :** Activez `POST_NOTIFICATIONS` dans les paramètres système.
- **Android Auto n'affiche que l'audio :** Limitation de sécurité pour la conduite.
- **Erreur de signature lors de la mise à jour APK :** Désinstallez la version debug une fois avant d'installer l'APK release signé.

---

## Licence

Copyright © 2026 **Zdeněk Klabačka (Veisen)** — sous licence **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**, voir [LICENSE](../../LICENSE).
