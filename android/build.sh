#!/usr/bin/env bash
# 无 Gradle 构建：aapt2 → javac → d8 → 打包 → apksigner（DSH 统一签名）
set -euo pipefail
APKROOT="$(cd "$(dirname "$0")" && pwd)"
PROJ="$(cd "$APKROOT/.." && pwd)"
SDK="${ANDROID_SDK:-/root/android}"
BT="$SDK/bt/android-14"
JAR="$SDK/platform/android-34-ext12/android.jar"
AAPT2="${AAPT2:-/usr/bin/aapt2}"
KEYSTORE="$APKROOT/tools/dsh-unified.keystore"
KEYPASS="${KEYPASS:-}"
if [ -z "$KEYPASS" ]; then
  echo "KEYPASS environment variable is required (keystore password)." >&2
  exit 1
fi
KEYALIAS="${KEYALIAS:-dsh}"

cd "$APKROOT"
rm -rf build
mkdir -p build/gen build/classes build/dex build/assets

echo "==> 资源编译"
"$AAPT2" compile --dir res -o build/res.zip

echo "==> 资源链接 + assets"
cp -r assets/. build/assets/
"$AAPT2" link -o build/app.apk -I "$JAR" \
  --manifest AndroidManifest.xml -A build/assets --java build/gen build/res.zip

echo "==> javac"
LIBCP="$(find libs -name '*.jar' | tr '\n' ':')"
javac --release 11 -encoding UTF-8 -Xlint:-options -cp "$JAR:$LIBCP" -d build/classes \
  $(find src build/gen -name '*.java')

# Shizuku API / provider classes are shipped as plain jars, merge them into the dex
for j in libs/*.jar; do
  (cd build/classes && unzip -oq "../../$j")
done

echo "==> d8"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --min-api 26 --lib "$JAR" \
  --output build/dex $(find build/classes -name '*.class')

echo "==> 打包"
python3 tools/package_apk.py build/app.apk build/dex/classes.dex build/unsigned.apk

NAME="${APK_NAME:-Launcher4-v0.12.14.apk}"
OUT="$PROJ/dist/$NAME"
mkdir -p "$PROJ/dist"
echo "==> 签名"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "pass:$KEYPASS" --key-pass "pass:$KEYPASS" \
  --ks-key-alias "$KEYALIAS" --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$OUT" build/unsigned.apk

rm -f "$OUT.idsig"
echo "==> 校验"
"$BT/apksigner" verify --print-certs "$OUT" | head -6
ls -lh "$OUT"
