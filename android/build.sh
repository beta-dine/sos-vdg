#!/bin/bash
# Fabrique android/build/SOS-VDG.apk. Outils (Ubuntu) : aapt apksigner zipalign dalvik-exchange, JDK 11+.
# ANDROID_JAR : android.jar récent (API 35). RES_JAR : android.jar plus ancien pour les ressources, car aapt 1 ne lit pas les récents.
# Toujours la même clé, sinon les téléphones refusent la mise à jour.
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?}" "${RES_JAR:?}" "${CLE:?}" "${CLE_MDP:?}" "${VERSION:?ex. 1.0}" "${CODE:?ex. 1}"
rm -rf build; mkdir -p build/classes build/apk/assets/web
cp -r web/. build/apk/assets/web/
python3 patch-web.py ../index.html build/apk/assets/web/index.html
cp ../icon-192.png ../icon-512.png build/apk/assets/web/
javac -nowarn --release 8 -cp "$ANDROID_JAR" -d build/classes $(find src -name '*.java') 2>&1 | grep -v '^Picked up\|^warning\|^Note' || true
test -f build/classes/fr/sosvdg/app/MainActivity.class
dalvik-exchange --dex --min-sdk-version=26 --output=build/apk/classes.dex build/classes
aapt package -f -M AndroidManifest.xml -S res -I "$RES_JAR" --min-sdk-version 26 --target-sdk-version 35 \
  --version-code "$CODE" --version-name "$VERSION" -0 woff2 -F build/base.apk build/apk
zipalign -f 4 build/base.apk build/aligned.apk
apksigner sign --ks "$CLE" --ks-pass "file:$CLE_MDP" --min-sdk-version 26 --out build/SOS-VDG.apk build/aligned.apk
apksigner verify --min-sdk-version 26 --print-certs build/SOS-VDG.apk 2>&1 | grep -v 'Picked up'
