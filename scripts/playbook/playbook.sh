#!/bin/bash
# ── Signal Wear OS — DEMO PLAYBOOK ─────────────────────────────────────────────
# Codified per the owner 2026-12-02 ruling: every feature gets a scripted demo
# scene — short clip per feature + the full walkthrough stitch — VISION-VERIFIED
# from the captured stills each run. Re-run after every UI slice:
#   bash playbook.sh setup        fresh install + navigate into the Kai thread
#   bash playbook.sh s01 ... s07  record ONE feature clip (+ key stills)
#   bash playbook.sh all          setup + every scene + concat FULL.mp4
# Verification contract: after a run, every scene's key still is fed to a vision
# pass with the CHECK note below; any FAIL = file an issue on the scene, fix, re-run.
export PATH=/run/media/clay/dev/hermes-wearos-worktrees/devkit/android-sdk/platform-tools:$PATH
A="adb -s emulator-5554"
P=/home/clay/.hermes/profiles/weardev/cache/scratch/dialshots/playbook
APK=/run/media/clay/dev/wearosignal/orb-redesign/app/build/outputs/apk/debug/app-debug.apk
BX=170; BY=200; R=124; mkdir -p $P/clips $P/stills
s(){ sleep 1.4; }
wake(){ $A shell input keyevent KEYCODE_WAKEUP; $A shell svc power stayon true; }
cap(){ wake; $A exec-out screencap -p > "$P/stills/$1.png"; }
dump(){ $A shell uiautomator dump /sdcard/n.xml >/dev/null 2>&1; $A pull /sdcard/n.xml /tmp/n.xml >/dev/null 2>&1
  python3 - <<'EOF'
import html,re
d=open('/tmp/n.xml',encoding='utf-8').read()
for tag in re.findall(r'<node[^>]*>',d):
    at=dict(re.findall(r'([\w-]+)="([^"]*)"',tag))
    t=html.unescape(at.get('text','') or at.get('content-desc',''))
    m=re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]',at.get('bounds',''))
    if t and m: print(t, (int(m[1])+int(m[3]))//2, (int(m[2])+int(m[4]))//2)
EOF
}
pyf(){ python3 -c '
import sys
mode=sys.argv[1]; t=sys.argv[2]
ex=int(sys.argv[3]) if len(sys.argv)>3 else 0; ey=int(sys.argv[4]) if len(sys.argv)>4 else 0
best=None; bd=None
for line in sys.stdin:
    p=line.rstrip("\n").rsplit(" ",2)
    if len(p)!=3: continue
    txt,x,y=p[0],int(p[1]),int(p[2])
    if txt==t:
        if mode=="first": print(x,y); break
        d=(x-ex)**2+(y-ey)**2
        if bd is None or d<bd: bd=d; best=(x,y)
if mode=="near" and best: print(*best)
' "$@"; }
node(){ dump | pyf first "$1"; }
nodeb(){ dump | pyf near "$1" "$2" "$3"; }
tp(){ [ -n "$1" ] && $A shell input tap $1; s; }
anchor(){ N=$(node "Ping me when the APK lands"); [ -n "$N" ] && { BX=${N% *}; BY=${N#* }; }; }
opendial(){ $A shell input swipe $BX $BY $BX $BY 800; }
RECPID=""; RECNAME=""
record(){ wake; RECNAME=$1; $A shell screenrecord --time-limit "$2" --bit-rate 6000000 /sdcard/$1.mp4 & RECPID=$!; }
pullclip(){ while kill -0 $RECPID 2>/dev/null; do sleep 1; done; sleep 1; $A pull /sdcard/$RECNAME.mp4 "$P/clips/$RECNAME.mp4"; }
tolist(){ for i in 1 2 3 4; do dump | grep -q Find.people && return 0; $A shell input keyevent 4; s; done
  $A shell am force-stop org.thoughtcrime.securesms 2>/dev/null
  $A shell am force-stop com.wearosignal.app; $A shell am start -n com.wearosignal.app/.ui.MainActivity; s; s
  dump | grep -q Find.people; }

inthread(){ dump | grep -q '^Keyboard ' && return 0
  for i in 1 2 3; do tp "$(nodeb Kai 100 130)"; dump | grep -q '^Keyboard ' && return 0; done; return 1; }

setup(){
  $A shell settings put system screen_off_timeout 2147483647
  $A shell dumpsys deviceidle disable >/dev/null; $A shell svc power stayon true
  $A shell pm clear com.wearosignal.app >/dev/null
  $A install -r -g "$APK" >/dev/null
  $A push "$P/../inject.sh" /data/local/tmp/inject.sh >/dev/null
  $A shell chmod 644 /data/local/tmp/inject.sh
  echo "PREF=$($A shell run-as com.wearosignal.app sh /data/local/tmp/inject.sh 2>&1 | tr -d '\r')"
  $A shell am start -n com.wearosignal.app/.ui.MainActivity; s; s
  $A shell input tap 227 324; s; wake; s
  tp "$(node 'Try a preview')"; tp "$(node 'Kai')"; s
  inthread || { echo "SETUP FAIL: cannot reach thread"; return 1; }
  anchor; echo "SETUP OK anchor=$BX,$BY"
}

s01_ring(){  # CHECK: still shows the OPEN ring: 👍 center, ＋ straight up, 👎 straight down,
             # 💯 straight left, 🗑 upper-left, planets EVENLY spaced, NO arrows/chevrons.
  record s01_ring 12; anchor; opendial; s; cap S01_ring; s
  tp "30 430"; pullclip; }   # close the dial by tapping the scrim corner (BACK would pop the thread!)

s02_fire(){  # CHECK: S02_lit shows 👎 planet enlarged + cyan rim ~full; S02_fired shows a
             # 👎 pill under the bubble (dial gone).
  inthread; record s02_fire 14; anchor; opendial; s
  $A shell input swipe $BX $BY $BX $((BY+110)) 1500; s; cap S02_lit
  tp "$BX $((BY+124))"; s; cap S02_fired; sleep 2; pullclip; }

s03_spin(){  # CHECK: S03_midspin (video frame) = ring rotated + BLUE circle at the finger;
             # S03_fired = 😮 pill added under the bubble.
  inthread; record s03_spin 16; anchor; opendial; s
  $A shell input swipe $BX $BY $((BX+200)) $BY 1400
  ( sleep 0.3; cap S03_midspin & ); s; s
  tp "$((BX+88)) $((BY-88))"; s; cap S03_fired; sleep 2; pullclip; }

s04_grid(){  # CHECK: S04_grid = big 'React' emoji card filling the middle, 5-col grid;
             # S04_fired = 🎉 pill replaces the reaction under the bubble.
  inthread; record s04_grid 14; anchor; opendial; s
  tp "$BX $((BY-124))"; s; s; cap S04_grid
  tp "$(node 🎉)"; s; s; cap S04_fired; sleep 2; pullclip; }

s05_change_undo(){ # CHECK: S05_open shows ↩️ planet beside ＋ (reaction exists);
             # S05_changed = pill swapped to 👍; S05_removed = pill GONE.
  inthread; record s05_change_undo 20; anchor; opendial; s; cap S05_open
  tp "$BX $BY"; s; s; cap S05_changed
  anchor; opendial; s
  tp "$((BX-80)) $((BY-95))"; s; s; cap S05_removed; sleep 1; pullclip; }

s06_chatorb(){ # swo.23 CHECK: S06_orb = 4-planet cross (📞 up, 📌 right, 🗑 down, ℹ️ left,
             # initial center, caption); S06_info = Kai direct-chat info; S06_calling = call
             # screen from the 📞 planet; S06_gone = Ada deleted; S06_groupinfo = Launch Crew
             # member list (the group case the owner asked for).
  tolist || { echo "s06 FAIL: cannot reach list"; return 1; }
  record s06_chatorb 30
  sleep 1
  $A shell input swipe 37 227 37 227 900; s; cap S06_orb          # long-press Kai AVATAR: cross at center (227,227), ±88px
  # swo.24 ZOOM PROOF: slide center→📞 and snapshot MID-DRAG — the approached planet swells,
  # the rest shrink (dial law in flat space); release over 📞 fires the call.
  $A shell input swipe 227 227 227 139 1800 & DRAG=$!; sleep 0.7; cap S06_zoom; wait $DRAG
  s; s; cap S06_calling
  tolist; sleep 1
  $A shell input swipe 37 227 37 227 900; s
  $A shell input swipe 227 227 139 227 1800 & DRAG=$!; sleep 0.7; cap S06_zoom2; wait $DRAG   # slide to ℹ️
  s; s; cap S06_info                             # 📞 up → call screen (row button retired, planet replaced it)
  tolist || { echo "s06 FAIL after call"; return 1; }
  $A shell input swipe 37 370 37 370 900; s                       # long-press Ada avatar
  tp "227 315"; s; cap S06_confirm                                # 🗑 down → red ❗
  tp "227 315"; s; s; cap S06_gone                                # confirm → Ada gone
  tolist; s
  $A shell input swipe 37 370 37 370 900; s                       # Launch Crew (now row 2) avatar
  tp "139 227"; s; s; cap S06_groupinfo                            # ℹ️ → members listed by name
  tp "227 40"; pullclip; }

s08_orbit(){  # CHECK: S26_orbit = contact ring (planets + magnifier + caption); S26_orbit_spin
             # = mid-drag (rotated, focused planet enlarged); S26_fired = release opened a
             # thread WITHOUT any tap (swo.25/26 owner law: "let go on it and that executes").
  tolist || return 1
  record s08_orbit 16
  tp "227 388"; s
  $A shell input swipe 227 330 227 110 400; s
  $A shell input swipe 227 330 227 110 400; s
  $A shell input swipe 227 330 227 110 400; s
  cap S26_orbit
  $A shell input touchscreen swipe 120 160 330 160 2800 & SW=$!
  sleep 1.3
  cap S26_orbit_spin
  wait $SW; s; s
  cap S26_fired
  inthread || true
  pullclip; }

s07_tour(){  # CHECK: S07_a..d = every settings screen, slowly; S07_dialcard = Reaction dial
             # editor; S07_fired = 💯 pill after the swap (slot 1 under the thumb).
  record s07_tour 30
  inthread
  $A shell input swipe 227 388 227 388 800; s; cap S07_fan
  tp "$(node Settings)"; s; cap S07_a
  # swo.29: settings is a drill-down tree — the tour dives into Appearance for the dial
  # editor, and the back gesture (hardware/g swipe) must return to the tree.
  $A shell input swipe 227 320 227 90 900; s; cap S07_b
  tp "$(node Appearance)"; s; cap S07_c
  $A shell input swipe 227 320 227 90 900; s; cap S07_d
  $A shell input swipe 227 320 227 90 900; s; cap S07_dialcard
  $A shell input keyevent 4; s; cap S07_back_to_tree
  tp "$(node 👎)"; tp "$(node 💯)"; s; s; cap S07_swapped
  $A shell input keyevent 4; s; inthread; anchor
  opendial; s
  tp "$BX $((BY+124))"; s; s; cap S07_fired; pullclip; }

case "${1:-all}" in
  setup) setup;;
  s0[1-8]*) "$1";;
  all) setup
    for sc in s01_ring s02_fire s03_spin s04_grid s05_change_undo s06_chatorb s07_tour s08_orbit; do
      echo "== $sc =="; "$sc"
    done
    { for c in s01_ring s02_fire s03_spin s04_grid s05_change_undo s06_chatorb s07_tour s08_orbit; do
        echo "file '$P/clips/$c.mp4'"; done; } > $P/clips/list.txt
    ffmpeg -y -loglevel error -f concat -safe 0 -i $P/clips/list.txt -c copy $P/FULL.mp4
    echo "== MANIFEST =="; ls -la $P/clips/*.mp4 $P/FULL.mp4; sha1sum $P/stills/S0*.png | head -30;;
esac
