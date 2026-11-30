#!/usr/bin/env bash
set -euo pipefail
: "${RUNNER_TEMP:?}" "${GITHUB_ENV:?}" "${ANDROID_HOME:?}"
tools="$RUNNER_TEMP/waimeback-tools"
mkdir -p "$tools"
sdkmanager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
"$sdkmanager" --sdk_root="$ANDROID_HOME" --licenses >/dev/null < <(yes)
"$sdkmanager" --sdk_root="$ANDROID_HOME" --install 'platforms;android-37.2' 'build-tools;37.0.0'
fetch() {
    local url="$1" hash="$2" output="$3"
    curl --fail --silent --show-error --location --proto '=https' --proto-redir '=https' \
        --retry 3 --connect-timeout 15 --max-time 240 "$url" -o "$output"
    printf '%s  %s\n' "$hash" "$output" | sha256sum --check -
}
fetch 'https://repo.maven.apache.org/maven2/io/github/libxposed/api/102.0.0/api-102.0.0.aar' \
    '423484a6e1807e7a423c4b88fcd8176d104318259d91791877fed88fe91479d0' "$tools/libxposed.aar"
unzip -p "$tools/libxposed.aar" classes.jar > "$tools/libxposed.jar"
fetch 'https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar' \
    'f48c635f1c7469fdec0e00ad2ea0b7a6b2f5b55065784a35b7ca3a84615e8e25' "$tools/xposed.jar"
{
    printf 'LIBXPOSED_API_JAR=%s\n' "$tools/libxposed.jar"
    printf 'XPOSED_API_JAR=%s\n' "$tools/xposed.jar"
} >> "$GITHUB_ENV"
