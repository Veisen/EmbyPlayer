#!/usr/bin/env bash
set -euo pipefail

# Sestaví flashovatelný obraz SferaPlay-RPi-arm64.img.xz na základě oficiálního Raspberry Pi OS Lite (64-bit).
# Vyžaduje Linux (x86_64 nebo arm64) s root právy a balíčky: curl, xz-utils, parted, dosfstools, e2fsprogs, qemu-user-static.
#
# Použití:
#   sudo ./rpi/build-image.sh <cesta-k-desktopApp-distributable> [výstupní-soubor.img.xz]

if [ "$(id -u)" -ne 0 ]; then
    echo "Tento skript musí běžet jako root (použijte sudo)." >&2
    exit 1
fi

DIST_DIR="${1:-}"
OUT_IMG_XZ="${2:-SferaPlay-RPi-arm64.img.xz}"
BASE_URL="${RASPIOS_IMAGE_URL:-https://downloads.raspberrypi.com/raspios_lite_arm64_latest}"

if [ -z "$DIST_DIR" ] || [ ! -d "$DIST_DIR" ]; then
    echo "Chyba: Zadejte existující adresář z :desktopApp:createDistributable" >&2
    exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORK_DIR="$(mktemp -d)"
MOUNT_DIR="$WORK_DIR/mnt"
LOOP_DEV=""

cleanup() {
    set +e
    if mountpoint -q "$MOUNT_DIR/boot/firmware"; then umount "$MOUNT_DIR/boot/firmware"; fi
    if mountpoint -q "$MOUNT_DIR/dev/pts"; then umount "$MOUNT_DIR/dev/pts"; fi
    if mountpoint -q "$MOUNT_DIR/dev"; then umount "$MOUNT_DIR/dev"; fi
    if mountpoint -q "$MOUNT_DIR/proc"; then umount "$MOUNT_DIR/proc"; fi
    if mountpoint -q "$MOUNT_DIR/sys"; then umount "$MOUNT_DIR/sys"; fi
    if mountpoint -q "$MOUNT_DIR"; then umount "$MOUNT_DIR"; fi
    if [ -n "$LOOP_DEV" ]; then losetup -d "$LOOP_DEV"; fi
    rm -rf "$WORK_DIR"
}
trap cleanup EXIT

echo "=== 1/5 Stahuji Raspberry Pi OS Lite (64-bit) ==="
curl -fSL "$BASE_URL" -o "$WORK_DIR/base.img.xz"
xz -d "$WORK_DIR/base.img.xz"
IMG_FILE="$WORK_DIR/base.img"

echo "=== 2/5 Zvětšuji obraz o 1.5 GB pro EmbyPlayer a balíčky ==="
truncate -s +1536M "$IMG_FILE"
parted -s "$IMG_FILE" resizepart 2 100%

LOOP_DEV="$(losetup -fP --show "$IMG_FILE")"
e2fsck -fy "${LOOP_DEV}p2"
resize2fs "${LOOP_DEV}p2"

echo "=== 3/5 Připojuji souborový systém ==="
mkdir -p "$MOUNT_DIR"
mount "${LOOP_DEV}p2" "$MOUNT_DIR"
mkdir -p "$MOUNT_DIR/boot/firmware"
mount "${LOOP_DEV}p1" "$MOUNT_DIR/boot/firmware"

mount --bind /dev "$MOUNT_DIR/dev"
mount --bind /dev/pts "$MOUNT_DIR/dev/pts"
mount -t proc proc "$MOUNT_DIR/proc"
mount -t sysfs sysfs "$MOUNT_DIR/sys"

# Pro x86_64 build host zkopírujeme qemu-aarch64-static
if [ "$(uname -m)" != "aarch64" ] && [ -f /usr/bin/qemu-aarch64-static ]; then
    cp /usr/bin/qemu-aarch64-static "$MOUNT_DIR/usr/bin/"
fi

# DNS uvnitř chrootu
cp -L /etc/resolv.conf "$MOUNT_DIR/etc/resolv.conf" || true

echo "=== 4/5 Kopíruji EmbyPlayer & spouštím instalaci v chrootu ==="
rm -rf "$MOUNT_DIR/opt/embyplayer" "$MOUNT_DIR/tmp/emby-rpi"
mkdir -p "$MOUNT_DIR/opt/embyplayer" "$MOUNT_DIR/tmp/emby-rpi"
cp -a "$DIST_DIR"/. "$MOUNT_DIR/opt/embyplayer/"
cp -a "$SCRIPT_DIR"/. "$MOUNT_DIR/tmp/emby-rpi/"
chmod +x "$MOUNT_DIR/tmp/emby-rpi/install-on-rpi.sh"

chroot "$MOUNT_DIR" /tmp/emby-rpi/install-on-rpi.sh --config-txt --enable-cec --disable-firstboot-wizard

echo "=== Kontrola výsledné konfigurace kiosku ==="
chroot "$MOUNT_DIR" bash -c '
    echo "emby user      : $(id emby 2>&1 || true)"
    echo "SferaPlay bin  : $(ls -l /opt/embyplayer/bin/SferaPlay /opt/embyplayer/bin/EmbyPlayer 2>&1 || true)"
    echo "cage           : $(command -v cage 2>&1 || echo CHYBI)"
    echo "Xwayland       : $(command -v Xwayland 2>&1 || echo CHYBI)"
    echo "libGL          : $(ldconfig -p 2>/dev/null | grep -m1 "libGL\.so\.1" || echo CHYBI)"
    echo "default target : $(systemctl get-default 2>&1 || true)"
    echo "getty@tty1     : $(systemctl is-enabled getty@tty1.service 2>&1 || true)"
    echo "userconfig     : $(systemctl is-enabled userconfig.service 2>&1 || true)"
    echo "cloud-init dis : $(test -f /etc/cloud/cloud-init.disabled && echo ANO || echo NE)"
    echo "autologin.conf :"
    cat /etc/systemd/system/getty@tty1.service.d/autologin.conf 2>&1 || true
    echo "config.txt tail:"
    tail -n 10 /boot/firmware/config.txt 2>&1 || true
'

# Vyčištění dočasných souborů a apt cache pro menší výsledný obraz
rm -rf "$MOUNT_DIR/tmp/emby-rpi"
chroot "$MOUNT_DIR" apt-get clean
rm -rf "$MOUNT_DIR/var/lib/apt/lists/"*
if [ "$(uname -m)" != "aarch64" ]; then
    rm -f "$MOUNT_DIR/usr/bin/qemu-aarch64-static"
fi

echo "=== 5/5 Odpojuji a komprimuji $OUT_IMG_XZ ==="
sync
umount "$MOUNT_DIR/boot/firmware"
umount "$MOUNT_DIR/dev/pts"
umount "$MOUNT_DIR/dev"
umount "$MOUNT_DIR/proc"
umount "$MOUNT_DIR/sys"
umount "$MOUNT_DIR"
losetup -d "$LOOP_DEV"
LOOP_DEV=""

xz -T0 -6 -c "$IMG_FILE" >"$OUT_IMG_XZ"
ls -lh "$OUT_IMG_XZ"
echo "Obraz připraven: $OUT_IMG_XZ"
