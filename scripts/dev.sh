#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk.dir=//p' local.properties)}}"
adb="$sdk/platform-tools/adb"
"$adb" reverse tcp:11434 tcp:11434
./gradlew --no-watch-fs :app:assembleDebug
"$adb" install -r app/build/outputs/apk/debug/app-debug.apk
"$adb" shell am start -n com.agentshelf.app/.MainActivity
