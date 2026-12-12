#!/usr/bin/env bash
# Builds a signed, installable APK without Gradle, using only:
#   aapt2, dx (dalvik-exchange), zipalign, apksigner, javac and an android.jar.
# Works on Debian/Ubuntu after:
#   sudo apt-get install android-sdk-platform-23 android-sdk-build-tools dalvik-exchange apksigner zipalign
# Android Studio / Gradle users can ignore this and run ./gradlew assembleDebug instead.
set -euo pipefail
cd "$(dirname "$0")"

VERSION_NAME="${VERSION_NAME:-1.2.1}"
VERSION_CODE="${VERSION_CODE:-4}"
PKG="com.gpsstamp.camera"
ANDROID_JAR="${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}"
KEYSTORE="${KEYSTORE:-$HOME/.android/gpsstamp-release.jks}"
KS_PASS="${KS_PASS:-android}"
OUT=build/local
APK_NAME="GPSStampCamera-v${VERSION_NAME}.apk"

DX=$(command -v dalvik-exchange || command -v dx)
rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" apk

echo "==> Resources"
aapt2 compile --dir app/src/main/res -o "$OUT/res.zip"
sed "s|<manifest |<manifest package=\"$PKG\" |" app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
aapt2 link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest "$OUT/AndroidManifest.xml" \
  --min-sdk-version 23 --target-sdk-version 36 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --java "$OUT/gen" "$OUT/res.zip"

echo "==> Java"
javac -nowarn -Xlint:none --release 8 -encoding UTF-8 -classpath "$ANDROID_JAR" -d "$OUT/classes" \
  $(find app/src/main/java "$OUT/gen" -name '*.java') 2>&1 | grep -v '^Note:' || true
[ -f "$OUT/classes/com/gpsstamp/camera/CameraActivity.class" ] || { echo "javac failed"; exit 1; }

echo "==> Dex"
"$DX" --dex --min-sdk-version=23 --output="$OUT/classes.dex" "$OUT/classes"
(cd "$OUT" && zip -q -j unsigned.apk classes.dex)

echo "==> Align + sign"
zipalign -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -alias gpsstamp -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=GPS Stamp Camera, O=Personal, C=IN" >/dev/null 2>&1
fi
apksigner sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --ks-key-alias gpsstamp \
  --out "apk/$APK_NAME" "$OUT/aligned.apk"
apksigner verify "apk/$APK_NAME"
rm -f "apk/$APK_NAME.idsig"
echo "==> Built apk/$APK_NAME ($(du -h "apk/$APK_NAME" | cut -f1))"

# ---------------------------------------------------------------- Play Store bundle (.aab)
# Same resources and dex, packaged as an Android App Bundle (the format Google Play requires),
# laid out as bundletool's build-bundle does, and signed with your *upload* key.
if [ -n "${UPLOAD_KEYSTORE:-}" ]; then
  echo "==> App bundle"
  : "${UPLOAD_KS_PASS:?set UPLOAD_KS_PASS}"
  UPLOAD_ALIAS="${UPLOAD_ALIAS:-upload}"
  B="$OUT/bundle"; rm -rf "$B"; mkdir -p "$B/proto" "$B/base/manifest" "$B/base/dex"
  aapt2 link --proto-format -o "$OUT/proto.zip" -I "$ANDROID_JAR" \
    --manifest "$OUT/AndroidManifest.xml" \
    --min-sdk-version 23 --target-sdk-version 36 \
    --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
    "$OUT/res.zip"
  (cd "$B/proto" && unzip -q ../../proto.zip)
  mv "$B/proto/AndroidManifest.xml" "$B/base/manifest/AndroidManifest.xml"
  mv "$B/proto/resources.pb" "$B/base/resources.pb"
  mv "$B/proto/res" "$B/base/res"
  cp "$OUT/classes.dex" "$B/base/dex/classes.dex"
  # BundleConfig { bundletool { version: "1.18.3" } }  (see bundletool src/main/proto/config.proto)
  printf '\x0a\x08\x12\x061.18.3' > "$B/BundleConfig.pb"
  AAB_NAME="GPSStampCamera-v${VERSION_NAME}.aab"
  rm -f "apk/$AAB_NAME"
  (cd "$B" && zip -q -r -X -D "../../../apk/$AAB_NAME" BundleConfig.pb base)
  jarsigner -keystore "$UPLOAD_KEYSTORE" -storepass "$UPLOAD_KS_PASS" \
    -sigalg SHA256withRSA -digestalg SHA-256 "apk/$AAB_NAME" "$UPLOAD_ALIAS" >/dev/null
  jarsigner -verify "apk/$AAB_NAME" | grep -i "verified"
  echo "==> Built apk/$AAB_NAME ($(du -h "apk/$AAB_NAME" | cut -f1))  <- upload this to Play Console"
fi
