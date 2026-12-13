#!/usr/bin/env bash
# Run on a disposable, newly created Android 15 emulator. No real account required.
# Refuse a phone or a previously installed copy to avoid recording private data.
set -euo pipefail
cd "$(dirname "$0")/.."
pkg=io.github.bei666qipan.rongban
serial="$(adb get-serialno)"
if [[ "$serial" != emulator-* || "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" != 1 ]]; then
 echo "Use a clean Android emulator, not a physical device." >&2
 exit 1
fi
if adb shell pm path "$pkg" | grep -q '^package:'; then
 echo "Rongban is installed. Choose a fresh emulator; existing data won't be cleared." >&2
 exit 1
fi
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb install -t app/build/outputs/apk/debug/app-debug.apk
adb install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
out="output/journey"
mkdir -p "$out"
adb shell 'screenrecord --time-limit 110 --bit-rate 5000000 /sdcard/rongban-journey.mp4 & rec=$!; echo "$rec" > /data/local/tmp/rongban-rec.pid; wait "$rec"' &
record=$!
stop_recording() {
 adb shell 'pid=$(cat /data/local/tmp/rongban-rec.pid); if [ -n "$pid" ] && [ "$(cat /proc/$pid/comm 2>/dev/null)" = screenrecord ]; then kill -2 "$pid"; fi' || true
 wait "$record" || true
 adb pull /sdcard/rongban-journey.mp4 "$out/" || true
 adb pull "/sdcard/Android/data/$pkg/files/offline-journey/." "$out/" || true
}
trap stop_recording EXIT
adb shell am instrument -w -e offlineCapture true -e class "$pkg.OfflineJourneyTest" \
 "$pkg.test/androidx.test.runner.AndroidJUnitRunner" | tee "$out/result.txt"
grep -Eq '^OK \(1 test\)' "$out/result.txt"
