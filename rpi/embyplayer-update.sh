#!/usr/bin/env bash
set -euo pipefail

# Bezpečný aktualizační helper pro EmbyPlayer Kiosk (spouštěný přes sudo -n).
# Použití: sudo /usr/local/bin/embyplayer-update.sh /tmp/embyplayer-update-<verze>.tar.gz [sha256|none]

if [ "$(id -u)" -ne 0 ]; then
    echo "Chyba: skript musí běžet jako root." >&2
    exit 1
fi

ARCHIVE="${1:-}"
EXPECTED_SHA256="${2:-none}"
INSTALL_DIR="/opt/embyplayer"
STAGE_DIR="/opt/embyplayer.new"
BACKUP_DIR="/opt/embyplayer.bak"
LOG_FILE="/var/log/embyplayer-update.log"

log() {
    local msg="[$(date -Is)] $*"
    echo "$msg"
    echo "$msg" >>"$LOG_FILE" 2>/dev/null || true
}

if [ -z "$ARCHIVE" ]; then
    echo "Chyba: nebyla předána cesta k archivu." >&2
    exit 1
fi

if [[ ! "$ARCHIVE" =~ ^/tmp/embyplayer-update-[A-Za-z0-9._-]+\.tar\.gz$ ]]; then
    echo "Chyba: nepovolená cesta k archivu: $ARCHIVE" >&2
    exit 1
fi

if [ -L "$ARCHIVE" ] || [ ! -f "$ARCHIVE" ]; then
    echo "Chyba: archiv neexistuje nebo je symlink: $ARCHIVE" >&2
    exit 1
fi

if [ "$EXPECTED_SHA256" != "none" ] && [ -n "$EXPECTED_SHA256" ]; then
    if [[ ! "$EXPECTED_SHA256" =~ ^[0-9a-fA-F]{64}$ ]]; then
        echo "Chyba: neplatný formát SHA-256." >&2
        exit 1
    fi
    ACTUAL_SHA256="$(sha256sum "$ARCHIVE" | awk '{print tolower($1)}')"
    EXPECTED_LOWER="$(echo "$EXPECTED_SHA256" | tr '[:upper:]' '[:lower:]')"
    if [ "$ACTUAL_SHA256" != "$EXPECTED_LOWER" ]; then
        rm -f "$ARCHIVE"
        echo "Chyba: SHA-256 součet archivu nesouhlasí." >&2
        exit 1
    fi
fi

# Kontrola proti path traversal a absolutním cestám v archivu
while IFS= read -r entry; do
    if [[ "$entry" == /* ]] || [[ "$entry" == ".." ]] || [[ "$entry" == ../* ]] || [[ "$entry" == */../* ]] || [[ "$entry" == */.. ]]; then
        echo "Chyba: archiv obsahuje nebezpečnou cestu: $entry" >&2
        exit 1
    fi
done < <(tar -tzf "$ARCHIVE")

rm -rf "$STAGE_DIR"
TMP_EXTRACT="$(mktemp -d /opt/.embyplayer-extract.XXXXXX)"
cleanup() {
    rm -rf "$TMP_EXTRACT"
}
trap cleanup EXIT

log "Rozbaluji aktualizaci z $ARCHIVE..."
tar -xzf "$ARCHIVE" -C "$TMP_EXTRACT" --no-same-owner

if [ -x "$TMP_EXTRACT/bin/SferaPlay" ]; then
    SRC_DIR="$TMP_EXTRACT"
    BIN_NAME="SferaPlay"
elif [ -x "$TMP_EXTRACT/SferaPlay/bin/SferaPlay" ]; then
    SRC_DIR="$TMP_EXTRACT/SferaPlay"
    BIN_NAME="SferaPlay"
elif [ -x "$TMP_EXTRACT/bin/EmbyPlayer" ]; then
    SRC_DIR="$TMP_EXTRACT"
    BIN_NAME="EmbyPlayer"
elif [ -x "$TMP_EXTRACT/EmbyPlayer/bin/EmbyPlayer" ]; then
    SRC_DIR="$TMP_EXTRACT/EmbyPlayer"
    BIN_NAME="EmbyPlayer"
else
    echo "Chyba: archiv neobsahuje bin/SferaPlay ani bin/EmbyPlayer." >&2
    exit 1
fi

mv "$SRC_DIR" "$STAGE_DIR"
chown -R root:root "$STAGE_DIR"
chmod -R a+rX "$STAGE_DIR"
chmod +x "$STAGE_DIR/bin/$BIN_NAME"

# Atomické přepnutí se zálohou předchozí verze pro případný ruční rollback
rm -rf "$BACKUP_DIR"
if [ -d "$INSTALL_DIR" ]; then
    mv "$INSTALL_DIR" "$BACKUP_DIR"
fi
if ! mv "$STAGE_DIR" "$INSTALL_DIR"; then
    if [ -d "$BACKUP_DIR" ] && [ ! -d "$INSTALL_DIR" ]; then
        mv "$BACKUP_DIR" "$INSTALL_DIR" || true
    fi
    echo "Chyba: nepodařilo se přesunout novou verzi do $INSTALL_DIR." >&2
    exit 1
fi

rm -f "$ARCHIVE"
log "Aktualizace úspěšně nainstalována do $INSTALL_DIR (záloha: $BACKUP_DIR)."
exit 0
