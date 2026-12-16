#!/usr/bin/env bash
# Called by the emulator-check job. Fails when the app crashes or stops answering.
set -u
PKG=com.parallax.player
APK=$(ls apk/*.apk | head -1)
echo "Installing $APK"
adb install -r -g "$APK" || exit 1

adb shell mkdir -p /sdcard/Movies
adb push sample.mp4 /sdcard/Movies/parallax-sample.mp4 > /dev/null
adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null 2>&1 || true
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Movies/parallax-sample.mp4 > /dev/null 2>&1 || true
sleep 3

adb logcat -c
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 > /dev/null
sleep 10
if ! adb shell pidof "$PKG" > /dev/null; then
  echo "::error::Parallax was not running 10 seconds after launch"
fi

# Random taps and swipes inside the app only, with a fixed seed so a failure can be repeated.
adb shell monkey -p "$PKG" --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 \
  --throttle 120 -s 1234 -v 2500 > monkey.txt 2>&1 || true
adb logcat -d > logcat.txt

failed=0
if grep -q "// CRASH: $PKG" monkey.txt || grep -A2 "FATAL EXCEPTION" logcat.txt | grep -q "Process: $PKG"; then
  echo "::error::Parallax crashed on the emulator"
  grep -A40 "FATAL EXCEPTION" logcat.txt | head -80
  grep -A30 "// CRASH" monkey.txt | head -60
  failed=1
fi
if grep -q "ANR in $PKG" logcat.txt || grep -q "// NOT RESPONDING: $PKG" monkey.txt; then
  echo "::error::Parallax stopped responding on the emulator"
  grep -A20 "ANR in $PKG" logcat.txt | head -40
  failed=1
fi
grep -E "Events injected|Monkey finished|// Monkey aborted" monkey.txt || true
exit $failed
