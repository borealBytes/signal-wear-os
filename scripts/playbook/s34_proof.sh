#!/usr/bin/env bash
# swo.34 proof: location chip (dial -> plus -> sheet -> chip -> permission),
# dial learning (3x an off-dial emoji, verified via dial_emojis pref), safety numbers page.
set -u
cd "$(dirname "$0")"; source funcs.sh
A="adb -s emulator-5554"
wake; s
$A shell am force-stop com.wearosignal.app
$A shell am start -n com.wearosignal.app/.ui.MainActivity; sleep 4; s; s
R="$(node Kai)"; [ -z "$R" ] && R="$(node Ada)"; tp "$R"; s; sleep 1.5
BX=227; BY=210   # bubble band anchor

# --- location chip ---
$A shell input swipe $BX $BY $BX 86 1000; s          # long-press then drag up to + planet (r=124)
sleep 0.6; cap S34_picker_sheet
C="$(node "Share location")"; echo "chip=[$C]"
if [ -n "$C" ]; then
  tp "$C"; s; sleep 1; cap S34_perm_dialog
  AL="$(node ALLOW)"; [ -z "$AL" ] && AL="$(node Allow)"
  echo "allow=[$AL]"; [ -n "$AL" ] && tp "$AL"
  s; sleep 2; cap S34_after_grant
fi
$A shell input keyevent 4; s

# --- dial learning: tap a likely-off-dial emoji 3x through the sheet ---
LEARN="🔥"
for i in 1 2 3; do
  $A shell input swipe $BX $BY $BX 86 1000; s
  N="$(node "$LEARN")"; echo "pick$i=[$N]"
  [ -z "$N" ] && break
  tp "$N"; s
done
echo "--- dial_emojis pref after learning:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'dial_emojis[^/]*' | head -2
echo "--- usage counts:"
$A shell "run-as com.wearosignal.app cat shared_prefs/account.xml" | grep -o 'emoji_usage_counts[^/]*' | head -2

# --- safety numbers ---
$A shell input keyevent 4; s   # leave thread -> home
$A shell input swipe 227 380 227 380 800; s          # orb hold -> menu
tp "$(node Settings)"; s; sleep 0.8
SA="$(node "Safety numbers")"; echo "safety-row=[$SA]"
tp "$SA"; s; sleep 0.6; cap S34_safety_list
K="$(node Kai)"; [ -z "$K" ] && K="$(node Ada)"
tp "$K"; s; sleep 0.8; cap S34_safety_digits
$A shell input keyevent 4; $A shell input keyevent 4; s
echo S34-PROOF-DONE
