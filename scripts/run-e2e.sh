#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

AVD_NAME="${AVD_NAME:-step_test_clean}"
ADB="${ADB:-adb}"

sdk_dir() {
  if [[ -n "${ANDROID_HOME:-}" ]]; then echo "$ANDROID_HOME"; return; fi
  if [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then echo "$ANDROID_SDK_ROOT"; return; fi
  if [[ -f local.properties ]]; then
    sed -n 's/^sdk\.dir=//p' local.properties | head -1
  fi
}

EMULATOR="$(sdk_dir)/emulator/emulator"
STARTED_EMULATOR=0

if ! "$ADB" devices | grep -qE '^emulator-[0-9]+[[:space:]]+device'; then
  if [[ ! -x "$EMULATOR" ]]; then
    echo "No emulator running and emulator binary not found. Set ANDROID_HOME or start an emulator first." >&2
    exit 1
  fi
  echo "Starting emulator AVD '$AVD_NAME'..."
  "$EMULATOR" -avd "$AVD_NAME" -no-window -no-audio -gpu swiftshader_indirect \
    -no-boot-anim -no-snapshot-save >/tmp/step-lookup-emulator.log 2>&1 &
  STARTED_EMULATOR=1
  trap '"$ADB" emu kill >/dev/null 2>&1 || true' EXIT
fi

"$ADB" wait-for-device
until [[ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == "1" ]]; do
  sleep 2
done

# Espresso is most reliable with window animations disabled.
"$ADB" shell settings put global window_animation_scale 0 >/dev/null 2>&1 || true
"$ADB" shell settings put global transition_animation_scale 0 >/dev/null 2>&1 || true
"$ADB" shell settings put global animator_duration_scale 0 >/dev/null 2>&1 || true

if [[ -x ./gradlew ]]; then
  ./gradlew connectedDebugAndroidTest "$@"
else
  echo "gradlew not found" >&2
  exit 1
fi

if [[ "$STARTED_EMULATOR" == "1" ]]; then
  echo "Stopping emulator started by this script..."
fi
