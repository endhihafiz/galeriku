#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
BT="$ANDROID_HOME/build-tools/34.0.0"
AJAR="$ANDROID_HOME/platforms/android-34/android.jar"
mkdir -p build/classes build/dex build/apk
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJAR" -d build/classes $(find src -name '*.java')
"$BT/d8" --min-api 29 --output build/dex $(find build/classes -name '*.class')
"$BT/aapt" package -f -M AndroidManifest.xml -S res -I "$AJAR" -F build/apk/app-unsigned.apk
(cd build/dex && zip -q ../apk/app-unsigned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/apk/app-unsigned.apk build/apk/app-aligned.apk
if [ ! -f build/debug.keystore ]; then
  keytool -genkeypair -keystore build/debug.keystore -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android -dname "CN=Android Debug,O=Android,C=US"
fi
"$BT/apksigner" sign --ks build/debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out build/GaleriKu-ci.apk build/apk/app-aligned.apk
"$BT/apksigner" verify build/GaleriKu-ci.apk
ls -lh build/GaleriKu-ci.apk
