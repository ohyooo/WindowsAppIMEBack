#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
variant="${1:-modern}"
case "$variant" in
    modern) flavor=Modern;;
    legacy) flavor=Legacy;;
    *) echo "Usage: $0 [modern|legacy]" >&2; exit 2;;
esac

# Compatibility entry point for CI. Gradle alone builds and packages the APK.
./gradlew --no-daemon ":app:test${flavor}ReleaseUnitTest" ":app:assemble${flavor}Release"
shopt -s nullglob
outputs=("app/build/outputs/apk/$variant/release/"*-unsigned.apk)
if (( ${#outputs[@]} != 1 )); then
    echo "Expected exactly one unsigned $variant release APK" >&2
    exit 1
fi
input="${outputs[0]}"
tools/verify-apk.sh "$variant" "$input"
mkdir -p "build/$variant"
apk="build/$variant/aligned.apk"
cp -- "$input" "$apk"
if [[ "${APK_UNSIGNED_ONLY:-0}" == 1 ]]; then
    echo "Verified unsigned $apk"
    exit 0
fi

: "${ANDROID_HOME:?Set ANDROID_HOME to your Android SDK}"
: "${APK_KEYSTORE:?Set APK_KEYSTORE to a private signing keystore}"
: "${APK_KEY_ALIAS:?Set APK_KEY_ALIAS}"
bt="$ANDROID_HOME/build-tools/37.0.0"
badging=$("$bt/aapt" dump badging "$apk")
version=$(sed -n "s/^package: .* versionName='\([^']*\)'.*/\1/p" <<< "$badging")
[[ "$version" =~ ^[0-9]+[.][0-9]+[.][0-9]+$ ]]
signing_password=()
if [[ -n "${APK_KS_PASS_FILE:-}" ]]; then signing_password=(--ks-pass "file:$APK_KS_PASS_FILE"); fi
mkdir -p build/release
signed="build/release/WindowsAppIMEBack-$version-$variant.apk"
"$bt/apksigner" sign --ks "$APK_KEYSTORE" --ks-key-alias "$APK_KEY_ALIAS" "${signing_password[@]}" \
    --v4-signing-enabled false --out "$signed" "$apk"
"$bt/apksigner" verify --verbose "$signed"
echo "Verified $signed"
