#!/usr/bin/env bash
# Installs the Debug APK on a running emulator, launches MainActivity and checks
# that the app process is alive and did not crash during start-up.
set -uo pipefail

APK="${1:-app-debug.apk}"
PACKAGE="com.messmate.ai"
OUT="${OUT_DIR:-launch-test}"
mkdir -p "$OUT"

adb wait-for-device
adb shell getprop ro.build.version.release | sed 's/^/Android version: /'

echo "Installing $APK"
if ! adb install -r -t "$APK"; then
  echo "::error::adb install failed"
  exit 1
fi
adb shell pm list packages | grep -q "package:$PACKAGE" || { echo "::error::$PACKAGE not installed"; exit 1; }
echo "Installed: $(adb shell dumpsys package "$PACKAGE" | grep -m1 versionName | tr -d ' ')"

adb logcat -c
echo "Launching $PACKAGE/.MainActivity"
adb shell am start -W -n "$PACKAGE/.MainActivity" | tee "$OUT/am-start.txt"
sleep 25

PID="$(adb shell pidof "$PACKAGE" | tr -d '\r')"
adb logcat -d > "$OUT/logcat.txt"
adb exec-out screencap -p > "$OUT/screenshot.png" || true

status=0
if grep -A20 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -q "Process: $PACKAGE"; then
  echo "::error::App crashed during launch. Crash log:"
  grep -A40 "FATAL EXCEPTION" "$OUT/logcat.txt"
  status=1
fi
if [[ -z "$PID" ]]; then
  echo "::error::App process is not running 25s after launch"
  status=1
else
  echo "App process running (pid $PID) 25s after launch"
fi
grep -E "FirebaseApp|FirebaseInitProvider" "$OUT/logcat.txt" | head -n 10 || true
exit $status
