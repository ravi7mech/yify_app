#!/usr/bin/env bash
# Build, install and launch the YIFY apps in dev (debug) mode.
#
#   ./dev.sh             # both apps
#   ./dev.sh android     # Android only (emulator or connected device)
#   ./dev.sh ios         # iOS only (simulator)
#   ./dev.sh all --logs  # then stream app logs (Ctrl+C to stop)
#
# Environment overrides:
#   ANDROID_SERIAL   adb serial to target (default: first connected device, else boots an AVD)
#   ANDROID_AVD      AVD name to boot when no device is connected (default: first AVD)
#   IOS_SIMULATOR    simulator name or UDID (default: newest available iPhone)
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ANDROID_DIR="$ROOT/android_app"
IOS_DIR="$ROOT/ios_app"
APP_ID="com.ravi7mech.yify"

TARGET="all"
LOGS=false
for arg in "$@"; do
  case "$arg" in
    android|ios|all) TARGET="$arg" ;;
    --logs) LOGS=true ;;
    -h|--help) sed -n '2,13p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "Unknown argument: $arg (use android | ios | all [--logs])" >&2; exit 1 ;;
  esac
done

if [ -t 1 ]; then BOLD=$'\e[1m'; GREEN=$'\e[32m'; RED=$'\e[31m'; RESET=$'\e[0m'; else BOLD=""; GREEN=""; RED=""; RESET=""; fi
step() { printf '%s==>%s %s\n' "$BOLD$GREEN" "$RESET$BOLD" "$*$RESET"; }
fail() { printf '%serror:%s %s\n' "$RED" "$RESET" "$*" >&2; exit 1; }

# ---------------------------------------------------------------- Android
android_sdk() {
  local sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  if [ -z "$sdk" ] && [ -f "$ANDROID_DIR/local.properties" ]; then
    sdk="$(sed -n 's/^sdk\.dir=//p' "$ANDROID_DIR/local.properties")"
  fi
  [ -z "$sdk" ] && sdk="$HOME/Library/Android/sdk"
  [ -d "$sdk" ] || fail "Android SDK not found. Set ANDROID_HOME."
  echo "$sdk"
}

android_device() {
  if [ -n "${ANDROID_SERIAL:-}" ]; then echo "$ANDROID_SERIAL"; return; fi
  "$ADB" devices | awk 'NR>1 && $2=="device" {print $1; exit}'
}

run_android() {
  local sdk; sdk="$(android_sdk)"
  ADB="$sdk/platform-tools/adb"
  [ -x "$ADB" ] || fail "adb not found in $sdk/platform-tools"

  local serial; serial="$(android_device)"
  if [ -z "$serial" ]; then
    local avd="${ANDROID_AVD:-$("$sdk/emulator/emulator" -list-avds | head -1)}"
    [ -n "$avd" ] || fail "No Android device connected and no AVD found. Create one in Android Studio."
    step "Booting Android emulator '$avd'"
    nohup "$sdk/emulator/emulator" -avd "$avd" >/dev/null 2>&1 &
    "$ADB" wait-for-device
    until [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do sleep 2; done
    serial="$(android_device)"
  fi
  export ANDROID_SERIAL="$serial"

  step "Building & installing Android debug build on $serial"
  (cd "$ANDROID_DIR" && ./gradlew --quiet :app:installDebug)

  step "Launching Android app"
  "$ADB" shell am force-stop "$APP_ID"
  "$ADB" shell am start -n "$APP_ID/.MainActivity" >/dev/null
}

android_logs() {
  local pid; pid="$("$ADB" shell pidof "$APP_ID" | tr -d '\r')"
  [ -n "$pid" ] && "$ADB" logcat --pid="$pid" -v color
}

# ---------------------------------------------------------------- iOS
ios_simulator() {
  local want="${IOS_SIMULATOR:-}"
  local list; list="$(xcrun simctl list devices available)"
  if [ -n "$want" ]; then
    # Accept a UDID or a name (newest runtime wins for names).
    echo "$list" | grep -F "$want" | tail -1 | grep -oE '[0-9A-F-]{36}' && return
    fail "Simulator '$want' not found. See: xcrun simctl list devices available"
  fi
  # Prefer an already-booted iPhone, else the last iPhone listed (newest runtime).
  echo "$list" | grep 'iPhone' | grep -F '(Booted)' | head -1 | grep -oE '[0-9A-F-]{36}' && return
  echo "$list" | grep 'iPhone' | tail -1 | grep -oE '[0-9A-F-]{36}' || fail "No iPhone simulator available. Install one in Xcode › Settings › Platforms."
}

run_ios() {
  [ "$(uname)" = "Darwin" ] || fail "The iOS app needs macOS with Xcode."
  command -v xcodebuild >/dev/null || fail "xcodebuild not found. Install Xcode."

  local udid; udid="$(ios_simulator)"
  step "Booting iOS simulator $udid"
  xcrun simctl boot "$udid" 2>/dev/null || true
  open -a Simulator --args -CurrentDeviceUDID "$udid"
  xcrun simctl bootstatus "$udid" -b >/dev/null

  step "Building iOS debug build"
  local log="$IOS_DIR/build/xcodebuild.log"
  mkdir -p "$IOS_DIR/build"
  if ! xcodebuild -project "$IOS_DIR/YIFY.xcodeproj" -scheme YIFY -configuration Debug \
      -destination "id=$udid" -derivedDataPath "$IOS_DIR/build" build >"$log" 2>&1; then
    grep -E "error:" "$log" | sort -u >&2 || tail -20 "$log" >&2
    fail "iOS build failed (full log: $log)"
  fi

  step "Installing & launching iOS app"
  xcrun simctl install "$udid" "$IOS_DIR/build/Build/Products/Debug-iphonesimulator/YIFY.app"
  xcrun simctl terminate "$udid" "$APP_ID" 2>/dev/null || true
  xcrun simctl launch "$udid" "$APP_ID" >/dev/null
  IOS_UDID="$udid"
}

ios_logs() {
  xcrun simctl spawn "$IOS_UDID" log stream --level debug --style compact --predicate "process == \"YIFY\""
}

# ---------------------------------------------------------------- main
case "$TARGET" in
  android) run_android ;;
  ios) run_ios ;;
  all)
    # Build both in parallel; each writes its own output.
    run_android & a=$!
    run_ios & i=$!
    status=0
    wait "$a" || status=1
    wait "$i" || status=1
    [ "$status" -eq 0 ] || fail "One of the builds failed (see above)."
    # Subshells don't share variables, so re-resolve devices for log streaming.
    ADB="$(android_sdk)/platform-tools/adb"; ANDROID_SERIAL="$(android_device)"; export ANDROID_SERIAL
    IOS_UDID="$(ios_simulator)"
    ;;
esac

step "Done. ${TARGET} app(s) running in dev mode."

if $LOGS; then
  step "Streaming logs (Ctrl+C to stop)"
  case "$TARGET" in
    android) android_logs ;;
    ios) ios_logs ;;
    all) android_logs & ios_logs & wait ;;
  esac
fi
