#!/usr/bin/env bash
set -euo pipefail

if [[ $# -lt 2 ]]; then
  echo "Usage: $0 unsigned.apk signed-output.apk" >&2
  exit 2
fi
APK="$1"
OUTPUT="$2"
BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-35.0.0}"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$SDK_ROOT" ]]; then echo 'ANDROID_HOME/ANDROID_SDK_ROOT is required' >&2; exit 1; fi
ZIPALIGN="$SDK_ROOT/build-tools/$BUILD_TOOLS_VERSION/zipalign"
APKSIGNER="$SDK_ROOT/build-tools/$BUILD_TOOLS_VERSION/apksigner"
[[ -x "$ZIPALIGN" ]] || { echo "Missing $ZIPALIGN" >&2; exit 1; }
[[ -x "$APKSIGNER" ]] || { echo "Missing $APKSIGNER" >&2; exit 1; }
command -v keytool >/dev/null || { echo 'keytool (JDK) is required' >&2; exit 1; }
command -v zip >/dev/null || { echo 'zip is required' >&2; exit 1; }

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

# The split contains the APK's v1 META-INF entries, but not Android's v2/v3
# signing block or the original private key. Remove stale v1 entries and sign
# the reconstructed payload with a temporary debug key for installability.
zip -q -d "$APK" 'META-INF/LISTA.RSA' 'META-INF/LISTA.SF' 'META-INF/MANIFEST.MF'
"$ZIPALIGN" -f -p 4 "$APK" "$TMP_DIR/aligned.apk"
keytool -genkeypair -noprompt -keystore "$TMP_DIR/repack-debug.keystore" \
  -storepass android -keypass android -alias repack-debug \
  -dname 'CN=Lista Repack Debug,O=Arena,C=RU' -keyalg RSA -keysize 2048 -validity 10000
"$APKSIGNER" sign --ks "$TMP_DIR/repack-debug.keystore" --ks-key-alias repack-debug \
  --ks-pass pass:android --key-pass pass:android --out "$OUTPUT" "$TMP_DIR/aligned.apk"
"$APKSIGNER" verify --verbose --print-certs "$OUTPUT"
