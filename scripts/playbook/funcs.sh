#!/usr/bin/env bash
# Shared capture helpers (extracted from playbook.sh so ad-hoc scripts can source them).
P="${P:-$(pwd)}"; mkdir -p "$P/stills"
A="${A:-adb -s emulator-5554}"
s(){ sleep 1.4; }
wake(){ $A shell input keyevent KEYCODE_WAKEUP; $A shell svc power stayon true; }
cap(){ wake; $A exec-out screencap -p > "$P/stills/$1.png"; }
dump(){ for _t in 1 2 3; do   # retry: cold-resume animation yields a <10KB blind tree
  $A shell uiautomator dump /sdcard/n.xml >/dev/null 2>&1; $A pull /sdcard/n.xml /tmp/n.xml >/dev/null 2>&1
  SZ=$(wc -c </tmp/n.xml 2>/dev/null || echo 0); [ "$SZ" -gt 10000 ] && break; sleep 1.2; done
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
