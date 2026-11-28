#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${RUNNER_TEMP:?}" "${ANDROID_HOME:?}" "${ANDROID_KEYSTORE_B64:?Missing release environment secret}" "${ANDROID_KEYSTORE_PASSWORD:?Missing release environment secret}"
umask 077
work=$(mktemp -d "$RUNNER_TEMP/waimeback-signing.XXXXXX")
trap 'rm -rf -- "$work"' EXIT
printf '%s' "$ANDROID_KEYSTORE_B64" | base64 --decode > "$work/key.p12"
printf '%s' "$ANDROID_KEYSTORE_PASSWORD" > "$work/password"
unset ANDROID_KEYSTORE_B64 ANDROID_KEYSTORE_PASSWORD

bt="$ANDROID_HOME/build-tools/37.0.0"
cert=eca72d250dde8b7b688c0e63fdaec382a19dc9efeab7602b8d379afee4bf3bf2
mkdir -p dist
for variant in modern legacy; do
    in="build/$variant/aligned.apk"
    info=$("$bt/aapt" dump badging "$in")
    package=$(sed -n "s/^package: name='\\([^']*\\)'.*/\\1/p" <<< "$info")
    version=$(sed -n "s/^package: .* versionName='\\([^']*\\)'.*/\\1/p" <<< "$info")
    [[ "$package" == com.ohyooo.waimeback && "$version" =~ ^[0-9]+[.][0-9]+[.][0-9]+$ ]]
    [[ -z "${expected_version:-}" || "$version" == "$expected_version" ]]
    expected_version="$version"
    apk="dist/WindowsAppIMEBack-$version-$variant.apk"
    "$bt/apksigner" sign --ks "$work/key.p12" --ks-pass "file:$work/password" \
        --ks-key-alias windowsappimeback --v4-signing-enabled false --out "$apk" "$in"
    fingerprint=$("$bt/apksigner" verify --print-certs "$apk" | awk '/certificate SHA-256 digest/ {print $NF}')
    [[ "$fingerprint" == "$cert" ]]
done
(cd dist && sha256sum -- ./*.apk > SHA256SUMS.txt)
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then printf 'tag=v%s\n' "$expected_version" >> "$GITHUB_OUTPUT"; fi
