#!/bin/bash
# Build Gearworks (debug-signed APK) with the Android SDK command-line tools.
# Needs: JDK 17 + SDK with platforms;android-36 and build-tools;36.0.0.
# Set ANDROID_HOME / JAVA_HOME, or source ~/android-dev/env.sh if present.
set -euo pipefail
[ -f "$HOME/android-dev/env.sh" ] && source "$HOME/android-dev/env.sh"
: "${ANDROID_HOME:?set ANDROID_HOME}"; : "${JAVA_HOME:?set JAVA_HOME}"
BT="$ANDROID_HOME/build-tools/36.0.0"; AJ="$ANDROID_HOME/platforms/android-36/android.jar"
P="$(cd "$(dirname "$0")" && pwd)"; OUT="$P/build"; rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/gen"
"$BT/aapt2" compile --dir "$P/app/res" -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$AJ" --manifest "$P/app/AndroidManifest.xml" --version-code 18 --version-name 0.12.2 --java "$OUT/gen" "$OUT/res.zip"
javac -encoding UTF-8 -source 8 -target 8 -classpath "$AJ" -d "$OUT/classes" $(find "$P/app/src" "$OUT/gen" -name '*.java')
"$BT/d8" --min-api 24 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
(cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes.dex)
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
KEY="${NEXUS_KEYSTORE:-$HOME/android-dev/debug.keystore}"
if [ ! -f "$KEY" ]; then
  keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --key-pass pass:android --out "$OUT/gearworks.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify "$OUT/gearworks.apk"
echo "BUILT: $OUT/gearworks.apk"
