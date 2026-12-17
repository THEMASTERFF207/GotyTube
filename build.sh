#!/bin/sh
# Requiere (Debian/Ubuntu): aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 y un JDK.
set -e
cd "$(dirname "$0")"
JAR=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/gen build/classes
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -A assets -I $JAR \
  --min-sdk-version 21 --target-sdk-version 33 --version-code 1 --version-name 1.0 -F build/res.apk
javac -nowarn -source 8 -target 8 -encoding utf-8 -bootclasspath $JAR -d build/classes $(find src build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=21 --output=build/classes.dex build/classes
cp build/res.apk build/unsigned.apk
(cd build && zip -q unsigned.apk classes.dex)
zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f master.keystore ] || keytool -genkeypair -keystore master.keystore -storepass mastermusic -keypass mastermusic \
  -alias master -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=MASTER Music"
apksigner sign --ks master.keystore --ks-pass  --out build/MASTER-Music.apk build/aligned.apk
ls -l build/MASTER-Music.apk
