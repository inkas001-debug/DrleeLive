#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
if [[ -z "$SDK" ]]; then echo 'Set ANDROID_SDK_ROOT or ANDROID_HOME.' >&2; exit 2; fi
BT="${M88_BUILD_TOOLS:-$SDK/build-tools/35.0.0}"
API="${M88_ANDROID_JAR:-$SDK/platforms/android-35/android.jar}"
WORK="build/standalone"
OUT="${1:-$PWD/build/DRLEE-Live-v0.7.2.apk}"
rm -rf "$WORK/classes" "$WORK/dex" "$WORK/generated"
mkdir -p "$WORK/classes" "$WORK/dex" "$WORK/generated" "$(dirname "$OUT")"
APP_ID="${M88_APPLICATION_ID:-com.drlee.live}"
if [[ ! "$APP_ID" =~ ^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$ ]]; then
  echo 'Invalid Android application ID.' >&2
  exit 2
fi
sed -e "s/<manifest xmlns:android=/<manifest package=\"$APP_ID\" xmlns:android=/" -e 's/[$]{applicationId}/'"$APP_ID"'/g' app/src/main/AndroidManifest.xml > "$WORK/AndroidManifest.xml"
"$BT/aapt2" compile --dir app/src/main/res -o "$WORK/compiled-res.zip"
"$BT/aapt2" link --auto-add-overlay -R "$WORK/compiled-res.zip" --manifest "$WORK/AndroidManifest.xml" -I "$API" --min-sdk-version 31 --target-sdk-version 35 --version-code 19 --version-name 0.7.2 --java "$WORK/generated" --custom-package com.drlee.live -o "$WORK/resources.apk"
if command -v javac >/dev/null; then
  javac --release 17 -encoding UTF-8 -classpath "$API" -d "$WORK/classes" "$WORK/generated/com/drlee/live/R.java" app/src/main/java/com/drlee/live/*.java
else
  java -jar "${M88_ECJ_JAR:?Set M88_ECJ_JAR or use a JDK with javac}" -8 -proc:none -encoding UTF-8 -bootclasspath "$API:$BT/core-lambda-stubs.jar" -d "$WORK/classes" "$WORK/generated/com/drlee/live/R.java" app/src/main/java/com/drlee/live/*.java
fi
rm -f "$WORK/classes.jar"
(cd "$WORK/classes" && zip -q -r -X ../classes.jar .)
"$BT/d8" --release --lib "$API" --min-api 31 --output "$WORK/dex" "$WORK/classes.jar"
cp "$WORK/resources.apk" "$WORK/unaligned.apk"
zip -q -j -X "$WORK/unaligned.apk" "$WORK/dex/classes.dex"
"$BT/zipalign" -f -p 4 "$WORK/unaligned.apk" "$WORK/aligned.apk"
if [[ ! -f "$WORK/debug.p12" ]]; then
  keytool -genkeypair -keystore "$WORK/debug.p12" -storetype PKCS12 -storepass android -alias drleelive -dname "CN=DRLEE Live Test" -keyalg RSA -keysize 2048 -validity 3650 >/dev/null
fi
"$BT/apksigner" sign --ks "$WORK/debug.p12" --ks-pass pass:android --ks-key-alias drleelive --out "$OUT" "$WORK/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT"
"$BT/aapt2" dump badging "$OUT" | grep -E '^(package:|sdkVersion:|targetSdkVersion:|uses-permission:|launchable-activity:)'
unzip -tq "$OUT"
