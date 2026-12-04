#!/usr/bin/env bash
# swo.30b viewer hardware proof on the Galaxy Watch Ultra (480 round, band y∈[150,330])
set -u
cd "$(dirname "$0")"
source funcs.sh
A="adb -s 192.168.10.159:39863"
node() { dump | awk -v pat="$1" '$0 ~ pat {print $(NF-1), $NF; exit}'; }

wake; s
$A shell input keyevent 4; s

# 1) Hannah's row into the touch-safe band, then open (sweep both ways)
for i in 1 2 3 4 5 6 7 8 9 10; do
  HN=$(node "Hannah Miller"); HY=${HN##* }
  if [ -n "$HY" ] && [ "$HY" -gt 150 ] && [ "$HY" -lt 330 ]; then break; fi
  if [ "$i" -le 5 ]; then $A shell input swipe 240 330 240 160 550   # reveal below
  else $A shell input swipe 240 160 240 330 550; fi                  # reveal above
  s
done
[ -z "$HN" ] && { echo "FAIL: hannah row never found"; exit 1; }
echo "open hannah @ $HN"; tp "$HN"; s

# 2) hunt the Photo bubble (older = drag finger downward in Wear SLC)
P=""
for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do
  P=$(node "Photo")
  [ -n "$P" ] && break
  $A shell input swipe 240 160 240 330 700; s   # finger-down = reveal older
done
[ -z "$P" ] && { echo "FAIL: no Photo bubble"; dump | head -8; exit 1; }
echo "open photo @ $P"; tp "$P"; s
cap S31_fit

# 3) double-tap → 2.5x
$A shell input tap 240 240; sleep 0.12; $A shell input tap 240 240; s
cap S31_zoom

# 4) drag to pan (in-band diagonal)
$A shell input swipe 150 150 330 330 600; s
cap S31_pan

# 5) hardware back closes the viewer (Dialog onDismissRequest)
$A shell input keyevent 4; s
cap S31_closed
echo PROVEN-RAN
