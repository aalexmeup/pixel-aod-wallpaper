#!/bin/sh
# Builds the LSPosed module APK and the KernelSU/Magisk overlay module zip.
#
# Required environment:
#   ANDROID_JAR   path to an SDK platform android.jar (API 34+)
#   BUILD_TOOLS   path to Android build-tools (aapt2, d8, zipalign, apksigner)
#   FRAMEWORK_RES framework-res.apk pulled from the target device:
#                 adb pull /system/framework/framework-res.apk
#   KEYSTORE      signing keystore (.jks)
#   KS_PASS       keystore password
# Also needs: javac (JDK 17+), zip.
set -e
: "${ANDROID_JAR:?}" "${BUILD_TOOLS:?}" "${FRAMEWORK_RES:?}" "${KEYSTORE:?}" "${KS_PASS:?}"
ROOT=$(cd "$(dirname "$0")" && pwd)
OUT="$ROOT/out"; rm -rf "$OUT"; mkdir -p "$OUT"
T=$BUILD_TOOLS

# --- LSPosed module ---
W="$OUT/module"; mkdir -p "$W/stubcls" "$W/cls"
cd "$ROOT/module"
javac -nowarn --release 17 -cp "$ANDROID_JAR" -d "$W/stubcls" $(find stubs -name '*.java')
javac -nowarn --release 17 -cp "$ANDROID_JAR:$W/stubcls" -d "$W/cls" $(find src -name '*.java')
"$T/d8" --release --min-api 31 --lib "$ANDROID_JAR" --classpath "$W/stubcls" --output "$W" $(find "$W/cls" -name '*.class')
"$T/aapt2" compile --dir res -o "$W/res.zip"
"$T/aapt2" link -I "$FRAMEWORK_RES" --manifest AndroidManifest.xml -A assets -o "$W/unsigned.apk" "$W/res.zip"
(cd "$W" && zip -q unsigned.apk classes.dex)
"$T/zipalign" -f 4 "$W/unsigned.apk" "$W/aligned.apk"
"$T/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KS_PASS --out "$OUT/pixel-aod-wallpaper.apk" "$W/aligned.apk"

# --- Overlay (KernelSU / Magisk module) ---
W="$OUT/overlay"; Z="$W/zip/system/product/overlay/AodWallpaperOverlay"; mkdir -p "$Z"
cd "$ROOT/overlay"
"$T/aapt2" compile res/values/config.xml -o "$W/res.zip"
"$T/aapt2" link -I "$FRAMEWORK_RES" --manifest AndroidManifest.xml -o "$W/unsigned.apk" "$W/res.zip"
"$T/zipalign" -f 4 "$W/unsigned.apk" "$W/aligned.apk"
"$T/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KS_PASS --out "$Z/AodWallpaperOverlay.apk" "$W/aligned.apk"
cp module.prop "$W/zip/"
(cd "$W/zip" && zip -qr "$OUT/aod-wallpaper-overlay.zip" .)

echo "Built: $OUT/pixel-aod-wallpaper.apk $OUT/aod-wallpaper-overlay.zip"
