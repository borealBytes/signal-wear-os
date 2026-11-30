#!/usr/bin/env bash
# swo-shot — on-device privacy-mosaicked, circle-masked screenshot of the Signal Wear OS app.
# The mosaic happens INSIDE the app (DevShotReceiver): exported PNGs can never carry
# unblurred peer pixels, and the mosaic is irreversible pixel destruction.
#
# Usage:  scripts/swo-shot.sh <name> [--all] [--out DIR]
#   <name>   output stem, e.g. thread-self
#   --all    also mosaic the OWNER's own message text (default blurs: peer names, previews,
#            others' bodies, avatars, attachments, e164 numbers)
#
# The app must be in the FOREGROUND (PixelCopy needs a live window) and screenshot
# protection must be OFF in Settings (that's the adb/agent escape hatch — the toggle).
set -euo pipefail
SERIAL="${SWO_SERIAL:?set SWO_SERIAL (adb devices; network adb: adb <ip>:35407 -> adb connect)}"
PKG=com.wearosignal.app
NAME="${1:?usage: swo-shot.sh <name> [--all] [--out DIR]}"; shift || true
BLUR=""; OUT="shots"
while [ $# -gt 0 ]; do
  case "$1" in
    --all) BLUR="all";;
    --out) OUT="$2"; shift;;
    *) echo "unknown flag: $1" >&2; exit 2;;
  esac; shift
done
mkdir -p "$OUT"

adb -s "$SERIAL" logcat -c || true
EXTRA=""
[ -n "$BLUR" ] && EXTRA="-e blur $BLUR"
adb -s "$SERIAL" shell "am broadcast -n $PKG/.debug.DevShotReceiver -e shot '$NAME' $EXTRA" >/dev/null
sleep 1.2

PATHLINE=$(adb -s "$SERIAL" logcat -d -s DevShotReceiver:I | grep 'SwoShot written' | tail -1 | sed 's/.*written //; s/ rects=.*//')
if [ -z "$PATHLINE" ]; then
  echo "no shot written — app in foreground? screenshot protection toggled off in Settings?" >&2
  adb -s "$SERIAL" logcat -d -s DevShotReceiver:I | tail -5 >&2 || true
  exit 1
fi
adb -s "$SERIAL" pull "$PATHLINE" "$OUT/" >/dev/null
LOCAL="$OUT/$(basename "$PATHLINE")"
echo "$LOCAL"
