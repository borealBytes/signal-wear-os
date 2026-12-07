#!/usr/bin/env bash
# swo.34 proof (content-settled variant): location chip via dial->plus->sheet,
# dial learning (3x off-dial emoji, verified via dial_emojis pref), safety numbers page.
set -u
cd "$(dirname "$0")"; source funcs.sh
A="adb -s emulator-5554"
settled(){ # $1 = marker text: wait until the a11y tree shows it (cold start + sqlcipher can take ~10s)
  for _t in 1 2 3 4 5 6 7 8 9 10; do sleep 1.5; node "$1" && return 0; done; echo ""; }
wake
$A shell am force-stop com.wearosignal.app
$A shell am start -n com.wearosignal.app/.ui.MainActivity >/dev/null
H="$(settled "Signal Wear OS")"; echo "home=[$H]"
R="$(node Kai)"; [ -z "$R" ] && R="$(node Ada)"; echo "row=[$R]"; tp "$R"; sleep 2
BX=227; BY=210   # bubble band anchor

# --- location chip ---
$A shell input swipe $BX $BY $BX 86 1000   # long-press bubble, drag up to + planet (r=62*density=124)
sleep 1.2; cap S34_picker_sheet
C="$(node "Share location")"; echo "chip=[$C]"
if [ -n "$C" ]; then
  tp "$C"; sleep 1.6; cap S34_perm_dialog
  AL="$(node ALLOW)"; [ -z "$AL" ] && AL="$(node Allow)"
  echo "allow=[$AL]"; [ -n "$AL" ] && tp "$AL"
  sleep 2.5; cap S34_after_grant
fi
$A shell input keyevent 4

# --- dial learning: tap an off-dial emoji 3x through the sheet ---
for i in 1 2 3; do
  $A shell input swipe $BX $BY $BX 86 1000; sleep 1.2
  N="$(node "🔥")"; echo "pick$i=[$N]"
  [ -z "$N" ] && break
  tp "$N"; sleep 1
done
echo "--- dial_emojis pref after learning:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="dial_emojis"[^/]*' | head -1
echo "--- usage counts:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'name="emoji_usage_counts"[^/]*' | head -1

# --- safety numbers ---
$A shell input keyevent 4; sleep 1.5
$A shell input swipe 227 380 227 380 800
SE="$(settled Settings)"; echo "settings-node=[$SE]"; tp "$SE"; sleep 1.5
$A shell input swipe 227 320 227 140 500   # scroll toward Account (bottom section)
SA="$(node "Safety numbers")"; echo "safety-row=[$SA]"
if [ -n "$SA" ]; then
  tp "$SA"; sleep 1.2; cap S34_safety_list
  K="$(node Kai)"; [ -z "$K" ] && K="$(node Ada)"
  tp "$K"; sleep 1.4; cap S34_safety_digits
fi
$A shell input keyevent 4; $A shell input keyevent 4
echo S34-PROOF-DONE
