#!/bin/bash
set -e
cd "$(dirname "$0")"
. ~/workspace/android-tools/env.sh
BT=~/android-sdk/build-tools/35.0.0
AJAR=~/android-sdk/platforms/android-35/android.jar

rm -rf build
mkdir -p build/classes build/dex build/gen build/res

echo "== aapt2 compile =="
"$BT/aapt2" compile --dir res -o build/res/compiled.zip

echo "== aapt2 link =="
"$BT/aapt2" link -I "$AJAR" \
  --manifest AndroidManifest.xml \
  --java build/gen \
  -o build/app-unsigned.apk \
  build/res/compiled.zip

echo "== javac =="
javac -source 8 -target 8 -encoding UTF-8 \
  -cp "$AJAR" \
  -d build/classes $(find src build/gen -name '*.java')

echo "== d8 =="
"$BT/d8" --lib "$AJAR" --min-api 29 --output build/dex \
  build/classes/io/github/zealler9560/cmdtoolbox/*.class

echo "== add classes.dex =="
(cd build/dex && "$JAVA_HOME/bin/jar" uf ../app-unsigned.apk classes.dex)

echo "== zipalign =="
"$BT/zipalign" -f -p 4 build/app-unsigned.apk build/app-aligned.apk

echo "== apksigner (muse test key) =="
"$BT/apksigner" sign --ks ~/workspace/android-tools/muse-test.keystore \
  --ks-pass pass:muse1234 --key-pass pass:muse1234 \
  --out CmdToolbox.apk build/app-aligned.apk

echo "== verify =="
"$BT/apksigner" verify CmdToolbox.apk && echo SIGN_OK
"$BT/aapt2" dump badging CmdToolbox.apk | head -5
ls -la CmdToolbox.apk
