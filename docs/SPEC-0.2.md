# ProwlCat: 0.2+ specification (characters and later changes)

Status: covers **0.2.0** (characters; versionCode 7, tag `v0.2.0`) through **0.6.x**, with each later change in its own section.
Versions were renumbered after 0.4.0 (old labels in the [CHANGELOG](../CHANGELOG.md)). Builds on [SPEC-0.1.md](SPEC-0.1.md): everything
there still applies unless this document changes it. "Measured" means from the test suite, not a real device.

## 1. What's new
Five selectable characters (cat, dog, otter, owl, parrot), each with its own look, movement style and special
animations. Only one character is shown at a time; you choose it on the app screen and it switches live.

## 2. Architecture changes
| 0.1 | 0.2 |
|---|---|
| `CatBrain` (cat behaviour hard-coded) | `PetBrain(dp, Species)`: same state machine, driven by a `Species` profile |
| `CatPainter` | `PetPainter` (abstract base: shared palette, eyes, outlines, floating text, speech bubble, props, debug ledges) + `CatPainter`, `DogPainter`, `OtterPainter`, `OwlPainter`, `ParrotPainter` |
| `CatEngine` | `PetEngine(…, species)` |
| Poses `… KNEAD, BAT …` | Generic `SPECIAL` pose + `PetBrain.special` (index into `Species.specials`) + `specialSeed` |
| `Prop` kinds 0–2 | Kinds 0–5 (mug, plant, yarn, ball, bone, cracker) |

New preference: `character` (species id, default `cat`). Changing it rebuilds the engine.

## 3. Species profiles (`Species.kt`, tuning choices)
| | Cat | Dog | Otter | Owl | Parrot |
|---|---|---|---|---|---|
| Half-width (dp) | 22 | 24 | 26 | 16 | 15 |
| Walk / run (dp/s) | 55 / 210 | 65 / 240 | 45 / 260 (belly slide) | 30 (hop) / flies | 40 (side-step) / flies |
| Moves between ledges by | jumping | jumping | jumping | flying | flying |
| Reach: horizontal / up / down (dp) | 260 / 450 / 600 | 220 / 300 / 500 | 200 / 260 / 500 | 700 / 1400 / 1800 | 600 / 1400 / 1800 |
| Crouch before take-off (s) | 0.35 | 0.30 | 0.30 | 0.20 | 0.15 |
| Falling | gravity | gravity | gravity | flutter: 0.35 g, max 260 dp/s | flutter: 0.35 g, max 280 dp/s |
| Knocks off | mug, plant, yarn | ball, bone | n/a | n/a | cracker, mug |
| Sleep (s) | 6–14 | 8–16 | 8–16 | 8–16 | 6–12 |

**Flight** (owl, parrot) uses the jump arc with height 25 dp + 0.35 × rise and duration 0.5 s + distance / 450 dp/s.
Walkers keep 0.1's 35 dp + 0.6 × rise and 0.35 s + distance / 900 dp/s. For flyers, "run" means flying to the far
part of the current ledge (at least 40 dp away, ledge usable span ≥ 60 dp).

### 3.1 Behaviour weights
Relative weights. When a sit, sleep or special timer expires, one weighted draw picks the next action. If the
chosen action isn't possible right now, the pet sits for 1–3 s instead.

| Action | Cat | Dog | Otter | Owl | Parrot |
|---|---|---|---|---|---|
| Jump / fly to another ledge | .28 | .18 | .15 | .25 | .25 |
| Walk | .17 | .18 | .17 | .10 | .12 |
| Run (zoomies / slide / fly along) | .07 | .12 | .14 | .05 | .06 |
| Knock something off | .10 | .07 | 0 | 0 | .07 |
| Sleep | .11 | .10 | .13 | .16 | .08 |
| Sit | .12 | .06 | .09 | .12 | .07 |
| Specials | see 3.2 | | | | |

### 3.2 Specials
| Species | # | Name | Weight | Duration (s) | Animation |
|---|---|---|---|---|---|
| Cat | 0 | make biscuits | .07 | 4–8, then 50% sleep | Alternating paws, ^ ^ eyes, hearts |
| | 1 | bat at the air | .08 | 2.5–4.5 | Paw swipes up and forward, wide eyes |
| Dog | 0 | wag + pant | .12 | 3–6 | Sitting, fast tail sweep, tongue out, head bob |
| | 1 | dig | .07 | 3–5 | Chest lowered, front paws scrabble, dirt flies back |
| | 2 | scratch ear | .05 | 2–3.5 | Back leg scratching behind the ear, blissful eyes |
| | 3 | play bow | .07 | 2–3.5 | Forearms flat, bum up, tail going, "woof!" |
| Otter | 0 | juggle a pebble | .12 | 4–7 | Sitting up, pebble arcs between paws over its head |
| | 1 | groom face | .10 | 3–5 | Paws circling over cheeks |
| | 2 | crack a shell | .10 | 4–7, then 30% sleep | On its back, rock coming down on a shell on its tummy, "tok" |
| Owl | 0 | hoot | .10 | 2.5–4 | Puffs up, beak opens, "hoo" |
| | 1 | head tilt | .14 | 3–5 | Big quizzical tilts (±40°) |
| | 2 | wing stretch | .08 | 2.5–4 | One wing down and out, alternating sides |
| Parrot | 0 | dance | .10 | 4–7 | Bobbing and swaying, music notes |
| | 1 | talk | .10 | 3–4.5 | Speech bubble, beak moving. Phrase chosen by `specialSeed` from: Hello!, Pretty bird!, Cracker?, Whatcha doing?, Hi hi hi!, Love you!, Peekaboo! |
| | 2 | hang upside down | .08 | 4–8 | Hangs below the ledge by its feet, swinging |
| | 3 | preen | .07 | 3–5 | Head turned back, nibbling its wing |

### 3.3 Standard poses per species
| Pose | Dog | Otter | Owl | Parrot |
|---|---|---|---|---|
| Sit | Straight front legs, tail sweeping the floor | Upright "sentry" on hind legs | Perched; occasional look-around and tilt | Perched, tail hanging below the ledge |
| Walk | Trot | Waddle (body rolls ±3°) | Hop | Side-step waddle (rocks ±8°) |
| Run | Gallop, ears flying, tongue out | Belly slide with speed lines | (flies) | (flies) |
| Jump / fly | Stretched leap | Dive | Wings flapping | Body level, wings raised to swept back |
| Fall | Stretched, ears up | Dive | Flutter | Flutter |
| Sleep | Lying flat, head on paws | On its back, paws together | Fluffed up, tufts drooping | Head tucked back into its feathers |
| Knock | Nose-nudge (ball/bone) | n/a | n/a | Beak push (cracker/mug) |

## 4. Interaction
Tap: walk / run / jump, as 0.1. For flyers, run and jump both fly, so taps split about ⅓ walk / ⅔ fly
(measured over 600 taps: owl 201 walk / 399 fly, parrot 211 / 389; walkers 188–213 per action).
Long-press: put away, as 0.1. The toast names the character.

## 5. Rendering changes
- Pet window: **240 × 230 dp** (was 240 × 220), feet at 58% height, margins 44 dp sides / 64 dp top /
  **50 dp bottom** (was 12), so hanging tails and the upside-down parrot aren't clipped.
- `SPECIAL` runs at 30 fps. Other frame-rate rules as 0.1.

### 5.1 Measured budget (Robolectric, 30 simulated minutes each, 120 Hz vsync)
| | Cat | Dog | Otter | Owl | Parrot |
|---|---|---|---|---|---|
| Average fps | 25.1 | 25.3 | 22.8 | 25.3 | 31.5 |
| Pet window moves / min | 27 | 15 | 13 | 20 | 25 |
| Hit window moves / min | 73 | 69 | 64 | 69 | 99 |

The parrot is highest because flight runs at 60 fps and it flies more. Numbers vary between runs because
behaviour is random.

## 6. Tests
| Test | Checks |
|---|---|
| `PetBrainTest.everySpeciesRoamsAndUsesItsRepertoire` | For each species, 30 min: grounded only on ledges, visits ≥ 3 ledges, uses walk/jump/sit/sleep/special, plays **every** special, knocks something off if it can |
| `PetBrainTest.fallsWhenLedgeDisappears` | Each species falls (or flutters) to a lower ledge |
| `PetBrainTest.pokeMixForEverySpecies` | Tap split per species (see §4) |
| `PetBrainTest.neverStuckOffScreenOrAtEdge` | Each species: off-screen ledges and rotation |
| `EngineEfficiencyTest` | Each species: average fps < 40 at 120 Hz |
| `PetRenderPreview` | One PNG sheet per species with every pose and special (`docs/previews/`) |

## 7. Known limitations (in addition to 0.1 §9)
- One character at a time.
- Flyers can reach ledges anywhere within 1400 dp vertically, so on a tall screen they range much more widely than walkers.
- The parrot's phrases are fixed English strings.

## 8. Change in 0.2.1 (versionCode 8, tag `v0.2.1`): long-press opens the app
Replaces 0.1 §6's long-press behaviour.

| Gesture / control | Behaviour |
|---|---|
| Long-press the pet | Haptic feedback, then opens the ProwlCat app screen (`FLAG_ACTIVITY_NEW_TASK \| SINGLE_TOP`). The pet stays out |
| **Put *pet* away / Bring *pet* back** (app) | Toggles the `hidden` preference: removes or restores the pet's windows; no scans or animation while put away. Disabled while the service is off |
| **Stop service** (app) | Calls `AccessibilityService.disableSelf()` on the running service: the service turns off, as if toggled off in Settings. Logged as "stopped from the app". To restart: Settings → Accessibility → ProwlCat |
| Opening the app | No longer brings a put-away pet back automatically (0.2.0 behaviour); the toggle button does that |
| Service (re)connects | Still clears `hidden`, so turning the service on always shows the pet |

The app reaches the running service through a static reference (`CatService.running`); they share a process.
Starting an activity from the service relies on Android's exemption from background-activity-start limits
for services bound by the system, which includes accessibility services. That's my reading of the platform
rules; it hasn't been verified on the test device yet.

## 9. Change in 0.2.2 (versionCode 9, tag `v0.2.2`): no ghost frames when windows move
**Problem:** brief flashes of the pet behind where it was while it moved. **Cause** (deduced from the design;
not reproduced on a device): a window's new position is applied by the window manager separately from the
app's next frame, so for a frame the content drawn for the new position could show at the old one. This
happened every time the pet window recentred (0.1 §9 listed it as a "one-frame jump").

**Fix:** each sprite window (pet and prop) is now two overlay panes, and a pane with the sprite in it is never moved:

1. When the sprite gets within **1.3 ×** the margins of the active pane's edge, the *empty* spare pane is
   moved to the sprite's position plus a lead of velocity × 0.15 s, capped at 60% of the margins.
2. The spare becomes active once its on-screen location has changed (and ≥ 16 ms have passed), or after
   120 ms at most.
3. The old pane keeps its last frame for one more frame, then is cleared.

The panes differ in height by 1 px so origin calibration (0.1 §4.3) can tell them apart. It only uses a pane
that hasn't moved for 500 ms.

**Measured** (Robolectric, 30 min per species, 120 Hz): average handoff 18–23 ms; the pet was never within
half a margin of a pane edge (0.000% of frames); frame rates and window-move rates unchanged from §5.1.
**Cost:** one extra, empty overlay window per sprite (it isn't redrawn except when it's cleared).

## 10. Change in 0.2.3 (versionCode 10, tag `v0.2.3`): spawn in the middle; stay fully on screen
- **Spawn:** the pet appears at the centre of the screen and drops to the nearest ledge below the middle. This applies
  when the service starts, on "Bring back", and when the character changes. (0.1: top centre.)
- **Fully visible when settled:** each species has a measured `topExtentDp` / `sideExtentDp`: how far its ground poses
  draw above the feet and sideways, *including* floating effects. Ledges with `y < topExtent + 2 dp` are dropped from
  the ledge map, so the pet can't stand, land or be carried there; jumps and flights may still arc above the top.
  The screen-side clamp for the pet's centre (walk/run targets, flight targets, position) uses
  `max(halfWidth, sideExtent)` instead of `halfWidth`.

| dp | Cat | Dog | Otter | Owl | Parrot |
|---|---|---|---|---|---|
| Top extent (largest contributor) | 55 (biscuit hearts) | 45 (scratching paw) | 56 (juggled pebble) | 54 ("hoo") | 56 (dance notes) |
| Side extent | 35 (running tail) | 39 (play bow) | 47 (slide speed lines) | 34 (crouch wings) | 22 (dance sway) |

Exception: the parrot's speech bubble (about 53 dp sideways) isn't counted, so it can be cut off at a screen edge.

`ExtentMeasureTest` renders every ground pose of every species over 3 s and fails if any drawing exceeds these
values. `PetBrainTest.spawnsInTheMiddleAndNeverSettlesTooHigh` checks the spawn landing and that, over 15 min,
no settled pet is too high or too close to the sides.

## 11. Change in 0.3.0 (versionCode 11, tag `v0.3.0`): efficiency audit
Measured with `AllocationTest` (JVM bytes allocated; Robolectric) and `EngineEfficiencyTest`.

| # | Where | Issue | Change |
|---|---|---|---|
| 1 | `PetBrain`, every frame while the pet or a prop falls | `filter{}.minByOrNull{}` built a list per frame | Allocation-free loops (`nearestLedge`, `firstLedgeCrossed`) |
| 2 | Painters, every draw | `floatArrayOf(...)` / list-iterator loops | Index loops and static arrays |
| 3 | `LedgeScanner`, every element | Clipping against higher windows built several small lists per element, even with nothing above | Fast path when no higher window overlaps the edge's row |
| 4 | `SpriteWindow` idle pane | Empty spare window still composited | Idle pane gets window alpha 0, so the compositor can skip it (my understanding of SurfaceFlinger; not measured). It's made opaque, while still empty, when it's moved for the next handoff |
| 5 | Scan | Debug readout text built every scan | Only built while "Show detected ledges" is on |

| Bytes allocated | Cat | Dog | Otter | Owl | Parrot |
|---|---|---|---|---|---|
| Brain per frame, before → after | 6.6 → 4.5 | 5.3 → 1.2 | 1.0 → 0.9 | 1.1 → 1.0 | 1.9 → 1.2 |
| Painter per draw, before → after | 7 → 7 | 4 → 4 | 29 → 5 | 120 → 10 | 418 → 400* |

\* The parrot's figure in the mixed test comes from the test switching text effects every draw, which thrashes
Robolectric's small text-layout cache. Measured pose by pose (as the app draws), every parrot pose allocates 0–9 B/draw.

Frame rates and window-move rates are unchanged. Brain and painters now take an optional seeded `Random`
(for reproducible tests and the README animations).

## 12. Change in 0.4.0 (versionCode 12, tag `v0.4.0`): cat pounces, dog chases a ball
New generic poses: `STALK`, `PIN` (cat), `CHASE`, `CARRY` (dog), all grounded. New prop kind `PROP_MOUSE` (toy mouse),
new prop states `ROLLING` and `HELD`, and new `Species` fields `pounces` / `wPounce`, `chasesBall` / `wChase`
(cat `wPounce` = .08, dog `wChase` = .09; 0 for the others).

### 12.1 Cat: stalk and pounce
1. Needs ≥ 110 dp of usable ledge on one side (it picks the roomier side). A toy mouse appears 110–170 dp away, facing the cat.
2. **STALK** towards it at 22 dp/s, stopping 55–75 dp short.
3. **Crouch** (butt wiggle) for 0.8–1.2 s, then a low, quick leap: arc height 16 dp, 0.34 s. It lands 0.8 × paw reach
   behind the mouse, so the front paws come down on it.
4. **PIN** for 0.9 s (front paws stretched over the mouse, tail flicking, ^ ^ eyes). The mouse then fades out over
   1 s and the cat sits for 2–3.5 s.

### 12.2 Dog: chase a ball
1. Needs ≥ 120 dp to the end of the ledge on one side. The ball starts at the dog's nose, rolling away at 260–340 dp/s.
2. **Rolling ball:** friction 80 dp/s², spins to match its speed, bounces off the screen sides (× 0.5). Off a ledge
   end it falls with the usual gravity; it bounces once if the impact is above 350 dp/s, then keeps rolling at
   80% of its speed on the ledge it lands on. It stops below 6 dp/s.
3. **CHASE** (60 fps) at the dog's run speed (240 dp/s). It grabs the ball once within paw reach + 6 dp *and* the
   ball has slowed below 35% of the run speed; until then it runs alongside. Then **CARRY**: sitting with the ball in
   its mouth for 2–3.5 s, after which it drops the ball in front (where it fades) and sits.
4. **If the ball goes over the edge:** the dog runs to the edge and watches it fall. When the ball is on a ledge 12 dp
   to the jump-down limit (500 dp) below and within horizontal reach, the dog jumps down near it and carries on chasing.
   Otherwise it gives up (sits; the ball fades). The chase also gives up after 20 s.
5. A held ball is drawn by the dog painter (`drawBallLocal`), not in the prop window. If the dog leaves `CARRY` any
   other way (its ledge vanishes), the ball is dropped and falls.

Tap during either: abandoned (the prop is removed unless it's mid-fall). Landing callbacks (`onLand`) are cleared
whenever a jump lands nowhere or the pet starts falling.

**Tests:** `catPouncesAndPinsTheMouse` (paws within 8 dp of the mouse), `dogCatchesBallOnTheSameLedge`,
`dogFollowsBallDownToALowerLedge` (the ball goes over the edge; the dog catches it on the ledge below),
`dogGivesUpWhenTheBallFallsOutOfReach`, and the 30-minute roam test now requires STALK and PIN for the cat and
CHASE and CARRY for the dog (seeded). Measured: dog average fps ≈ 29–30 (was ≈ 24; chasing runs at 60 fps); the
other species are unchanged. README animations: the clip picker now tries 6 seeds × 5 min per pet and rewards a
landed pounce or a caught ball.

## 13. Change in 0.4.1 (versionCode 13, tag `v0.4.1`): "pet", not "cat"; version renumbering
- User-visible text: the accessibility service description ("Shows a pet that…") and the fine-tune slider label
  ("+ moves the pet down") no longer say "cat".
- Code: `CatService` → `PetService`, `res/xml/cat_service.xml` → `pet_service.xml`, `catWin`/`catMoves` →
  `petWin`/`petMoves`, `showCat`/`hideCat` → `showPet`/`hidePet`, plus comments in shared code. Cat-specific code
  (`CatPainter`, the pounce) still says "cat".
- **Upgrade note:** Android records an enabled accessibility service by its class name, so after updating from
  an earlier build the service shows as off and must be switched on once. "Allow restricted settings" is per app
  and doesn't need repeating.
- Versions renumbered to 0.x milestones (see [CHANGELOG](../CHANGELOG.md)). `versionCode` keeps increasing (13)
  so updates still install over earlier builds.

## 14. Change in 0.4.2 (versionCode 14): settings screen clear of the system bars
**Problem:** on an Android 15 phone the top of the settings screen (status line, first instruction line) was hidden
under the title bar. **Cause** (from the platform rules, not confirmed on the device): apps targeting API 35 are
edge-to-edge by default on Android 15, so content is drawn behind the system bars and the app must keep clear
of them itself ([behaviour change](https://developer.android.com/about/versions/15/behavior-changes-15#edge-to-edge)).

**Fix:** `MainActivity` uses `Theme.Material.Light.NoActionBar`, so there's no system title bar, and shows its own
"ProwlCat" title instead. It goes edge-to-edge on every Android version, with transparent bars and dark icons,
and pads itself by the reported system-bar and display-cutout insets. The scroll view starts below the status bar;
the content's end clears the navigation bar. Button labels keep normal case. `MainActivityInsetsTest` checks the
padding against simulated bars (96 px status, 48 px navigation) and that there's no system title bar.

## 15. Change in 0.5.0 (versionCode 15, tag `v0.5.0`): release signing
- Release APKs are signed with a private release key instead of the debug key. `app/build.gradle.kts` reads the
  keystore from a gitignored `keystore.properties` or from `PROWLCAT_*` environment variables; without them,
  release packaging stops with a message and debug builds are unaffected.
- `.github/workflows/release.yml` builds `assembleRelease` on a `v*` tag push, checks the tag matches
  `versionName`, prints the signing certificate, and attaches `ProwlCat-<version>.apk` to the tag's release. The
  keystore comes from repository secrets. See README, "Release signing".
- **Upgrade note:** Android only installs an update signed with the same key as the installed app, so 0.5.0 can't
  install over 0.4.2 or earlier (debug-signed). Uninstall once, install 0.5.0, then switch the accessibility service
  on again. Later releases install over 0.5.0 normally.
- No app code or behaviour changes.

## 16. Change in 0.6.0 (versionCode 16, tag `v0.6.0`): package name and store listing
- **Package:** `applicationId`, `namespace` and the Kotlin package are now `io.github.axis75.prowlcat` (was the
  placeholder `com.example.prowlcat`). F-Droid's inclusion policy requires a distinct application ID. Android
  treats a different application ID as a different app, so existing users uninstall the old one and re-enable the
  service. Settings aren't carried over.
- **Store listing:** `fastlane/metadata/android/en-US/`: `title.txt`, `short_description.txt` (≤ 80 characters),
  `full_description.txt` (F-Droid's HTML subset; includes why the accessibility service is needed),
  `changelogs/16.txt`, and `images/` (`icon.png` 512 × 512, `featureGraphic.png` 1024 × 500,
  `phoneScreenshots/1–5.png` 1080 × 1800). The images are rendered by `StoreListingRender` (`-PrenderStore`) from
  the app's drawing and behaviour code on `MockPhoneScene`, the mock screen now shared with the README
  animations. They're renders, not device screenshots.
- No behaviour changes.
