#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUTPUT="${1:-$ROOT/Lista-v1.6.0-original.apk}"
case "$OUTPUT" in /*) ;; *) OUTPUT="$ROOT/$OUTPUT" ;; esac
mkdir -p "$(dirname "$OUTPUT")"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

cat "$ROOT"/lista-binaries.zip.part-* > "$TMP_DIR/lista-binaries.zip"
unzip -tq "$TMP_DIR/lista-binaries.zip"
unzip -q "$TMP_DIR/lista-binaries.zip" -d "$TMP_DIR/unpacked"
APK_ROOT="$TMP_DIR/unpacked/binaries"

for required in AndroidManifest.xml resources.arsc classes.dex META-INF/LISTA.RSA META-INF/LISTA.SF META-INF/MANIFEST.MF; do
  [[ -s "$APK_ROOT/$required" ]] || { echo "Missing APK entry: $required" >&2; exit 1; }
done

# The archive contains the original APK entry payloads under binaries/. Repack
# those entries at APK root; the v1 META-INF signature entries are retained.
(
  cd "$APK_ROOT"
  find . -type f -print0 | xargs -0 zip -q -X -9 "$OUTPUT"
)
unzip -tq "$OUTPUT"
echo "Reassembled original APK: $OUTPUT"
echo "Note: the original payload is reassembled, but it needs a new signature for installation (the original v2/v3 signing block/private key are not in the parts). It does not contain the new PDF/OCR Java changes."
