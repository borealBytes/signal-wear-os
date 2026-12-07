#!/usr/bin/env bash
# swo.34 proof v4 — the dial's REAL commit model (owner 2026-12-02): drag-release
# opens the ring (moved=true keeps it open), then a TAP under a planet fires it.
# ＋ sits at -90deg, r = 62dp * 2.0 density = 124px above the press origin.
set -u
cd "$(dirname "$0")"; source funcs.sh
A="adb -s emulator-5554"
BX=227; BY=210; PLUS_X=227; PLUS_Y=86
settled(){ for _t in 1 2 3 4 5 6 7 8 9 10; do sleep 1.5; node "$1" && return 0; done; echo ""; }
open_dial(){ $A shell input swipe $BX $BY $BX 150 500; sleep 0.9; }   # drag up, release: ring open
tap_planet(){ $A shell input tap $1 $2; sleep 1.2; }

wake
$A shell am force-stop com.wearosignal.app
$A shell am start -n com.wearosignal.app/.ui.MainActivity >/dev/null
H="$(settled "Signal Wear OS")"; echo "home=[$H]"
R="$(node Kai)"; [ -z "$R" ] && R="$(node Ada)"; echo "row=[$R]"; tp "$R"; sleep 2

# --- sheet via + ---
open_dial; tap_planet $PLUS_X $PLUS_Y; cap S34_picker_sheet
C="$(node "Share location")"; echo "chip=[$C]"
if [ -n "$C" ]; then
  tp "$C"; sleep 1.6; cap S34_perm_dialog
  AL="$(node ALLOW)"; [ -z "$AL" ] && AL="$(node Allow)"
  echo "allow=[$AL]"; [ -n "$AL" ] && tp "$AL"
  sleep 2.5; cap S34_after_grant
fi
$A shell input keyevent 4

# --- learning: tap 🔥 in the sheet 3x ---
for i in 1 2 3; do
  open_dial
  T="$(node "🔥")"; echo "pick$i=[$T]"
  [ -z "$T" ] && break
  tap_planet ${T% * } ${T#* } 2>/dev/null || tp "$T"
  sleep 1
done
echo "--- dial_emojis pref:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="dial_emojis"[^/]*' | head -1
echo "--- usage counts:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="emoji_usage_counts"[^/]*' | head -1

# --- safety numbers ---
$A shell input keyevent 4; sleep 1.5
$A shell input swipe 227 380 227 380 800
SE="$(settled Settings)"; echo "settings-node=[$SE]"; tp "$SE"; sleep 1.5
AC="$(node Account)"; echo "account-node=[$AC]"; tp "$AC"; sleep 1.2
SA="$(node "Safety numbers")"; echo "safety-row=[$SA]"
if [ -n "$SA" ]; then
  tp "$SA"; sleep 1.2; cap S34_safety_list
  K="$(node Kai)"; [ -z "$K" ] && K="$(node Ada)"
  echo "chat-node=[$K]"; tp "$K"; sleep 1.4; cap S34_safety_digits
fi
$A shell input keyevent 4; $A shell input keyevent 4
echo S34D-DONE
