# ProwlCat: 0.1 specification (engine)

Status: **frozen at 0.1.0** (versionCode 6, git tag `v0.1.0`; built and tested as "0.6" before the renumbering, see [CHANGELOG](../CHANGELOG.md)).
This document describes what 0.1 does and the numbers it runs on. Where a number is a tuning choice rather than
a platform requirement, it says so. "Measured" means it came from the test suite, not from a real device.

---

## 1. Purpose and scope

A virtual cat that wanders over other apps on an Android phone, walking along and sitting on the top edges of
on-screen UI elements ("ledges"). It is for personal use and sideloaded, not distributed through Google Play.

| | |
|---|---|
| Platform | Android 8.0+ (minSdk 26), targetSdk / compileSdk 35 |
| Language / UI | Kotlin, Android framework only (no AndroidX at runtime), all graphics drawn with `Canvas` (no image assets) |
| Distribution | Debug-signed APK, sideloaded |
| Not supported | iOS (no system-wide overlay or screen-content access). Google Play distribution (Play policy restricts AccessibilityService use, see §9) |

## 2. Permissions and platform mechanisms

| Mechanism | Why | Notes |
|---|---|---|
| `AccessibilityService` (`BIND_ACCESSIBILITY_SERVICE`) | Read on-screen element bounds to find ledges; host overlay windows | User enables it in Settings → Accessibility. On Android 13+, sideloaded apps need App info → ⋮ → "Allow restricted settings" first |
| `TYPE_ACCESSIBILITY_OVERLAY` windows | Draw over other apps | Needs no `SYSTEM_ALERT_WINDOW` ("Display over other apps") and no foreground service. Not subject to Android 12's untrusted-touch blocking |
| Service config | `canRetrieveWindowContent`, `flagRetrieveInteractiveWindows`, `flagIncludeNotImportantViews`, events: window state / content changed, view scrolled, windows changed, `notificationTimeout` 250 ms | `settingsActivity` links the service's Settings page to the app |

No network access. No data stored except preferences and a local diagnostic log (§8).

## 3. Architecture

```
CatService (AccessibilityService)
 ├─ LedgeScanner        - accessibility tree → ledges   [background "ledge-scan" thread]
 ├─ CatEngine           - frame loop + overlay windows  [main thread]
 │   ├─ CatBrain        - behaviour state machine + physics + props
 │   ├─ CatPainter      - Canvas drawing of cat, props, debug ledges
 │   └─ SpriteWindow ×2 - small moving windows (cat, prop) + hit window + optional debug window
 └─ CrashLog            - on-device lifecycle / crash log
MainActivity            - settings / status screen
```

**Coordinate space.** All windows use the same flags and `TOP|START` gravity, so their `LayoutParams.x/y` share one
"overlay space". The cat's position is kept in overlay space. Ledges are converted from screen space (node bounds)
by subtracting the overlay origin, which is calibrated at runtime (§4.3).

## 4. Ledge detection

### 4.1 Algorithm (`LedgeScanner`)
1. Take all windows from `getWindows()`, sorted by layer from the top down. Skip `TYPE_ACCESSIBILITY_OVERLAY` windows.
2. Walk each window's node tree depth-first (cap: **2500 nodes per window**). Skip nodes that are not
   `isVisibleToUser` and don't descend into them.
3. For each node whose bounds, clipped to its window, are at least **40 dp wide** and **10 dp tall**, the top edge
   is a candidate ledge.
4. Remove the parts of that edge covered by any window above it, e.g. the keyboard.
5. Drop ledges within 4 dp of the top or bottom of the screen.
6. Merge ledges within **3 dp** vertically whose spans overlap or touch.
7. Always add the bottom of the screen as a full-width floor.

### 4.2 Scan scheduling (`CatService`)
| Trigger | Behaviour |
|---|---|
| Accessibility event | Trailing debounce: scan after **300 ms** of quiet, but never more than **1000 ms** after the first unscanned event |
| Heartbeat (every 2 s with the screen on, 10 s with it off) | Scan if none has run in **2000 ms**. Also restarts the animation if it stalled |
| Screen on, settings change, cat shown | Immediate scan |
| Screen off, or cat put away | No scans |

Only one scan runs at a time. A request that arrives mid-scan queues exactly one follow-up. Scans run on a
dedicated `HandlerThread`, and results are applied on the main thread. Exceptions during a scan (windows changing
under it) are ignored, and the next scan retries.

### 4.3 Origin calibration
The overlay origin is found by locating the app's own cat window in `getWindows()` (matched by type and exact pixel
size): origin = window bounds − its `LayoutParams` position. This is only trusted when the window hasn't moved for
≥ 500 ms. The full-screen debug window, when shown, is a fallback reference. A manual vertical fine-tune
(−40…+40 dp, positive moves the cat down) is applied on top.

> History: V0.2 used `View.getLocationOnScreen()`, which put the cat about half its height above surfaces on the
> test device. Window bounds from `getWindows()` are in the same space as node bounds and fixed it.

## 5. Behaviour (`CatBrain`)

### 5.1 Physical constants (tuning choices)
| | Value |
|---|---|
| Cat half-width (for ledge fit) | 22 dp |
| Walk / run speed | 55 / 210 dp/s |
| Gravity | 2200 dp/s² |
| Jump reach: horizontal / up / down | 260 / 450 / 600 dp |
| Jump arc height | 35 dp + 0.6 × rise |
| Jump duration | 0.35 s + distance / (900 dp/s), after a 0.35 s crouch (butt wiggle) |
| Re-anchor tolerance after a rescan | 48 dp: a grounded cat follows its ledge if it moved less than this, otherwise it falls |
| Minimum ledge width for a jump target | 2 × half-width |

### 5.2 Poses
`SIT, WALK, RUN, CROUCH, JUMP, FALL, SLEEP, KNEAD, BAT, KNOCK`. Grounded poses (ride along with ledges, fall if
the ledge vanishes): all except `JUMP` and `FALL`.

### 5.3 Decision table
When a sit, sleep or bat timer expires, one random draw `r ∈ [0,1)` picks the next action. If the chosen action
isn't possible, it falls through to the next row:

| r < | Action | Condition | Duration |
|---|---|---|---|
| 0.28 | Jump to another ledge | a ledge within reach (§5.1) exists | n/a |
| 0.45 | Walk to a random point on the ledge | usable span > half-width | n/a |
| 0.52 | Zoomies: run to the far end, 50% chance of running back | usable span > 4 × half-width | n/a |
| 0.62 | Knock something off (§5.4) | no prop active; ledge ≥ 4 × half-width; edge not at screen edge (12 dp margin) | n/a |
| 0.70 | Bat at the air | always | 2.5–4.5 s |
| 0.77 | Make biscuits (knead); then 50% sleep (8–16 s) | always | 4–8 s |
| 0.88 | Sleep | always | 6–14 s |
| else | Sit | always | 1–4 s |

Other rules: after landing, sit 1.5–3.5 s. After a walk, sit 2–5 s. If nothing in reach, jump to the nearest ledge
above (so it never gets stuck on the floor).

Behaviour mix in a 30-minute simulation (measured): sit ≈ 40%, sleep ≈ 25%, walk ≈ 9%, bat ≈ 7%, knead ≈ 7%,
knock ≈ 6%, jump ≈ 3%, run ≈ 1.5%.

### 5.4 Knocking things off
1. Spawn a prop (mug, pot plant or ball of yarn) **7 dp** inside a ledge edge.
2. Walk to **24 dp** behind it, facing the edge.
3. Tap cycle **1.3 s**: the paw reaches at 0.1–0.3 s, pushes at **0.3 s** (1–3.5 dp per push), retracts, then the
   head tilts towards the viewer.
4. When the prop's centre passes the edge, it falls: vx 45 dp/s, vy −60 dp/s, spin 250–450°/s, same gravity.
5. It bounces once if the impact is above 350 dp/s (×0.3 restitution), lies still, fades from 1.5 s, and is
   removed at 2.5 s. A prop left untouched is removed after 40 s.
6. The cat sits and watches for 2.5–4.5 s.

### 5.5 Safety rules (added after the "stops after a while" reports)
- Walk and run targets are clamped to the screen; otherwise a ledge extending past the screen edge left the cat
  walking on the spot forever.
- A falling cat that reaches the screen bottom lands on a synthetic floor; otherwise, after a rotation, it could
  fall forever.

## 6. Interaction
| Gesture | Result |
|---|---|
| Tap the cat | Walk / run / jump, ⅓ each (measured: 188 / 206 / 206 of 600). Ignored while airborne. Abandons any knock-off in progress |
| Long-press the cat | Haptic feedback + toast; the cat is put away (windows removed, no scans or animation) |
| Bring it back | Open the app, tap "Bring the cat back", or turn the service off and on |

The touch target is an invisible 64 × 58 dp window over the cat. Everything outside it passes touches through.

## 7. Rendering and performance

### 7.1 Windows
| Window | Size | Touchable | Moves |
|---|---|---|---|
| Cat | 240 × 220 dp | no | Only when the cat comes within 42 dp horizontally / 62 dp above / 12 dp below its edge; recentred with the feet at 62% height |
| Prop | 120 × 140 dp | no | Same rule (18 / 24 / 8 dp); exists only while a prop exists |
| Hit target | 64 × 58 dp | yes | At most every 100 ms, and only if it's ≥ 4 dp off |
| Debug ledges | full screen | no | Only while "Show detected ledges" is on; redrawn after each scan |

### 7.2 Frame rate (`Choreographer`)
| Pose | fps |
|---|---|
| Jump, fall, run, or a prop falling | 60 (every vsync) |
| Walk, crouch, knock, bat, knead | 30 |
| Sit, sleep | 12 |

Below 60 fps it uses `postFrameCallbackDelayed(1000/fps − 6 ms)` and then waits for the next vsync. Frame
`dt` is capped at 0.1 s. It stops on screen off and restarts on screen on, with the heartbeat watchdog as backup.

### 7.3 Measured budget (Robolectric, 30 simulated minutes, 120 Hz vsync)
| Metric | 0.1 | Pre-0.1 design |
|---|---|---|
| Average fps | 24.7–27.2 (varies with random behaviour) | 120 (every vsync) |
| Pixels per frame | 660 × 605 ≈ 0.40 MP (at 2.75× density) | 1080 × 2400 ≈ 2.59 MP |
| Cat window moves | ≈ 21 / min | n/a (full screen) |
| Hit window moves | ≈ 65–77 / min | ≈ every 2nd frame while moving |
| Prop window moves | ≈ 40 / min, only while a prop falls | n/a |

**Not measured:** scan time and battery drain on a real device. The debug readout shows scan time, nodes visited
and current fps on-device.

## 8. Settings and diagnostics (`MainActivity`)
- Status line: service on/off, cat out or put away, app version.
- Buttons: Bring the cat back · Open accessibility settings · Open app info (battery / restricted settings).
- "Show detected ledges (debug)": magenta ledge lines, plus a readout of origin, origin source, manual offset,
  ledge count, last and average scan time, nodes visited, and fps.
- Vertical fine-tune slider (−40…+40 dp).
- Service log (`CrashLog`, last 60 entries, 15 shown): service connected / unbound / destroyed, and any uncaught
  exception (first 8 stack lines).
- Preferences: `show_ledges`, `y_offset_dp`, `hidden`. Opening the app or (re)connecting the service clears `hidden`.

## 9. Known limitations
- Apps that don't expose an accessibility tree (many games, some Flutter / Unity apps) give no ledges, only the floor.
- In lists, each row's top edge is a ledge, so the cat sits *between* rows.
- Scrolling faster than 48 dp per scan interval knocks the cat off its ledge (by design).
- When the cat window recentres there may be a one-frame jump.
- Scans include "not important" views (better ledges, more nodes). Excluding them is the next lever if scans are slow.
- Google Play: the AccessibilityService policy requires a disclosed, permitted use, so this design is for sideloading.
- Sideload installs can be blocked by Play Protect or the OEM's "auto blocker". Updates need the same debug key.
- OEM battery managers can stop the service. Recommended: battery set to "Unrestricted".

## 10. Tests (`./gradlew testDebugUnitTest`)
| Test | Checks |
|---|---|
| `CatBrainTest.fallsLandsAndRoams` | 30 simulated min: stays on ledges when grounded, visits all ledges, uses every pose, knocks something off |
| `CatBrainTest.fallsWhenLedgeDisappears` | Falls and lands lower when its ledge vanishes |
| `CatBrainTest.pokeMixAndSafety` | Tap distribution ≈ ⅓ each over 600 taps |
| `CatBrainTest.neverStuckOffScreenOrAtEdge` | Off-screen ledges + rotation: never stuck moving > 40 s, never below the screen |
| `EngineEfficiencyTest` | Real engine, 30 min at 120 Hz: average fps < 35; reports window-move rates |
| `CatRenderPreview` | Renders every pose to PNG via Robolectric native graphics (visual check) |

## 11. Build
JDK 17+, Android SDK platform 35, AGP 8.9.1, Kotlin 2.1.0, Gradle 8.14.3 (wrapper). `./gradlew assembleDebug`.
The test dependencies (Robolectric 4.14.1) resolve through Google's Maven Central mirror, configured in
`settings.gradle.kts`, because `repo.maven.apache.org` rate-limited this build environment.
