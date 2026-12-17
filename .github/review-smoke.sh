#!/usr/bin/env bash
set -euo pipefail
pkg=com.parallax.player.review
apk=(apk/*.apk)
test "${#apk[@]}" -eq 1
adb install -r -g "${apk[0]}"
adb shell mkdir -p /sdcard/Movies
adb push sample.mp4 /sdcard/Movies/last-player-review.mp4
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE \
  -d file:///sdcard/Movies/last-player-review.mp4 >/dev/null || true
adb logcat -c
adb shell am start -W -n "$pkg/com.parallax.player.MainActivity" | tee launch.txt
grep -q 'Status: ok' launch.txt
adb shell pidof "$pkg"
adb shell dumpsys gfxinfo "$pkg" reset >/dev/null

# Tap real navigation targets before the seeded stress events. The XML conveys taps
# to the condensed Compose dock without guessing the emulated screen size.
tap_tab() {
  local label="$1"
  adb shell uiautomator dump /sdcard/review-window.xml >/dev/null
  adb pull /sdcard/review-window.xml review-window.xml >/dev/null 2>&1
  local xy
  xy="$(python3 - "$label" <<'UI'
import re, sys, xml.etree.ElementTree as ET
label = sys.argv[1]
for node in reversed(list(ET.parse("review-window.xml").iter("node"))):
    if node.get("package") != "com.parallax.player.review":
        continue
    if label not in {node.get("text"), node.get("content-desc")}:
        continue
    bounds = [int(x) for x in re.findall(r"-?\d+", node.get("bounds", ""))]
    if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
        print((bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
        break
else:
    raise SystemExit("Missing navigation target: " + label)
UI
)"
  adb shell input tap $xy
  echo "Tapped ${label} via accessibility tree"
}
tap_tab Library
tap_tab Space
tap_tab Discover

adb shell monkey -p "$pkg" --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 \
  -s 4345 --throttle 90 -v 180 >monkey.txt 2>&1 || true
adb logcat -d > logcat.txt
adb shell dumpsys gfxinfo "$pkg" | grep -E 'Total frames rendered|Janky frames|percentile' | head -12 || true
if grep -qF "// CRASH: $pkg" monkey.txt || grep -qF "// NOT RESPONDING: $pkg" monkey.txt \
  || grep -qF "ANR in $pkg" logcat.txt \
  || grep -A3 'FATAL EXCEPTION' logcat.txt | grep -qF "Process: $pkg"; then
  cat monkey.txt
  echo "::error::Last Player Preview crashed or stopped responding"
  exit 1
fi
grep -qF 'Events injected: 180' monkey.txt || {
  cat monkey.txt
  echo "::error::The emulator did not finish the interaction exercise"
  exit 1
}
adb shell pidof "$pkg"
