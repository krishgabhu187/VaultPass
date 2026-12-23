#!/usr/bin/env bash
set -euo pipefail

BASE="$(cd "$(dirname "$0")" && pwd)"
SDK_JAR="${SDK_JAR:-$HOME/.gemini/antigravity-cli/scratch/ig-checklist-apk/sdk/android.jar}"
OUT_APK="${OUT_APK:-$BASE/../VaultPass.apk}"
BUILD="$BASE/build"

# Load local gitignored signing config if present
if [ -f "$BASE/.keystore.env" ]; then
  # shellcheck disable=SC1091
  source "$BASE/.keystore.env"
fi

KEYSTORE_PASS="${KEYSTORE_PASS:?Set KEYSTORE_PASS in env or .keystore.env}"
KEY_PASS="${KEY_PASS:-$KEYSTORE_PASS}"
KEY_ALIAS="${KEY_ALIAS:-vaultpass}"

rm -rf "$BUILD"
mkdir -p "$BUILD/compiled" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

echo "[1/7] Checking tools..."
for cmd in javac keytool aapt2 d8 apksigner python3 zip; do
  command -v "$cmd" >/dev/null || { echo "Missing tool: $cmd"; exit 1; }
done
test -f "$SDK_JAR" || { echo "Missing android.jar at $SDK_JAR"; exit 1; }

echo "[2/7] Generating PNG launcher icons..."
python3 "$BASE/gen_icons.py"

echo "[3/7] Compiling resources with aapt2..."
aapt2 compile --dir "$BASE/res" -o "$BUILD/compiled/res.zip"

echo "[4/7] Linking APK & generating R.java..."
aapt2 link \
  -o "$BUILD/unsigned-unaligned.apk" \
  -I "$SDK_JAR" \
  --manifest "$BASE/AndroidManifest.xml" \
  --java "$BUILD/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 15 \
  --version-name "3.0.0" \
  --auto-add-overlay \
  "$BUILD/compiled/res.zip"

echo "[5/7] Compiling Java sources with javac..."
find "$BASE/src" "$BUILD/gen" -name "*.java" > "$BUILD/sources.txt"
javac -encoding UTF-8 --release 11 -Xlint:deprecation -classpath "$SDK_JAR" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "[6/7] Dexing classes with d8..."
find "$BUILD/classes" -name "*.class" > "$BUILD/classes.txt"
d8 --release --min-api 26 --lib "$SDK_JAR" --output "$BUILD/dex" $(cat "$BUILD/classes.txt")

echo "[7/7] Packaging, aligning, and signing APK..."
(cd "$BUILD/dex" && zip -q -0 "$BUILD/unsigned-unaligned.apk" classes.dex)
python3 "$BASE/zipalign_py.py" "$BUILD/unsigned-unaligned.apk" "$BUILD/unsigned-aligned.apk"

KEYSTORE="${KEYSTORE:-$BASE/vaultpass-release.jks}"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass "$KEYSTORE_PASS" \
    -keypass "$KEY_PASS" \
    -alias "$KEY_ALIAS" \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=VaultPass, OU=Security, O=VaultPass, C=IN" >/dev/null 2>&1
fi

apksigner sign \
  --ks "$KEYSTORE" \
  --ks-pass "pass:$KEYSTORE_PASS" \
  --key-pass "pass:$KEY_PASS" \
  --ks-key-alias "$KEY_ALIAS" \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT_APK" \
  "$BUILD/unsigned-aligned.apk"

echo "=== VERIFYING APK ==="
apksigner verify --verbose --print-certs "$OUT_APK"
echo "=== APK READY ==="
ls -lh "$OUT_APK"
