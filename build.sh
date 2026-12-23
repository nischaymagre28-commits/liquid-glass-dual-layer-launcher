#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK="/opt/android-sdk"
BUILD_TOOLS="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-36/android.jar"

OUT_DIR="$PROJECT_DIR/build"
GEN_DIR="$OUT_DIR/gen"
OBJ_DIR="$OUT_DIR/obj"
DEX_DIR="$OUT_DIR/dex"
KEYSTORE="$PROJECT_DIR/liquidglass-release.jks"
APK_UNSIGNED="$OUT_DIR/liquid-glass-unsigned.apk"
APK_ALIGNED="$OUT_DIR/liquid-glass-aligned.apk"
APK_FINAL="$PROJECT_DIR/LiquidGlassLauncher.apk"

rm -rf "$OUT_DIR" "$APK_FINAL"
mkdir -p "$GEN_DIR" "$OBJ_DIR" "$DEX_DIR"

echo "==> [1/6] Compiling resources with aapt2..."
"$BUILD_TOOLS/aapt2" compile --dir "$PROJECT_DIR/res" -o "$OUT_DIR/resources.zip"

echo "==> [2/6] Linking resources and manifest..."
"$BUILD_TOOLS/aapt2" link \
  -I "$PLATFORM" \
  --manifest "$PROJECT_DIR/AndroidManifest.xml" \
  --java "$GEN_DIR" \
  --min-sdk-version 28 \
  --target-sdk-version 35 \
  --version-code 1 \
  --version-name "1.0.0" \
  -o "$APK_UNSIGNED" \
  "$OUT_DIR/resources.zip"

echo "==> [3/6] Compiling Java sources (target bytecode 11)..."
mapfile -t JAVA_FILES < <(find "$PROJECT_DIR/src" "$GEN_DIR" -name "*.java" | sort)
javac --release 11 -Xlint:-deprecation -Xlint:-unchecked \
  -cp "$PLATFORM" \
  -d "$OBJ_DIR" \
  "${JAVA_FILES[@]}"

echo "==> [4/6] Dexing bytecode with d8 (min-api 28)..."
mapfile -t CLASS_FILES < <(find "$OBJ_DIR" -name "*.class" | sort)
"$BUILD_TOOLS/d8" --release --min-api 28 --lib "$PLATFORM" --output "$DEX_DIR" "${CLASS_FILES[@]}"

echo "==> [5/6] Packaging classes.dex & zipaligning APK..."
cp "$DEX_DIR/classes.dex" "$OUT_DIR/classes.dex"
(cd "$OUT_DIR" && python3 -c "
import zipfile
with zipfile.ZipFile('liquid-glass-unsigned.apk', 'a', compression=zipfile.ZIP_DEFLATED) as zf:
    zf.write('classes.dex', 'classes.dex')
")
"$BUILD_TOOLS/zipalign" -p -f 4 "$APK_UNSIGNED" "$APK_ALIGNED"

echo "==> [6/6] Signing APK (v1 + v2 + v3 signatures for universal Android compatibility)..."
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass liquidglass2026 \
    -alias liquidglass \
    -keypass liquidglass2026 \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=Liquid Glass Launcher,O=LiquidGlass,C=IN" >/dev/null 2>&1
fi

"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-pass pass:liquidglass2026 \
  --ks-key-alias liquidglass \
  --key-pass pass:liquidglass2026 \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$APK_FINAL" \
  "$APK_ALIGNED"

echo "==> Verifying signature and APK structure..."
"$BUILD_TOOLS/apksigner" verify --verbose "$APK_FINAL"
echo "==> Done! Output: $APK_FINAL"
ls -lh "$APK_FINAL"
