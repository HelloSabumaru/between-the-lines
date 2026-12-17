#!/bin/sh
set -eu

project_dir=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
ANDROID_HOME=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-"$HOME/Android/Sdk"}}
export ANDROID_HOME
unset ANDROID_SDK_ROOT

platform="$ANDROID_HOME/platforms/android-36/android.jar"
build_tools="$ANDROID_HOME/build-tools/36.0.0/aapt2"

if [ ! -f "$platform" ] || [ ! -x "$build_tools" ]; then
    sdkmanager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
    if [ ! -x "$sdkmanager" ]; then
        if [ "$(uname -s):$(uname -m)" != Linux:x86_64 ]; then
            echo "Install Android command-line tools for this platform and set ANDROID_HOME." >&2
            exit 1
        fi

        download_dir=$(mktemp -d)
        trap 'rm -rf "$download_dir"' EXIT
        trap 'exit 130' INT
        trap 'exit 143' TERM
        archive="$download_dir/android-tools.zip"
        tools_url=https://dl.google.com/android/repository/commandlinetools-linux-15859902_latest.zip
        tools_sha256=4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583

        curl --fail --location --show-error --retry 2 --connect-timeout 15 --output "$archive" "$tools_url"
        printf '%s  %s\n' "$tools_sha256" "$archive" | sha256sum --check
        unzip -q "$archive" -d "$download_dir"

        mkdir -p "$ANDROID_HOME/cmdline-tools"
        mv -nT "$download_dir/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
        if [ ! -x "$sdkmanager" ]; then
            echo "The existing SDK command-line tools at $ANDROID_HOME/cmdline-tools/latest are incomplete." >&2
            exit 1
        fi
    fi

    "$sdkmanager" --sdk_root="$ANDROID_HOME" --install 'platforms;android-36' 'build-tools;36.0.0'
    if [ ! -f "$platform" ] || [ ! -x "$build_tools" ]; then
        echo "Android SDK installation did not complete. Review the SDK manager output above." >&2
        exit 1
    fi
fi

cd "$project_dir"
./gradlew :app:assembleDebug
test -s app/build/outputs/apk/debug/app-debug.apk
echo "APK: $project_dir/app/build/outputs/apk/debug/app-debug.apk"
