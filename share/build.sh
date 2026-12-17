#!/bin/bash
# Builds Voice Only (the shareable TV music filter). "install" also puts it on the TV that adb sees.
# Signing: a key made only for this app, outside every repo. Its location and passwords come from
#   ${VOICEONLY_SIGNING:-$HOME/.config/voiceonly/signing.properties}  (storeFile, keyAlias, storePassword, keyPassword)
# "./build.sh newkey" makes that key once. Never commit or print it.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/36.0.0"
JAR="$SDK/platforms/android-37.0/android.jar"
if [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/Android/jdk-21" ]; then
    export JAVA_HOME="$HOME/Android/jdk-21"
fi
[ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH"
PROPS="${VOICEONLY_SIGNING:-$HOME/.config/voiceonly/signing.properties}"
prop() { grep "^$1=" "$PROPS" | cut -d= -f2-; }

if [ "${1:-}" = newkey ]; then
    [ -e "$PROPS" ] && { echo "a key already exists at $PROPS; not touching it"; exit 1; }
    dir="$(dirname "$PROPS")"; mkdir -p "$dir"; chmod 700 "$dir"
    pass="$(head -c 24 /dev/urandom | base64 | tr -d '/+=')"
    (umask 077; keytool -genkeypair -keystore "$dir/voiceonly-release.jks" -storetype PKCS12 -alias voiceonly \
        -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Voice Only" \
        -storepass "$pass" -keypass "$pass" >/dev/null 2>&1
     printf 'storeFile=%s\nkeyAlias=voiceonly\nstorePassword=%s\nkeyPassword=%s\n' "$dir/voiceonly-release.jks" "$pass" "$pass" > "$PROPS")
    echo "key made at $dir (back it up offline; updates need the same key)"
    exit 0
fi
[ -f "$PROPS" ] || { echo "no signing key: run ./build.sh newkey"; exit 1; }

# Public-release safety guard: fail immediately if personal info or policy-risky strings slip into share/ or public docs.
FORBIDDEN='192\.168\.|com\.android\.vending|SYSTEM_ALERT_WINDOW|location_mode|ble_scan_always_enabled|wm_set_resumed_activity'
GUARD_PATHS=(src assets AndroidManifest.xml res README.md)
for p in PUBLIC_README.md ../PRIVACY.md ../SECURITY.md ../THIRD_PARTY_NOTICES.md ../DATA.md ../docs/usb-manual ../docs/tv-compatibility-matrix.md ../website; do
    [ -e "$p" ] && GUARD_PATHS+=("$p")
done
if grep -rnI -iE "$FORBIDDEN" "${GUARD_PATHS[@]}"; then
    echo "ERROR: forbidden personal/policy string found in share/ or public docs — aborting build." >&2
    exit 1
fi

rm -rf build && mkdir -p build/classes build/dex build/res
"$BT/aapt2" compile --dir res -o build/res/res.zip
"$BT/aapt2" link -o build/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml -A assets build/res/res.zip
mapfile -d '' JAVA_SRCS < <(find src -name '*.java' -print0)
javac -source 8 -target 8 -nowarn -Xlint:-options -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" -cp ../ort/aar/classes.jar -d build/classes "${JAVA_SRCS[@]}"
mapfile -d '' CLASS_FILES < <(find build/classes -name '*.class' -print0)
"$BT/d8" --min-api 29 --lib "$JAR" --output build/dex "${CLASS_FILES[@]}" ../ort/aar/classes.jar
(cd build/dex && zip -q ../unsigned.apk classes.dex)
for abi in armeabi-v7a arm64-v8a x86_64; do
    [ -d ../ort/aar/jni/$abi ] || continue
    mkdir -p build/lib/lib/$abi && cp ../ort/aar/jni/$abi/*.so build/lib/lib/$abi/
done
(cd build/lib && zip -q -r ../unsigned.apk lib)
"$BT/zipalign" -P 16 -f 4 build/unsigned.apk build/aligned.apk
"$BT/apksigner" sign --ks "$(prop storeFile)" --ks-key-alias "$(prop keyAlias)" \
    --ks-pass "pass:$(prop storePassword)" --key-pass "pass:$(prop keyPassword)" \
    --out voiceonly.apk build/aligned.apk
echo "built: $(pwd)/voiceonly.apk"
if [ "${1:-}" = install ]; then
    "$SDK/platform-tools/adb" ${TV:+-s "$TV"} install -r voiceonly.apk   # no grants here: the app sets itself up on the TV
fi
