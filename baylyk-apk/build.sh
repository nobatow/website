#!/usr/bin/env bash
# Builds baylyk.apk with the Ubuntu packages aapt, dalvik-exchange, zipalign, apksigner and android-sdk-platform-23.
# Usage: ./build.sh /path/to/keystore.jks   (made on the first run if missing)
set -euo pipefail
cd "$(dirname "$0")"
KS="${1:?keystore path}"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar

rm -rf build && mkdir -p build/gen build/obj build/dex
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$JAR" -F build/unaligned.apk -0 arsc
javac -nowarn -source 8 -target 8 -bootclasspath "$JAR" -d build/obj build/gen/tm/baylyk/R.java src/tm/baylyk/*.java
dalvik-exchange --dex --output=build/dex/classes.dex build/obj
(cd build/dex && aapt add ../unaligned.apk classes.dex)
zipalign -p -f 4 build/unaligned.apk build/aligned.apk

if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -storepass sagat123 -keypass sagat123 -alias baylyk \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Baylyk"
fi
apksigner sign --ks "$KS" --ks-pass pass:sagat123 --key-pass pass:sagat123 --ks-key-alias baylyk \
  --min-sdk-version 23 --out baylyk.apk build/aligned.apk
apksigner verify baylyk.apk && echo "Built $(pwd)/baylyk.apk"
