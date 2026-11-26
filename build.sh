#!/usr/bin/env bash
# Builds build/Slider.apk without Gradle, using the Debian/Ubuntu Android SDK packages:
#   apt-get install android-sdk android-sdk-platform-23 dalvik-exchange
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-/usr/lib/android-sdk}
JAR=$SDK/platforms/android-23/android.jar
BT=$SDK/build-tools/debian
KS=${KEYSTORE:-$HOME/.android/slider-debug.keystore}
OUT=build

rm -rf "$OUT" && mkdir -p "$OUT/gen" "$OUT/classes"

aapt package -f -m -J "$OUT/gen" -M app/AndroidManifest.xml -S app/res -I "$JAR" -F "$OUT/unsigned.apk"
javac --release 8 -nowarn -Xlint:-options -encoding UTF-8 -classpath "$JAR" -d "$OUT/classes" \
    $(find app/src "$OUT/gen" -name '*.java')
"$BT/dx" --dex --min-sdk-version=21 --output="$OUT/classes.dex" "$OUT/classes"
(cd "$OUT" && aapt add -f unsigned.apk classes.dex >/dev/null)
zipalign -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [ ! -f "$KS" ]; then
    mkdir -p "$(dirname "$KS")"
    keytool -genkeypair -keystore "$KS" -storepass android -keypass android -alias slider \
        -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Slider" >/dev/null
fi
apksigner sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --ks-key-alias slider \
    --out "$OUT/Slider.apk" "$OUT/aligned.apk"
apksigner verify "$OUT/Slider.apk"
echo "OK: $OUT/Slider.apk"
