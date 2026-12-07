#!/usr/bin/env bash
# swo.34 proof FINAL. Gesture law learned the hard way: `input swipe` moves from
# t=0 so the long-press never arms; motionevent DOWN + still hold + (optional staged
# MOVEs) + UP DOES arm and — because the pointer moved or held long — the ring stays
# open after release (P4/P5 dumps proved planets in the tree). Commit = plain TAP at
# the planet's LIVE bounds from the a11y dump (the ring snap rotates positions).
set -u
cd "$(dirname "$0")"; source funcs.sh
A="adb -s emulator-5554"
BX=227; BY=210
settled(){ for _t in 1 2 3 4 5 6 7 8 9 10; do sleep 1.5; node "$1" && return 0; done; echo ""; }
settle_node(){ for _t in $(seq 1 "$2"); do N1=$(node "$1"); [ -n "$N1" ] && { echo "$N1"; return; }; sleep 1.3; done; echo ""; }
open_dial(){ # arm with a still hold, nudge to create 'moved', release
  $A shell input motionevent DOWN $BX $BY
  sleep 0.8
  $A shell input motionevent MOVE $BX $((BY-30))
  sleep 0.2
  $A shell input motionevent MOVE $BX $((BY-60))
  sleep 0.2
  $A shell input motionevent UP $BX $((BY-60))
  sleep 1.0
}

wake
$A shell am force-stop com.wearosignal.app
$A shell am start -n com.wearosignal.app/.ui.MainActivity >/dev/null
H="$(settled "Signal Wear OS")"; echo "home=[$H]"
R="$(node Kai)"; [ -z "$R" ] && R="$(node Ada)"; echo "row=[$R]"; tp "$R"; sleep 2

open_dial; cap V9_open
PX="$(settle_node "＋" 4)"; [ -z "$PX" ] && PX="$(settle_node "+" 2)"
echo "plus-planet-live=[$PX]"
[ -n "$PX" ] && { $A shell input tap $PX; sleep 1.4; }
cap S34_picker_sheet
C="$(settle_node "Share location" 4)"; echo "chip=[$C]"
if [ -n "$C" ]; then
  tp "$C"; sleep 1.6; cap S34_perm_dialog
  AL="$(node ALLOW)"; [ -z "$AL" ] && AL="$(node Allow)"
  echo "allow=[$AL]"; [ -n "$AL" ] && tp "$AL"
  sleep 2.5; cap S34_after_grant
fi
$A shell input keyevent 4; sleep 0.8   # close permission and/or sheet
$A shell input keyevent 4; sleep 0.8   # belt: if a second dialog layer remained

nav_thread(){ # cold, deterministic: (re)open app + enter Kai/Ada thread
  $A shell am force-stop com.wearosignal.app
  $A shell am start -n com.wearosignal.app/.ui.MainActivity >/dev/null
  for _t in 1 2 3 4 5 6 7 8; do sleep 1.5; node "Signal Wear OS" >/dev/null && break; done
  R="$(node Kai)"; [ -z "$R" ] && R="$(node Ada)"; tp "$R"; sleep 2
}

for i in 1 2 3; do
  nav_thread
  open_dial
  PX="$(settle_node "＋" 4)"; [ -z "$PX" ] && PX="$(settle_node "+" 2)"
  [ -z "$PX" ] && { echo "loop$i: no plus node"; break; }
  $A shell input tap $PX; sleep 1.2
  T="$(settle_node "🔥" 3)"; echo "pick$i=[$T]"
  [ -z "$T" ] && break
  tp "$T"; sleep 1.2
done
echo "--- dial_emojis pref:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="dial_emojis"[^/]*' | head -1
echo "--- usage counts:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="emoji_usage_counts"[^/]*' | head -1

$A shell input keyevent 4; sleep 1.5
$A shell input swipe 227 380 227 380 800   # orb hold (menu opens on still-hold fine)
SE="$(settled Settings)"; echo "settings-node=[$SE]"; tp "$SE"; sleep 1.5
AC="$(settle_node Account 3)"
[ -z "$AC" ] && { $A shell input swipe 227 320 227 140 400; $A shell input swipe 227 320 227 140 400; AC="$(node Account)"; }
echo "account-node=[$AC]"; tp "$AC"; sleep 1.2
SA="$(node "Safety numbers")"; echo "safety-row=[$SA]"
if [ -n "$SA" ]; then
  tp "$SA"; sleep 1.2; cap S34_safety_list
  K="$(node Kai)"; [ -z "$K" ] && K="$(node Ada)"
  echo "chat-node=[$K]"; tp "$K"; sleep 1.4; cap S34_safety_digits
fi
$A shell input keyevent 4; $A shell input keyevent 4
echo S34FINAL-DONE
