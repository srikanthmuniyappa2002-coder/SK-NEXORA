#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${KEYDIR:?Set KEYDIR to the folder containing your signing key and pass.txt}"
BT="${BT:-${ANDROID_HOME:-}/build-tools/35.0.0}"
ANDROID_JAR="${ANDROID_JAR:-${ANDROID_HOME:-}/platforms/android-35/android.jar}"
MODEL="${MODEL:-$PWD/lite.gguf}"
VERSION="${VERSION:-1.1}"
VERSION_CODE="${VERSION_CODE:-2}"
OUT="${OUT:-$PWD/out}"
mkdir -p "$OUT"
D="$(mktemp -d "$OUT/.build-XXXXXX")"
trap 'rm -rf -- "$D"' EXIT
APK="$OUT/SK-NEXORA-v$VERSION.apk"
if [[ ! -f "$MODEL" ]]; then
    echo "Missing Lite model. Run python3 prepare.py with the release APK first." >&2
    exit 1
fi
mkdir -p "$D"/{dex,classes,gen,stage/assets}
cmp assets/logo.webp res/drawable-nodpi/nexora.webp
"$BT/aapt2" compile --dir res -o "$D/res.zip"
"$BT/aapt2" link -o "$D/stage/unsigned.apk" --manifest AndroidManifest.xml -I "$ANDROID_JAR" --min-sdk-version 28 --target-sdk-version 35 --version-code "$VERSION_CODE" --version-name "$VERSION" --java "$D/gen" -A assets "$D/res.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -Xlint:-options -source 8 -target 8 -classpath "$ANDROID_JAR" -encoding UTF-8 -d "$D/classes" src/com/sk/nexora/*.java "$D/gen/com/sk/nexora/R.java"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 28 --lib "$ANDROID_JAR" --output "$D/dex" "$D"/classes/com/sk/nexora/*.class
cp "$D/dex/classes.dex" "$D/stage/"
cp -r lib "$D/stage/"
echo "ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a  $MODEL" | sha256sum -c -
ln -s "$(realpath "$MODEL")" "$D/stage/assets/lite.gguf"
( cd "$D/stage"
  zip -q -9 unsigned.apk classes.dex lib/*/libnexora.so
  zip -q -0 unsigned.apk assets/lite.gguf )
"$BT/zipalign" -f 4 "$D/stage/unsigned.apk" "$D/aligned.apk"
java -jar "$BT/lib/apksigner.jar" sign --ks "$KEYDIR/nexora.p12" --ks-key-alias nexora --ks-pass "file:$KEYDIR/pass.txt" --v4-signing-enabled false --out "$D/release.apk" "$D/aligned.apk"
java -jar "$BT/lib/apksigner.jar" verify --verbose --print-certs "$D/release.apk"
"$BT/zipalign" -c 4 "$D/release.apk"
mv "$D/release.apk" "$APK"
sha256sum "$APK"
