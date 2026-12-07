#!/bin/bash
# 只依赖 aapt2 / javac / d8 / zipalign / apksigner，没有 gradle。
#   JING_TC  放 android-13.jar、d8.jar、keystore.jks 的目录
#   JING_BT  build-tools 目录
#   JING_KS  keystore 路径
#   JING_KS_PASS / JING_KEY_PASS  口令；没给就读 $TC/keystore.pass 这一行，别写回脚本
set -e
cd "$(dirname "$0")"

TC=${JING_TC:-/workspace/源码/toolchain}
AJAR=$TC/android-13.jar
BT=${JING_BT:-/usr/lib/android-sdk/build-tools/debian}
D8=$TC/d8.jar
KS=${JING_KS:-$TC/keystore.jks}
OUT=${JING_OUT:-/workspace/成品/鲸解析.apk}

if [ -z "${JING_KS_PASS:-}" ] && [ -f "$TC/keystore.pass" ]; then
  JING_KS_PASS=$(head -1 "$TC/keystore.pass")
fi
: "${JING_KS_PASS:?keystore 口令：export JING_KS_PASS=...，或写到 $TC/keystore.pass}"
export JING_KS_PASS
: "${JING_KEY_PASS:=$JING_KS_PASS}"
export JING_KEY_PASS
LIB=libs/jump3r-android.jar

if [ ! -f $LIB ]; then
  mkdir -p libs
  if [ ! -f vendor/jump3r.jar ]; then
    echo "缺 vendor/jump3r.jar：自己去 https://git.iem.at/sciss/jump3r 取 1.0.5 放这儿（仓库里不带这个 jar）"; exit 1
  fi
  cp vendor/jump3r.jar $LIB
  zip -q -d $LIB 'META-INF/*' || true
fi

rm -rf build
mkdir -p build/gen build/classes build/dex

echo "[1/4] aapt2"
$BT/aapt2 compile --dir src/res -o build/compiled.zip
$BT/aapt2 link -o build/base.apk -I $AJAR \
  --manifest src/AndroidManifest.xml --java build/gen \
  --min-sdk-version 23 --target-sdk-version 33 build/compiled.zip

echo "[2/4] javac"
find src build/gen -name '*.java' > build/sources.txt
javac -nowarn -source 8 -target 8 -encoding UTF-8 \
  -bootclasspath $AJAR -cp $LIB -d build/classes @build/sources.txt > build/javac.log 2>&1 || { cat build/javac.log; exit 1; }

echo "[3/4] d8"
find build/classes -name '*.class' > build/classes.txt
java -cp $D8 com.android.tools.r8.D8 --release --lib $AJAR --min-api 23 \
  --output build/dex $LIB @build/classes.txt 2>&1 | grep -v "^Warning" || true

echo "[4/4] package + sign"
cp build/base.apk build/app.apk
cp build/dex/classes.dex build/classes.dex
(cd build && zip -q app.apk classes.dex)
$BT/zipalign -f 4 build/app.apk build/aligned.apk
rm -f $OUT
$BT/apksigner sign --ks $KS --ks-pass env:JING_KS_PASS --key-pass env:JING_KEY_PASS \
  --ks-key-alias ${JING_KEY_ALIAS:-whale} --v1-signing-enabled true --v2-signing-enabled true \
  --v3-signing-enabled true --out $OUT build/aligned.apk
ls -l $OUT
