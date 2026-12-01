# FORK.md — Signal Wear OS (Superior Byte Works fork of soycamiloypunto/wearosignal)

Fork of **WearOSignal** (AGPLv3, © Cristian Camilo) renamed **Signal Wear OS**.
Fork modifications © **Superior Byte Works, LLC** (Clayton Young) — commit author identity
`Superior Byte Works, LLC <borealBytes@users.noreply.github.com>`.
"Signal" is used descriptively only — this is an independent, unofficial Signal client and is not
affiliated with or endorsed by Signal Messenger, LLC.

## Branch strategy (selective upstream inheritance)

The base clone at `/run/media/clay/dev/wearosignal` is **bare**; all work happens in worktrees:

| Ref | Meaning |
|---|---|
| `origin/main` (bare: `main`) | upstream mirror — fast-forward only (`git fetch origin main:main` won't touch it since bare stores it directly: `git fetch origin`) |
| `mine/main` | our fork's long-lived main (rebrand, options, fork-only features) — `wearosignal/main` worktree |
| `feat/*` | slice branches cut from `mine/main` — e.g. `feat/orb-redesign` in `wearosignal/orb-redesign` |

Upstream never owns our history and our history never silently swallows theirs:

```bash
cd /run/media/clay/dev/wearosignal
git fetch origin                     # updates the local 'main' to upstream's tip
git -C main checkout mine/main
git merge origin/main  # wait: in a bare-based layout use: git merge main
# merge classifies conflicts hunk-by-hunk (never --ours/--theirs blind);
# to take ONE upstream feature only: git cherry-pick <sha>
```

Clean break later = stop fetching upstream; `mine/main` just continues.

## First slice: orb-redesign (this branch)

- `ui/OrbButton.kt` — the Hermes Wear OS orb (dark `#0D1117` disc, press-brighten, white glyph)
  ported from `hermes-wearos` `voice/TalkOrb.kt` (tap-only; no PTT/dial semantics here yet).
- Home screen's floating button renders **orb** (fork default) or upstream **glass** circle —
  Settings ▸ Main button (style + tap action: Settings / New message / Sync).
  Prefs in `AccountStore` (`main_button_style`, `main_button_action`).
- Rebadge: `app_name`/tile/complication → "Signal Wear OS" (5 locales); about-line credits the
  original author; `versionName` gets a `-swo` suffix so fork installs never masquerade as upstream.

## Release signing

Fork keystore (NOT upstream's shared debug key): alias `wearosignal`, store/key password
`wearosignal`, at `keystore/wearosignal.keystore` (gitignored). Master backup:
`~/.hermes/keys/wearosignal-swo-release.jks` (password noted in
`~/.hermes/keys/wearos-keystore-passwords.txt`). A signature change on an existing install forces
uninstall + re-link, so never swap this keystore once a fork build is on a watch.

## Building (uses the hermes-wearos devkit — Android SDK + NDK 27.2.12479018 already there)

```bash
cd /run/media/clay/dev/wearosignal/orb-redesign
export ANDROID_HOME=/run/media/clay/dev/hermes-wearos-worktrees/devkit/android-sdk
export GRADLE_USER_HOME=/run/media/clay/dev/hermes-wearos-worktrees/devkit/gradle-home
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
./gradlew :app:assembleRelease    # → app/build/outputs/apk/release/app-release.apk
```

## Screenshot pipeline (swo.3)

`scripts/swo-shot.sh <name> [--all]` — adb broadcast to the debug-only `DevShotReceiver`:
PixelCopy of the live window → mosaic every region the UI registered via `Modifier.shotBlur(id)`
(id classes: `name:` `prev:` `body:` `av:` `attach:` `phone:` blurred by default; `own:` `ownname:`
`ownprev:` only with `--all`) → inscribed-circle mask (corners alpha-0, the hermes circle-shot
doctrine) → PNG written under the app's external `files/shots/` and pulled. The mosaic is
area-average downsample + nearest upsample: pixel destruction, not an overlay — a shipped PNG
cannot be unblurred. Requirements: app foreground + Settings → Screenshot security OFF.

## Notification preview privacy (swo.3)

Settings pill row: **All** (sender+preview) / **Who** (sender only) / **Text** (preview only) /
**None** (generic; the system timestamp always shows). Per-chat sender/preview switches and
lock-screen redaction can only hide more, never less.

## Second slice: swo.4 — single-orb two-screen home

- `ui/HomeScreen.kt` — HorizontalPager home: page 0 conversation list, page 1 most-recent
  thread; physical back LOOPS the two pages and never quits (models the hermes-wearos
  dial pattern). Thread is no longer a nav route; the composer dock and quick-action
  FAB row are gone — exactly ONE orb on every home surface.
- Orb is configurable in Settings → Main button: style (glass/orb), tap action
  (settings / talk / keyboard / poll; legacy `compose` pref migrates to `keyboard`),
  and position (bottom-left / center / right). Keyboard lane opens the device default IME.
  Hold = new conversation.
- Emulator-proven (v0.0.9-swo.4): back-loop, orb→settings, Talk glyph swap (mic orb +
  honest 'Microphone permission needed' banner), Position pills reposition the orb,
  fresh-install pairing QR + 'Try a preview' demo lane.
- Follow-up: DevShotReceiver should log 'no foreground window' instead of an exception
  stack when a system dialog holds focus; RecentTileService privacy toggles still open.

## Third slice: swo.5 — planets from the orb

- The four removed main-screen buttons return as PLANETS: holding the orb fans them out
  on an arc above it (Settings / Keyboard / Sync / New message). The fan always opens
  skyward and shifts inward for corner-docked orbs; tapping a planet fires and folds.
- Default orb tap is now `talk` — a voice note into the most recent chat (was settings).
  Tap while fanned just folds the fan; every former button remains one gesture away.
- Emulator-proven: mic-glyph default orb, 4-planet fan (no bezel clipping), keyboard
  planet opens the Wear OS native Message-Kai input sheet (emoji/voice/keyboard).

## Fourth slice: swo.6 — page-aware orb, lean fan, Hermes chat tokens

- The orb is now PAGE-AWARE: gear on the list (the ONLY route into Settings), microphone
  on the thread (tap = voice note into the open chat). The Tap-opens preference row is gone.
- Fan trimmed to Keyboard + New message; the refresh planet is dropped (open-chat and
  app-start auto-poll plus push notifications cover sync; orb spinner rides pollNow).
- Thread bubbles use the Hermes Wear OS shipped palette: own #1E2A44 with #7A9CC6
  timestamps and knocked-out receipts, incoming #1A1D22. Long-press any bubble for the
  reaction palette (upstream feature, kept).
- Demo seed: Kai thread fleshed out (own+peer, read receipts).

## swo.9 — global cache budget, app PIN, pinch text scale, bezel scroll, README tour

- **Global budget**: `cache_global_mb` (default 250, 50–2000). When Σ per-type caps exceed it, all
  caps scale down by `global ÷ Σ` (UI: 'Total budget tight — caps scaled to N %' + usage vs
  effective caps). New maintenance phase C evicts the globally-oldest file (images offered their
  `.ds.jpg` downscale first) until the total fits. `CacheUsage` now reports `globalCapBytes`.
- **App PIN** (optional, Signal-style): `AccountStore.setPin/checkPin/clearPin` — PBKDF2-HMAC-SHA256
  × 120 000, random salt, verifier-only in prefs; ≥5 misses → exponential lock 30 s·2^(fails−5)
  (≤ ~32 min). New `ui/AppLockScreen.kt` (fitted single screen, forgot → wipe-all), `AppLock.unlocked`
  session flag, MainActivity gate + ON_STOP re-arm, Settings → App lock card (Set/Change/Remove +
  keypad). Proven on emulator: cold lock, wrong-PIN, cooldown, unlock, no-PIN passthrough.
- **Pinch text scale**: `ui/UiScale.kt` — persisted `ui_text_scale` 0.75–1.5; `ScaledUi` overrides
  `LocalDensity.fontScale` for the chat + conversation subtrees (measured 33→46→26 px node heights
  at 1.0/1.35/0.8 on both screens); pinch observes on `PointerEventPass.Initial` and never consumes,
  so one-finger scrolling still works.
- **Bezel scroll**: `RotaryScrollableDefaults.behavior/snapBehavior` + `Modifier.rotaryScrollable`
  bound to the ScalingLazy list states, auto-focus on entry (thread + conversations).
- **Reaction routing**: demo mode routes sends/reactions via `demoModeEnabled` (not `isLinked`) —
  dial reactions now persist with no pairing (row in `reactions` + chip render verified).
- **Voice bucket** (swo.8 tail): voice notes are their own cache bucket, default 200 MB,
  configurable; usage bars per bucket.
- **README**: full English feature tour with `docs/screenshots/` stills, four Mermaid diagrams
  (architecture, pairing sequence, cache flow, lock state machine) and the final audit tables.
