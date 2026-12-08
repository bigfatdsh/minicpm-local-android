#!/usr/bin/env bash
# 纯 SDK 构建（无 Gradle）：aapt2 -> javac -> d8 -> zipalign -> apksigner
set -euo pipefail
SDK=${SDK:-/root/android-sdk}
BT=$SDK/build-tools/35.0.0
# SDK 里的 aapt2 是 x86-64，跑不了；用系统 aarch64 版
AAPT2=${AAPT2:-/usr/bin/aapt2}
ZIPALIGN=${ZIPALIGN:-/usr/bin/zipalign}
PLATFORM=$SDK/platforms/android-34/android.jar
ROOT=$(cd "$(dirname "$0")" && pwd)
BUILD=$ROOT/build
PKG_DIR=ai/minicpm/app

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/dex" "$BUILD/gen" "$BUILD/res"

echo "== aapt2 compile/res link =="
"$AAPT2" compile --dir "$ROOT/res" -o "$BUILD/res.zip"
"$AAPT2" link -o "$BUILD/base.apk" \
  -I "$PLATFORM" \
  --manifest "$ROOT/AndroidManifest.xml" \
  -R "$BUILD/res.zip" \
  --java "$BUILD/gen" \
  --auto-add-overlay

echo "== javac =="
CP="$PLATFORM"
# 若检出 org.json 等依赖可在此追加
find "$ROOT/src" "$BUILD/gen" -name "*.java" > "$BUILD/sources.txt"
javac --release 8 -encoding UTF-8 -classpath "$CP" -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "== d8 =="
find "$BUILD/classes" -name "*.class" > "$BUILD/classes.txt"
"$BT/d8" --lib "$PLATFORM" --min-api 26 --output "$BUILD/dex" @"$BUILD/classes.txt"

echo "== package =="
cp "$BUILD/base.apk" "$BUILD/unsigned.apk"
(cd "$BUILD/dex" && zip -q "$BUILD/unsigned.apk" classes.dex)
"$ZIPALIGN" -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

KS="$ROOT/release.jks"
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -alias minicpm -keyalg RSA -keysize 2048 \
    -validity 10000 -storepass minicpm5 -keypass minicpm5 \
    -dname "CN=MiniCPM Local, OU=App, O=OpenSource, L=Local, S=NA, C=CN" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:minicpm5 --key-pass pass:minicpm5 \
  --out "$ROOT/build/MiniCPM.apk" "$BUILD/aligned.apk"

if [ -d /sdcard/Download ]; then
  mkdir -p /sdcard/Download/DSH-Go
  cp "$ROOT/build/MiniCPM.apk" /sdcard/Download/DSH-Go/MiniCPM.apk
  ls -lh "$ROOT/build/MiniCPM.apk" /sdcard/Download/DSH-Go/MiniCPM.apk
else
  ls -lh "$ROOT/build/MiniCPM.apk"
fi
echo "OK"
