#!/usr/bin/env bash
# Called by the emulator-check job. Fails when the app crashes or stops answering.
set -u
PKG=com.parallax.player
APK=$(ls apk/*.apk | head -1)
echo "Installing $APK"
adb install -r -g "$APK" || exit 1

adb shell mkdir -p /sdcard/Movies
for f in sample*.mp4; do
  adb push "$f" "/sdcard/Movies/$f" > /dev/null
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Movies/$f" > /dev/null 2>&1 || true
done
adb shell content call --uri content://media --method scan_volume --arg external_primary > /dev/null 2>&1 || true
sleep 3

adb logcat -c
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 > /dev/null
sleep 10
if ! adb shell pidof "$PKG" > /dev/null; then
  echo "::error::The app was not running 10 seconds after launch"
fi

# Screenshots of the main screens, for checking the design. Taps go by on-screen text.
mkdir -p shots
shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null || true; }
tap() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || return 0
  adb pull /sdcard/ui.xml ui.xml > /dev/null 2>&1 || return 0
  xy=$(python3 .github/find_node.py ui.xml "$1") || { echo "Not on screen: $1"; return 0; }
  adb shell input tap $xy
  sleep "${2:-3}"
}
shot 01-discover
tap "Library"; shot 02-library
tap "More actions" 2; shot 03-sheet
adb shell input keyevent 4; sleep 2
tap "Studio"; shot 04-studio
tap "Space"; shot 05-space
tap "Library"; tap "sample" 5; shot 06-player
adb shell input tap 540 900; sleep 1; shot 07-player-controls
adb shell input keyevent 4; sleep 2
tap "Space"; tap "Dark"; tap "Discover"; shot 08-discover-dark
tap "Space"; tap "Light" 2

# Random taps and swipes inside the app only, with a fixed seed so a failure can be repeated.
adb shell monkey -p "$PKG" --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 \
  --throttle 120 -s 1234 -v 2500 > monkey.txt 2>&1 || true
adb logcat -d > logcat.txt

# Copies of the screenshots in the log, so they can be checked without the artifact.
IM=""
command -v magick >/dev/null 2>&1 && IM="magick"
[ -z "$IM" ] && command -v convert >/dev/null 2>&1 && IM="convert"
echo "Screenshots: $(ls shots 2>/dev/null | tr '\n' ' ') (resizer: ${IM:-none})"
for f in shots/*.png; do
  [ -s "$f" ] || continue
  out="$f"
  if [ -n "$IM" ] && $IM "$f" -resize 360x -quality 62 "${f%.png}.jpg" 2>/dev/null; then out="${f%.png}.jpg"; fi
  echo "SHOT-BEGIN $(basename "${f%.png}")"
  base64 -w 0 "$out"; echo
  echo "SHOT-END"
done

failed=0
if grep -q "// CRASH: $PKG" monkey.txt || grep -A2 "FATAL EXCEPTION" logcat.txt | grep -q "Process: $PKG"; then
  echo "::error::The app crashed on the emulator"
  grep -A40 "FATAL EXCEPTION" logcat.txt | head -80
  grep -A30 "// CRASH" monkey.txt | head -60
  failed=1
fi
if grep -q "ANR in $PKG" logcat.txt || grep -q "// NOT RESPONDING: $PKG" monkey.txt; then
  echo "::error::The app stopped responding on the emulator"
  grep -A20 "ANR in $PKG" logcat.txt | head -40
  failed=1
fi
grep -E "Events injected|Monkey finished|// Monkey aborted" monkey.txt || true
exit $failed
