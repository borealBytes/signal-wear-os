#!/usr/bin/env bash
set -u
cd "$(dirname "$0")"; source funcs.sh
A="adb -s 192.168.10.159:39863"
node() { dump | awk -v pat="$1" '$0 ~ pat {print $(NF-1), $NF; exit}'; }
wake; s
$A shell monkey -p com.wearosignal.app -c android.intent.category.LAUNCHER 1 >/dev/null; sleep 3
N=""; Y=""
for i in 1 2 3 4 5; do
  N=$(node "Hannah Miller"); Y=${N##* }
  [ -n "$Y" ] && [ "$Y" -gt 150 ] && [ "$Y" -lt 330 ] && break
  $A shell input swipe 240 330 240 160 550; s
done
[ -z "$N" ] && { echo "FAIL row"; dump | head -8; exit 1; }
echo "open @ $N"; tp "$N"; s
cap S33_frac
echo CAPTURED
