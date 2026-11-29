# ProwlCat

A pet (cat, dog, otter, owl or parrot) that wanders over other apps on Android, sitting on the top edges of
on-screen UI elements.

Specs: [V1](docs/SPEC-v1.md) (engine, behaviour, performance) · [V2](docs/SPEC-v2.md) (characters).
Pose sheets: `docs/previews/`.

## How it works
- `CatService` is an AccessibilityService. It adds a full-screen, non-touchable
  `TYPE_ACCESSIBILITY_OVERLAY` window, so it needs no "Display over other apps" permission.
- `LedgeScanner` walks every window's accessibility node tree (top-most window first) and takes the
  top edge of each visible node at least 40dp wide as a ledge. Parts hidden behind higher windows
  (e.g. the keyboard) are clipped off, and nearby edges are merged. The screen bottom is always a floor.
- Rescans happen on accessibility events (throttled to about 120 ms) plus every 1 s.
- `CatBrain` is a state machine: sit / walk / crouch→jump / fall / sleep. A rescan keeps a grounded cat
  on its ledge if the ledge moved less than 48dp, e.g. during slow scrolling; otherwise the cat falls.
- `CatView` draws the cat with Canvas shapes (no image assets). A checkbox in the app shows the
  detected ledges as magenta lines.

## Install
1. `adb install ProwlCat-debug.apk`, or copy it to the phone and open it.
2. Open ProwlCat → "Open accessibility settings" → ProwlCat → on.
3. Android 13+: sideloaded apps can't enable accessibility services until you go to
   App info → ⋮ → "Allow restricted settings".

## Build
`./gradlew assembleDebug` (JDK 17+, Android SDK platform 35). `./gradlew testDebugUnitTest` runs the
behaviour simulation tests.
