#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
variant="${1:-modern}"
case "$variant" in
    modern) : "${LIBXPOSED_API_JAR:?Supply libxposed API 102 classes.jar}"; hook_api="$LIBXPOSED_API_JAR";;
    legacy) : "${XPOSED_API_JAR:?Supply the Xposed API 82 jar}"; hook_api="$XPOSED_API_JAR";;
    *) echo "Usage: $0 [modern|legacy]" >&2; exit 2;;
esac
: "${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK}"
sdk="$ANDROID_HOME/platforms/${ANDROID_PLATFORM:-android-37.2}/android.jar"
bt="$ANDROID_HOME/build-tools/${ANDROID_BUILD_TOOLS:-37.0.0}"
export PATH="${JAVA_HOME:+$JAVA_HOME/bin:}$PATH"
jdk_level=$(<.java-version)
java -XshowSettings:properties -version 2>&1 | grep -E "^[[:space:]]*java[.]specification[.]version = ${jdk_level}$" >/dev/null
out="build/$variant"
rm -rf -- "$out"
kotlinc="${KOTLINC:-kotlinc}"
: "${KOTLIN_STDLIB_JAR:?Set KOTLIN_STDLIB_JAR to the stdlib JAR matching kotlinc}"
mkdir -p "$out"/{classes,test,stubs,dex} build/release
python3 tools/locales.py
kotlin_flags=(-no-stdlib -no-reflect -jvm-target "$jdk_level")
"$kotlinc" "${kotlin_flags[@]}" -classpath "$sdk:$hook_api:$KOTLIN_STDLIB_JAR" \
    src/main/kotlin "src/$variant/kotlin" build/generated/com/ohyooo/waimeback/LocaleCatalog.kt -d "$out/classes"
"$kotlinc" "${kotlin_flags[@]}" -classpath "$KOTLIN_STDLIB_JAR" src/test/stubs/kotlin -d "$out/stubs"
classpath="$out/stubs:$out/classes:$sdk:$hook_api:$KOTLIN_STDLIB_JAR"
"$kotlinc" "${kotlin_flags[@]}" -Xfriend-paths="$out/classes" -classpath "$classpath" \
    src/test/kotlin -d "$out/test"
java -cp "$out/test:$classpath" com.ohyooo.waimeback.RulesTest
java -cp "$out/test:$classpath" com.ohyooo.waimeback.BridgeTest
jar cf "$out/module.jar" -C "$out/classes" .
"$bt/d8" --min-api 29 --lib "$sdk" --classpath "$hook_api" --output "$out/dex" \
    "$out/module.jar" "$KOTLIN_STDLIB_JAR"
"$bt/aapt2" compile --dir src/main/res -o "$out/static-res.zip"
"$bt/aapt2" compile --dir build/generated-res -o "$out/locale-res.zip"
assets=()
if [[ "$variant" == legacy ]]; then assets=(-A src/legacy/assets); fi
"$bt/aapt2" link -I "$sdk" --manifest "src/$variant/AndroidManifest.xml" "${assets[@]}" -o "$out/unsigned.apk" "$out/static-res.zip" "$out/locale-res.zip"
(cd "$out/dex"; zip -q -X ../unsigned.apk classes.dex)
if [[ "$variant" == modern ]]; then
    archive="$PWD/$out/unsigned.apk"
    (cd src/modern/metadata; zip -q -X "$archive" META-INF/xposed/{java_init.list,scope.list,module.prop})
fi
"$bt/zipalign" -f 4 "$out/unsigned.apk" "$out/aligned.apk"
"$bt/aapt" dump badging "$out/aligned.apk" > "$out/badging.txt"
apk="$out/aligned.apk"
if grep -q '^launchable-activity:' "$out/badging.txt"; then echo 'Unexpected launcher activity' >&2; exit 1; fi
if [[ "$variant" == modern ]]; then
    test "$(unzip -p "$apk" META-INF/xposed/scope.list)" = com.microsoft.rdc.androidx
    test "$(unzip -p "$apk" META-INF/xposed/java_init.list)" = com.ohyooo.waimeback.ModernModule
    unzip -p "$apk" META-INF/xposed/module.prop | grep -qx 'staticScope=true'
    if unzip -Z1 "$apk" | grep -qx 'assets/xposed_init'; then exit 1; fi
else
    test "$(unzip -p "$apk" assets/xposed_init)" = com.ohyooo.waimeback.Module
fi
if [[ "${APK_UNSIGNED_ONLY:-0}" == 1 ]]; then
    echo "Verified unsigned $apk"
    exit 0
fi
: "${APK_KEYSTORE:?Set APK_KEYSTORE to a private signing keystore}"
: "${APK_KEY_ALIAS:?Set APK_KEY_ALIAS}"
version=$(sed -n "s/^package: .* versionName='\([^']*\)'.*/\1/p" "$out/badging.txt")
[[ "$version" =~ ^[0-9]+[.][0-9]+[.][0-9]+$ ]]
signing_password=()
if [[ -n "${APK_KS_PASS_FILE:-}" ]]; then signing_password=(--ks-pass "file:$APK_KS_PASS_FILE"); fi
apk="build/release/WindowsAppIMEBack-$version-$variant.apk"
"$bt/apksigner" sign --ks "$APK_KEYSTORE" --ks-key-alias "$APK_KEY_ALIAS" "${signing_password[@]}" --v4-signing-enabled false --out "$apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose "$apk"
echo "Verified $apk"
