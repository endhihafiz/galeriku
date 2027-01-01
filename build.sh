#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
export JAVA_HOME="$HOME/workspace/tools/jdk"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$HOME/workspace/tools/android-sdk/build-tools/34.0.0"
AJAR="$HOME/workspace/tools/android-sdk/platforms/android-34/android.jar"
OUT="$HOME/workspace/your_files/galeri-hp"
mkdir -p build/classes build/dex build/apk "$OUT"
echo "1) javac"
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJAR" -d build/classes $(find src -name '*.java')
echo "2) d8"
"$BT/d8" --min-api 29 --output build/dex $(find build/classes -name '*.class')
echo "3) aapt package"
"$BT/aapt" package -f -M AndroidManifest.xml -S res -I "$AJAR" -F build/apk/app-unsigned.apk
echo "4) dex masuk"
(cd build/dex && zip -q ../apk/app-unsigned.apk classes.dex)
echo "5) zipalign"
"$BT/zipalign" -f -p 4 build/apk/app-unsigned.apk build/apk/app-aligned.apk
if [ ! -f debug.keystore ]; then
  keytool -genkeypair -keystore debug.keystore -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android -dname "CN=Android Debug,O=Android,C=US"
fi
echo "6) sign"
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android \
  --out "$OUT/GaleriKu-v1.4.apk" build/apk/app-aligned.apk
echo "7) verify"
"$BT/apksigner" verify --verbose "$OUT/GaleriKu-v1.4.apk" | head -4
"$BT/aapt" dump badging "$OUT/GaleriKu-v1.4.apk" | head -8
"$BT/aapt" dump permissions "$OUT/GaleriKu-v1.4.apk"
ls -lh "$OUT/GaleriKu-v1.4.apk"
