#!/bin/bash
# Fabrique android/build/SOS-VDG.apk. Il faut un JDK 17+ et le SDK Android (build-tools 35.0.1, platforms android-35).
# CLE et CLE_MDP : clé de signature et fichier de son mot de passe. Toujours la même clé, sinon les téléphones refusent la mise à jour.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?}" "${CLE:?}" "${CLE_MDP:?}" "${VERSION:?ex. 1.0}" "${CODE:?ex. 1}"
BT="$ANDROID_HOME/build-tools/35.0.1"; JAR="$ANDROID_HOME/platforms/android-35/android.jar"
rm -rf build; mkdir -p build/classes build/dex build/assets/web
cp -r web/. build/assets/web/
python3 patch-web.py ../index.html build/assets/web/index.html
cp ../icon-192.png ../icon-512.png build/assets/web/
javac -Xlint:-options -nowarn --release 11 -cp "$JAR" -d build/classes $(find src -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml -A build/assets --min-sdk-version 26 --target-sdk-version 35 \
  --version-code "$CODE" --version-name "$VERSION" -o build/base.apk build/res.zip
(cd build/dex && zip -q ../base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk
"$BT/apksigner" sign --ks "$CLE" --ks-pass "file:$CLE_MDP" --out build/SOS-VDG.apk build/aligned.apk
"$BT/apksigner" verify --print-certs build/SOS-VDG.apk
