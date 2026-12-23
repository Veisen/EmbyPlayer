# Buildroot `BR2_EXTERNAL` kostra (experimentální)

Tato složka obsahuje minimální **Buildroot `BR2_EXTERNAL`** kostru pro extrémně ořezaný obraz **Raspberry Pi 4 (64-bit)**.

> **Doporučení pro běžné použití:** Použij raději připravenou cestu v [../rpi/README.md](../rpi/README.md) (Raspberry Pi OS Lite 64-bit + `cage`). Získáš tak plné hardwarové dekódování **4K 10-bit HEVC**, podporu RPi 4 i RPi 5 jedním obrazem a funkční OpenJDK 17+ bez ruční údržby balíčků.

## Co Buildroot umí bez problémů
- `cage` (Wayland kiosk) + `wlr-randr` (změna rozlišení/Hz)
- `NetworkManager` (`nmcli` pro Wi-Fi)
- `PipeWire` + `WirePlumber` (`wpctl` pro zvuk)
- `BlueZ` (`bluetoothctl` pro Bluetooth)
- `libcec` (`cec-client` → `/dev/uinput` přes [../rpi/embyplayer-cec.py](../rpi/embyplayer-cec.py))
- `mpv`, `openssh`, `sudo`, `polkit`, `systemd`

Stejný `LinuxSystemControls` backend v EmbyPlayeru proto funguje identicky na RPi OS Lite i na Buildrootu.

## Známá omezení Buildrootu pro EmbyPlayer
1. **Chybějící downstream RPi 4 HEVC patche v upstream FFmpeg** — bez přidaných RPi/LibreELEC FFmpeg patchů nemusí fungovat plynulé HW 4K 10-bit HEVC dekódování.
2. **OpenJDK 17+ ARM64** — Buildroot standardně nemá aktuální `openjdk-17` balíček pro Compose Desktop. Pro dokončení je potřeba přidat vlastní `package/temurin-jdk/` balíček (stažení `OpenJDK17U-jre_aarch64_linux_hotspot_*.tar.gz`) nebo přibalit self-contained runtime z `:desktopApp:createDistributable` do rootfs overlay (`/opt/embyplayer`).
3. **Jádro v `embyplayer_rpi4_defconfig`** — řádek `BR2_LINUX_KERNEL_CUSTOM_TARBALL=y` vyžaduje doplnit konkrétní `BR2_LINUX_KERNEL_CUSTOM_TARBALL_LOCATION` na tarball větve `raspberrypi/linux` (`rpi-6.6.y` nebo novější).

## Základní použití
```bash
git clone https://github.com/buildroot/buildroot.git
cd buildroot
make BR2_EXTERNAL=/cesta/k/EmbyPlayer/buildroot embyplayer_rpi4_defconfig
make menuconfig   # doplnit BR2_LINUX_KERNEL_CUSTOM_TARBALL_LOCATION a rootfs overlay s /opt/embyplayer
make -j$(nproc)
```
