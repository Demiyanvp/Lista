#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

cat "$ROOT"/lista-binaries.zip.part-* > "$TMP_DIR/lista-binaries.zip"
unzip -tq "$TMP_DIR/lista-binaries.zip"
unzip -q "$TMP_DIR/lista-binaries.zip" -d "$TMP_DIR/unpacked"
BINARY_ROOT="$TMP_DIR/unpacked/binaries"

mkdir -p "$ROOT/app/src/main/assets" "$ROOT/app/src/main/jniLibs" "$ROOT/app/src/main/res"
cp -a "$BINARY_ROOT/assets/." "$ROOT/app/src/main/assets/"
cp -a "$BINARY_ROOT/lib/." "$ROOT/app/src/main/jniLibs/"
cp -a "$BINARY_ROOT/res/." "$ROOT/app/src/main/res/"
# lista-binaries.zip carries the ORIGINAL APK's assets, including a historical
# copy of www/. The maintained frontend lives in the repo (code/www) — overlay
# it so JS/CSS edits actually reach the APK (otherwise only Java changes ship).
rm -rf "$ROOT/app/src/main/assets/www"
cp -a "$ROOT/code/www" "$ROOT/app/src/main/assets/www"
# The extracted APK's res/*.xml files are compiled binary XML, not source XML.
# The source app needs only the original PNG icons; provide theme/styles as XML separately.
rm -rf "$ROOT/app/src/main/res/mipmap-anydpi-v26"
find "$ROOT/app/src/main/res/drawable" -type f -name '*.xml' -delete 2>/dev/null || true

if [[ -d "$ROOT/app/src/main/assets/ocr/ppocrv5_mobile" ]]; then
  if [[ -s "$ROOT/app/src/main/assets/ocr/ppocrv5_mobile/det.onnx" \
     && -s "$ROOT/app/src/main/assets/ocr/ppocrv5_mobile/rec.onnx" \
     && -s "$ROOT/app/src/main/assets/ocr/ppocrv5_mobile/ppocrv5_mobile_dict.txt" ]]; then
    echo 'PP-OCRv5 Mobile model bundle found; scanned-PDF OCR will be packaged.'
  else
    echo 'PP-OCRv5 Mobile files are incomplete; scanned-PDF OCR will remain unavailable.' >&2
  fi
else
  echo 'PP-OCRv5 Mobile weights are not in this checkout; only embedded-PDF text extraction will be available.' >&2
fi
