<p align="center">
  <img src="docs/icon/icon.png" alt="Signal Wear OS" width="128" />
</p>

# Signal Wear OS

*Author: **Superior Byte Works, LLC** — Clayton Young.*

An independent, open-source **Signal client for Wear OS**, rebuilt for round watch screens from a
Galaxy Watch 4 up (Wear OS 3+ / API 30+, `armeabi-v7a` / `arm64-v8a`). This repository is the fork
line maintained by **Superior Byte Works, LLC** ([@borealBytes](https://github.com/borealBytes)) of
[wearosignal](https://github.com/soycamiloypunto/wearosignal) by
Cristian Camilo — a substantially re-worked line focused on watch-first interaction (orb fan,
reaction dial, pinch-scaled text, bezel scrolling), a disciplined media cache with a global budget,
and an optional app PIN lock. See [FORK.md](FORK.md) for provenance and the modification notices.

> **Legal**: not affiliated with or endorsed by Signal Messenger, LLC. Signal™ and the Signal logo
> are trademarks of Signal Messenger, LLC. Distributed under **GNU AGPLv3** ([LICENSE](LICENSE));
> upstream copyright Cristian Camilo kept intact.

---

## Feature walkthrough

Every still below was captured on an API-34 round emulator in demo mode (identical layout on
hardware; hardware proof runs use the `wear-demo` agent).

### 1 · Lock — optional PIN, like Signal on phones

Turn on **Settings → App lock → Set PIN** and every cold start (and every return from background)
asks for a 4–8 digit PIN. Five wrong tries start an exponential cool-down; there is no PIN recovery
(Signal's own model) — **Wipe app** resets to a fresh pairing.

| Input | `1 2 3 4` keypad, ⌛ backspace, OK |
| Storage | PBKDF2-SHA256 × 120 000, random salt — verifier only, never the PIN |
| Lock-out | ≥ 5 fails → 30 s, doubling each strike, capped ~32 min |
| Re-entry | ON_STOP re-arms the lock; the live process re-asks |

<img src="docs/screenshots/01-lock.png" alt="Lock screen" width="180" /> <img src="docs/screenshots/02-lock-wrong-pin.png" alt="Wrong PIN" width="180" />

### 2 · Conversations — planetary pager + gear orb

Swipe horizontally across **planets** (worlds): the intro/preview planet, the conversation list, and
the compose surface. The list planet carries a single **gear orb** bottom-right — the only button on
that screen. Rows show avatar initials, name, timestamp and preview; long-press a row for
pin / mute / delete.

<img src="docs/screenshots/11-planets.png" alt="Planets" width="180" /> <img src="docs/screenshots/03-conversations.png" alt="Conversations" width="180" />

### 3 · Thread — keyboard orb, fan, reaction dial

Inside a chat the orb defaults to the **keyboard** (the most-used action). Long-pressing the orb
fans it into gear + mic (voice-note recorder with live waveform). On any bubble,
**press-and-hold** opens a pointer-anchored **reaction dial**: tier one is your favourite nine
emojis, the planet under your finger flips to a second tier (👍👎❤️🎉⚡👀), the two arms under
the bubble are *Delete for me* / *Delete for everyone* (self bubbles only), and `+` opens the full
system picker. No automatic quick-reply chips — reactions only, on purpose.

<img src="docs/screenshots/04-thread.png" alt="Thread" width="180" /> <img src="docs/screenshots/05-orb-fan.png" alt="Orb fan" width="180" /> <img src="docs/screenshots/06-reaction-dial.png" alt="Reaction dial" width="180" /> <img src="docs/screenshots/08-reaction-chip.png" alt="Reaction chip" width="180" />

### 4 · Attachments — bubbles, full-screen, storage-honest

Photo bubbles decode straight from the (down)scaled copy on disk; **tap any photo or video for a
full-screen viewer** (video keeps system controls; tap or Back dismisses). Voice notes play in
place with a progress line. Everything received is governed by the cache budget below.

<img src="docs/screenshots/09-photo-bubble.png" alt="Photo bubble" width="180" /> <img src="docs/screenshots/10-fullscreen-photo.png" alt="Full-screen viewer" width="180" />

### 5 · Settings → Storage — per-type caps with a global governor

| Bucket | Default cap | Stepper range | Notes |
|---|---|---|---|
| Images (display copies) | 100 MB | 10–400 MB | originals auto-downscale to 2× screen-res `.ds.jpg` (q82) |
| └ full-res originals kept | 50 MB | 10–200 MB | oldest originals drop to display copies first |
| Video | 150 MB | 10–400 MB | |
| Voice notes | 200 MB | 10–400 MB | |
| Files & stickers | 50 MB | 10–400 MB | documents, GIFs, stickers |
| **Global total** | **250 MB** | 50–2000 MB | auto-scales every cap proportionally on overflow |

When the five ceilings sum above the global budget, maintenance shrinks them **by the same factor**
and says so — the card shows usage against the *effective* caps with the caption
`Total budget tight — caps scaled to N %` (example: global 60 MB vs Σ 550 MB → 14 %). A third
eviction phase then drops the globally-oldest file (after offering images their downscale pass)
until the total fits. Maintenance runs on boot, after every download, and on demand from the card.
Media older than the buckets is never lost: attachment *pointers* stay in the DB for 30 days, so
tapping an evicted photo simply re-downloads it from the CDN.

<img src="docs/screenshots/14-storage-cache.png" alt="Storage cache card" width="200" />

### 6 · Pinch to size text · bezel to scroll

On **both** the conversation list and the thread: **pinch** continuously scales chat text
(0.75×–1.5×, persisted — big text = fewer, calmer rows; small = more threads per screen; Wear OS 5+
accessibility font scale multiplies on top). Classic swipe scrolling is untouched, and the
**rotating bezel** scrolls both lists natively (`RotaryScrollableDefaults` behaviour bound to the
list state, auto-focused on entry).

<img src="docs/screenshots/16-text-large.png" alt="Large text list" width="180" /> <img src="docs/screenshots/17-text-compact.png" alt="Compact text list" width="180" />

Measured text-node heights on-device: 33 px @ 1.0× → 46 px @ 1.35× → 26 px @ 0.8× — exact ratios,
both screens.

### 7 · Pairing

**Settings → Pair device** mirrors Signal's linked-devices flow: show the 30-char code, approve on
the primary phone, keys provision over the server; unregister lives on the same card.
(Hardware note: on some watches the TLS port opens only after pairing approval — entering the code
while the watch shows the pairing screen has been the reliable path in our runs.)

<img src="docs/screenshots/12-pairing.png" alt="Pairing" width="180" />

### 8 · Settings — the regular cards, top to bottom

One scrolling page (gear orb on any home surface, gear fan-arm in any thread), in order:

| Card | What it holds |
|---|---|
| **Status** | Identity + link health (`Not linked` / poll state), manual check, unlink entry point |
| **Storage** | Live usage bars per bucket vs effective caps, all steppers, `Total cap` governor, **Reclaim space now** ([§5](#5--settings--storage--per-type-caps-with-a-global-governor)) |
| **App lock** | Set / Change / Remove PIN + keypad ([§1](#1--lock--optional-pin-like-signal-on-phones)) |
| **Notifications** | Watch-side notifications on/off — off means the phone forwards nothing to the watch |
| **Read receipts** | Watch marks reads locally; sync to contacts rides the phone setting |
| **Private lock** | System App-Lock integration — hides name & message behind the watch's own lock |
| **Screenshot security** | `FLAG_SECURE` toggle (on by default; off only for demo captures) |
| **Main button** | Orb style (glass/orb), tap action, and Left/Center/Right position |
| **Notification previews** | Per-message redaction: **All** · **Who** · **Text** · **None** (system timestamp always shows) |
| **Danger zone** | `Clear all chats` (messages only, keeps the link) and `Unlink watch` (double-confirm, wipes keys/DB/media) |

Reaction favourite slots (the dial's nine) are edited from the dial itself via `+`, not a settings card.

<img src="docs/screenshots/13-settings-status.png" alt="Settings top" width="180" /> <img src="docs/screenshots/15-app-lock-card.png" alt="App lock card" width="180" /> <img src="docs/screenshots/19-privacy.png" alt="Privacy cards" width="180" /> <img src="docs/screenshots/20-main-button.png" alt="Main button" width="180" /> <img src="docs/screenshots/21-notification-previews.png" alt="Notification previews" width="180" /> <img src="docs/screenshots/22-danger-zone.png" alt="Danger zone" width="180" />

---

## Architecture

```mermaid
graph TB
  subgraph Watch["Wear OS device"]
    UI[Compose UI<br/>planets · threads · settings] --> SNAP[Snapshot flow]
    SNAP --> DB[(SQLite<br/>messages · reactions · directory)]
    SNAP --> AS[AttachmentStore<br/>5 buckets + global governor]
    AS --> FS[/files/attachments/]
    TR[Ciphertext transport<br/>libsignal 0.94.4] --> DB
    TR -->|CDN pointers| CDN[Signal CDN v4]
    KS[Android Keystore<br/>AES-GCM 256 SecretBox] -.->|seals credentials| TR
  end
  SRV[Signal server<br/>chat/storage/cdn·svr2 pinned,<br/>whisper.store validity]
  PN[Primary phone] -->|approves code| SRV
  TR <-->|multi-device link| SRV
  CDN <--> AS
```

```mermaid
sequenceDiagram
  participant W as Watch (this app)
  participant S as Signal server
  participant P as Primary phone
  W->>S: registration + provisioning (30-char code shown)
  P->>S: enter code · approve linked device
  S-->>W: device credentials (sealed in Keystore)
  loop steady state
    S-->>W: sealed messages (fan-out, multi-device)
    W->>W: decrypt · store · notify
    S-->>W: attachment pointer (CDN id)
    W->>S: fetch now if under bucket cap · else stream on tap
  end
```

### Cache maintenance flow

```mermaid
flowchart TD
  A[maintenance trigger: boot · download · manual] --> B{sum of caps > global?}
  B -- yes --> C[scale every cap by global ÷ sum<br/>caption: caps scaled to N%]
  B -- no --> D[caps as configured]
  C --> E[per-bucket LRU eviction vs effective caps]
  D --> E
  E --> F{images over cap?}
  F -- yes --> G[re-encode originals → .ds.jpg at 2× screen res<br/>oldest originals drop to display copies]
  F -- no --> H
  G --> H{global total still over?}
  H -- yes --> I[drop globally oldest file<br/>images get downscale chance first]
  H -- no --> J[done]
  I --> J
```

### Lock state machine

```mermaid
stateDiagram-v2
  [*] --> Locked: PIN configured
  [*] --> Unlocked: no PIN
  Locked --> Unlocked: correct PIN · fail counter reset
  Locked --> Locked: wrong PIN · fails++
  Locked --> Locked: fails ≥ 5 → cooldown 30 s × 2^(fails−5)
  Unlocked --> Locked: app ON_STOP / cold start
  Locked --> Wiped: forgot PIN → wipe app data
  Wiped --> [*]: re-pair
```

---

## Security notes (final audit · swo.9)

| Control | Status |
|---|---|
| E2E crypto | Upstream `libsignal-android` double-ratchet multi-device link — this fork never invents crypto; sealed sender stays server/primary-side |
| Credentials at rest | Identity keys + device credentials sealed with **Android Keystore AES-GCM 256** (`KeystoreSecretBox`) — never plaintext prefs |
| Messages at rest | App-private SQLite under `/data/data/<pkg>` (OS file-based encryption on all target devices); no external storage |
| Backup exfil | `allowBackup=false` (D2D + cloud) — DB, media and PIN verifier never leave via auto-backup |
| Screen capture | `FLAG_SECURE` on by default in `MainActivity`; demo-only opt-out toggle (Status page) |
| App lock | PBKDF2-SHA256, 120 k iterations, random per-install salt, verifier-only; exponential lock-out; lock re-armed on lifecycle stop |
| Servers | Pinned official Signal endpoints (`chat/storage/cdn·cdn2·cdn3/cdsi/svr2.signal.org`), `whisper.store` certificate validity, **zero intermediate servers, no telemetry, no third-party trackers** |
| SQL | Fully parameterised (`selectionArgs` / bind arrays) — no concatenated user input anywhere |
| Network | HTTPS only — no `http://` literals, no cleartext exceptions; downloads capped at 50 MB each |
| Receivers | All internal receivers `exported=false`; the screenshot QA receiver exists **only in debug variants** (separate debug manifest) — release exposes nothing beyond Signal's link surface |
| Secrets | No API keys/tokens in source; identity material only inside the Keystore-sealed store |
| Play hygiene | minSdk 30 / targetSdk 35, R8/ProGuard, no exact-alarm permissions, runtime mic permission only when recording |
| Permissions | `INTERNET`, `POST_NOTIFICATIONS`, `VIBRATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `READ_CONTACTS` (optional CDSI), `RECORD_AUDIO` (prompted at use) |

Honest limits: the message DB rides OS encryption rather than its own cipher layer (same trade as
most messenger clients before an app-level DB-crypt), and the PIN is a UX gate — root access reads
the DB regardless, exactly like Signal's own phone-lock model. Both are stated here rather than
over-claimed.

---

## Development

```bash
export ANDROID_HOME=… GRADLE_USER_HOME=… JAVA_HOME=…/java-17-openjdk-amd64
./gradlew assembleDebug            # or :app:compileDebugKotlin for a fast check
./gradlew installDebug

# debug builds — QA hooks on the DevShotReceiver:
adb shell am broadcast -n com.wearosignal.app/.debug.DevShotReceiver -e demo now    # seed demo data
adb shell am broadcast -n com.wearosignal.app/.debug.DevShotReceiver -e maint now   # force cache pass
adb shell am broadcast -n com.wearosignal.app/.debug.DevShotReceiver -e pin 1234    # seed an app-lock PIN
adb shell am broadcast -n com.wearosignal.app/.debug.DevShotReceiver -e shot NAME   # capture a still
```

* `demoModeEnabled` routes sends/reactions locally so every surface is exercisable without a link.
* JVM tests cover the pure logic (cache math, dial geometry, scaling); emulator/hardware runs
  cover UI, and hardware proof never uses the owner's daily driver agent.
* Fork rules: tests green → screenshots on the PR/comment (MEDIA rule) → FORK.md note → push.

## Upstream

Original WearOSignal (Spanish README preserved in git history), by Cristian Camilo —
official page / docs: <https://soycamiloypunto.github.io/wearosignal/>. Precompiled upstream
releases target Google Play; this fork line ships as GitHub APKs until (and unless) its own track
is set up.
