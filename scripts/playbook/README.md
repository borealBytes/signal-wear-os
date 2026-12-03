# Demo playbook (owner doctrine 2026-12-02)

Every UI slice gets a scripted demo pass: `playbook.sh` drives the emulator over adb
(setup → seed → scene s01–s07), recording a clip per scene plus key stills, and stitches
`FULL.mp4`. Each scene carries its CHECK assertions in the header comment; the QA pass is
vision-verified against the stills — the playbook has already caught: the reply-orb planet
collision, a wrong-branch orb guard, and list-header press drift.

- `bash playbook.sh all` — full walkthrough; artifacts land under
  `~/.hermes/profiles/weardev/cache/scratch/dialshots/playbook/` (stills/, clips/, FULL.mp4)
- `bash playbook.sh s0N_*` — re-shoot one scene (state may need a relaunch first)
- scenes: s01 even ring · s02 fire · s03 spin+zoom · s04 in-app grid · s05 change/undo ·
  s06 chat orb cross (info → call → delete → group info) · s07 settings slow scroll + dial editor

Geometry constants: screen center (227,227) px; orb/menu planets at ±88 px (44dp @ 2.0);
bubble anchor re-read per scene via `anchor`. uiautomator sees semantic nodes only — dial
planets in threads are tapped by geometry, never by dump.
