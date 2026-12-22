#!/usr/bin/env bash
# Measures what the running debug app costs on a connected phone: CPU use per thread over a few seconds, and frames drawn.
#
#   tools/measure_cpu.sh [extras for am start ...]
#
# Examples (the extras are the ones of DebugIntent, which only the debug build reads):
#   tools/measure_cpu.sh --ef az 120 --ef alt 30 --ef fov 100            # Sky, aimed by hand (sensors off)
#   tools/measure_cpu.sh --es mode space --ei stop 0                     # Space at the Earth level
#
# Environment: ADB (default: adb; set it, with -s <serial>, if more than one device is connected), SECS (default 10).
# It restarts the app, waits for it to settle, checks that it has the screen, and then reads `top` for SECS seconds.
# See docs/PERFORMANCE.md for how to read the numbers, and for the things that spoil them (a finger on the screen, a hot phone).
set -u
ADB=${ADB:-adb}
SECS=${SECS:-10}
PKG=com.cosmicapex

$ADB shell am force-stop $PKG
sleep 2
$ADB shell am start -n $PKG/.MainActivity "$@" > /dev/null 2>&1
sleep 12

if ! $ADB shell dumpsys window | grep mCurrentFocus | grep -q "$PKG"; then
  echo "The app does not have the screen (unlock the phone); nothing measured." >&2
  exit 1
fi
PID=$($ADB shell pidof $PKG | tr -d '\r')
$ADB shell dumpsys gfxinfo $PKG reset > /dev/null
TOP=$($ADB shell top -H -b -n 2 -d "$SECS" -p "$PID" | tr -d '\r')
FRAMES=$($ADB shell dumpsys gfxinfo $PKG | grep "Total frames rendered" | grep -o "[0-9]*" | head -1)

echo "$TOP" | awk -v secs="$SECS" -v frames="${FRAMES:-0}" '
  /^ *(PID|TID)/ { n++ }
  n == 2 && /u0_a/ { cpu[$(NF-1)] += $9; total += $9 }
  END {
    sorter = "sort -k2 -rn"
    for (t in cpu) if (cpu[t] >= 1.0) printf "  %-16s %5.1f %%\n", t, cpu[t] | sorter
    close(sorter)
    printf "  %-16s %5.1f %%   (100 %% is one CPU core)\n", "TOTAL", total
    printf "  frames drawn: %d in %d s = %.0f a second\n", frames, secs, frames / secs
    if (frames / secs > 40) print "  NOTE: more than 40 frames a second means something kept the view busy (a finger, a glide); do not trust this run."
  }'
