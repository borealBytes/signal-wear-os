#!/usr/bin/env bash
# swo.34 proof v3: motionevent dial drive (DOWN, hold for long-press arm, MOVE to
# the + planet at exactly -90deg/r=124, UP => sheet), learning loop, safety page.
set -u
cd "$(dirname "$0")"; source funcs.sh
A="adb -s emulator-5554"
settled(){ for _t in 1 2 3 4 5 6 7 8 9 10; do sleep 1.5; node "$1" && return 0; done; echo ""; }
dial_to_plus(){ # long-press bubble then glide to + planet and release
  $A shell input motionevent DOWN $BX $BY; sleep 0.6
  $A shell input motionevent MOVE 227 86; sleep 0.35
  $A shell input motionevent UP 227 86; sleep 1.2
}
wake
$A shell am force-stop com.wearosignal.app
$A shell am start -n com.wearosignal.app/.ui.MainActivity >/dev/null
H="$(settled "Signal Wear OS")"; echo "home=[$H]"
R="$(node Kai)"; [ -z "$R" ] && R="$(node Ada)"; echo "row=[$R]"; tp "$R"; sleep 2
BX=227; BY=210

# --- location chip ---
dial_to_plus; cap S34_picker_sheet
C="$(node "Share location")"; echo "chip=[$C]"
if [ -n "$C" ]; then
  tp "$C"; sleep 1.6; cap S34_perm_dialog
  AL="$(node ALLOW)"; [ -z "$AL" ] && AL="$(node Allow)"
  echo "allow=[$AL]"; [ -n "$AL" ] && tp "$AL"
  sleep 2.5; cap S34_after_grant
fi
$A shell input keyevent 4

# --- dial learning: tap 🔥 (off-dial) 3x through the sheet ---
for i in 1 2 3; do
  dial_to_plus
  N="$(node "🔥")"; echo "pick$i=[$N]"
  [ -z "$N" ] && break
  tp "$N"; sleep 1
done
echo "--- dial_emojis pref after learning:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="dial_emojis"[^/]*' | head -1
echo "--- usage counts:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="emoji_usage_counts"[^/]*' | head -1

# --- safety numbers: Settings -> Account -> Safety numbers -> chat ---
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
echo S34C-DONE
