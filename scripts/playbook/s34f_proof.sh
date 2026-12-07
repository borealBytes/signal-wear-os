#!/usr/bin/env bash
# swo.34 proof v6. Fixes vs v5: (a) don't shadow funcs.sh's $P (stills dir);
# (b) retry the a11y dump while the dial's ring animation idles (~2 tries);
# (c) scroll the settings list down to Account before tapping.
set -u
cd "$(dirname "$0")"; source funcs.sh
A="adb -s emulator-5554"
BX=227; BY=210
settled(){ for _t in 1 2 3 4 5 6 7 8 9 10; do sleep 1.5; node "$1" && return 0; done; echo ""; }
settle_node(){ # $1 marker, $2 tries
  for _t in $(seq 1 "$2"); do N1=$(node "$1"); [ -n "$N1" ] && { echo "$N1"; return; }; sleep 1.3; done; echo ""; }
open_dial(){ $A shell input swipe $BX $BY $BX 150 500; sleep 1.0; }

wake
$A shell am force-stop com.wearosignal.app
$A shell am start -n com.wearosignal.app/.ui.MainActivity >/dev/null
H="$(settled "Signal Wear OS")"; echo "home=[$H]"
R="$(node Kai)"; [ -z "$R" ] && R="$(node Ada)"; echo "row=[$R]"; tp "$R"; sleep 2

open_dial
PX="$(settle_node "＋" 4)"; [ -z "$PX" ] && PX="$(settle_node "+" 2)"
echo "plus-planet-live=[$PX]"
if [ -n "$PX" ]; then $A shell input tap $PX; sleep 1.4
else $A shell input tap 227 86; sleep 1.4; fi   # geometric default fallback
cap S34_picker_sheet
C="$(node "Share location")"; echo "chip=[$C]"
if [ -n "$C" ]; then
  tp "$C"; sleep 1.6; cap S34_perm_dialog
  AL="$(node ALLOW)"; [ -z "$AL" ] && AL="$(node Allow)"
  echo "allow=[$AL]"; [ -n "$AL" ] && tp "$AL"
  sleep 2.5; cap S34_after_grant
fi
$A shell input keyevent 4

for i in 1 2 3; do
  open_dial
  PX="$(settle_node "＋" 4)"; [ -z "$PX" ] && PX="$(settle_node "+" 2)"
  [ -z "$PX" ] && { echo "loop$i: no plus node"; break; }
  $A shell input tap $PX; sleep 1.2
  T="$(node "🔥")"; echo "pick$i=[$T]"
  [ -z "$T" ] && break
  tp "$T"; sleep 1
done
echo "--- dial_emojis pref:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="dial_emojis"[^/]*' | head -1
echo "--- usage counts:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="emoji_usage_counts"[^/]*' | head -1

# --- safety numbers (scroll to Account first) ---
$A shell input keyevent 4; sleep 1.5
$A shell input swipe 227 380 227 380 800
SE="$(settled Settings)"; echo "settings-node=[$SE]"; tp "$SE"; sleep 1.5
AC="$(settle_node Account 3)"
if [ -z "$AC" ]; then $A shell input swipe 227 320 227 140 400; sleep 0.6; $A shell input swipe 227 320 227 140 400; AC="$(node Account)"; fi
echo "account-node=[$AC]"; tp "$AC"; sleep 1.2
SA="$(node "Safety numbers")"; echo "safety-row=[$SA]"
if [ -n "$SA" ]; then
  tp "$SA"; sleep 1.2; cap S34_safety_list
  K="$(node Kai)"; [ -z "$K" ] && K="$(node Ada)"
  echo "chat-node=[$K]"; tp "$K"; sleep 1.4; cap S34_safety_digits
fi
$A shell input keyevent 4; $A shell input keyevent 4
echo S34F-DONE
