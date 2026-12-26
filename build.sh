#!/usr/bin/env bash
# Builds the Bondhu debug APK and copies it to dist/bondhu-debug.apk
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TC="${ANDROID_TOOLCHAIN:-$HOME/android-toolchain}"

export JAVA_HOME="$TC/jdk"
export ANDROID_HOME="$TC/sdk"
export ANDROID_SDK_ROOT="$TC/sdk"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

echo "sdk.dir=$ANDROID_HOME" > "$ROOT_DIR/local.properties"

cd "$ROOT_DIR"
./gradlew --no-daemon --console=plain assembleDebug "$@"

mkdir -p "$ROOT_DIR/dist"
cp -f "$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk" "$ROOT_DIR/dist/bondhu-debug.apk"

echo "APK: $ROOT_DIR/dist/bondhu-debug.apk"
ls -lh "$ROOT_DIR/dist/bondhu-debug.apk"
