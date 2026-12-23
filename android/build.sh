#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"
ROOT="$(cd .. && pwd)"
OUT="${OUT:-$ROOT/dist}"
if [ -z "${GRADLE:-}" ]; then [ -x ./gradlew ] && GRADLE=./gradlew || GRADLE=gradle; fi
mkdir -p "$OUT"
SDK="${ANDROID_HOME:-$HOME/android-sdk}"

[ -f local.properties ] || echo "sdk.dir=$SDK" > local.properties
for KEYS in "$ROOT/signing" "$OUT/signing"; do
    if [ ! -f signing/debug.keystore ] && [ -f "$KEYS/debug.keystore" ]; then
        mkdir -p signing && cp "$KEYS/debug.keystore" signing/
    fi
done
[ -f signing/debug.keystore ] || { echo "android/signing/debug.keystore missing: builds would not install over earlier versions. To start a new key: mkdir -p android/signing && keytool -genkeypair -keystore android/signing/debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Android\\ Debug,O=Android,C=US" >&2; exit 1; }

VERSION=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
APK_OUT="$OUT/usbcam-$VERSION.apk"
if [ -e "$APK_OUT" ] && [ "${FORCE:-0}" != 1 ]; then
    echo "$APK_OUT already exists: bump versionName/versionCode in android/app/build.gradle.kts (or FORCE=1)" >&2
    exit 1
fi

echo "== leak check"
./leakcheck.sh

echo "== unit tests, lint, build ($VERSION)"
"$GRADLE" --no-daemon -q clean testDebugUnitTest lintDebug assembleDebug

APK=app/build/outputs/apk/debug/app-debug.apk
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)

echo "== verify APK"
"$BT/apksigner" verify "$APK"
APK_CERT=$("$BT/apksigner" verify --print-certs "$APK" | sed -n 's/.*certificate SHA-256 digest: //p' | head -1)
KEY_CERT=$(keytool -list -v -keystore signing/debug.keystore -storepass android -alias androiddebugkey 2>/dev/null | sed -n 's/.*SHA256: //p' | tr -d ':' | tr 'A-F' 'a-f')
[ -n "$APK_CERT" ] && [ "$APK_CERT" = "$KEY_CERT" ] || { echo "APK is not signed with signing/debug.keystore" >&2; exit 1; }
BADGING=$("$BT/aapt2" dump badging "$APK")
echo "$BADGING" | grep -q "versionName='$VERSION'" || { echo "APK version does not match $VERSION" >&2; exit 1; }
echo "$BADGING" | grep -qE "(minSdkVersion|sdkVersion):'26'" || { echo "minSdk changed from 26" >&2; exit 1; }

echo "== publish"
cp "$APK" "$APK_OUT"
tar czf "$OUT/usbcam-source.tar.gz" --exclude=build --exclude=.gradle --exclude=.kotlin --exclude=.git --exclude=dist --exclude=signing --exclude=local.properties -C "$(dirname "$ROOT")" "$(basename "$ROOT")"
echo "Built $APK_OUT"
