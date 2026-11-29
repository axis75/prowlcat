# ProwlCat

A little pet that lives on your Android phone. It wanders over whatever app you're using, sits on the
top edges of buttons, cards and toolbars, jumps between them, naps, and occasionally knocks things off.

<p align="center"><img src="docs/media/lineup.gif" alt="The five pets: cat, dog, otter, owl and parrot, each doing its special animations" width="808"></p>

Pick a cat, a dog, an otter, an owl or a parrot. Each has its own way of moving and its own party pieces.

> The animations on this page are rendered from the app's own drawing and behaviour code on a mock phone
> screen (see [Regenerating the animations](#regenerating-the-animations)). They aren't screen recordings.

## The pets

<table>
<tr>
<td align="center" width="33%"><img src="docs/media/cat.gif" alt="Cat on a mock app screen" width="240"><br><b>Cat</b></td>
<td align="center" width="33%"><img src="docs/media/dog.gif" alt="Dog on a mock app screen" width="240"><br><b>Dog</b></td>
<td align="center" width="33%"><img src="docs/media/otter.gif" alt="Otter on a mock app screen" width="240"><br><b>Otter</b></td>
</tr>
<tr>
<td align="center"><img src="docs/media/owl.gif" alt="Owl on a mock app screen" width="240"><br><b>Owl</b></td>
<td align="center"><img src="docs/media/parrot.gif" alt="Parrot on a mock app screen" width="240"><br><b>Parrot</b></td>
<td></td>
</tr>
</table>

| | Gets around by | Party pieces | Knocks off |
|---|---|---|---|
| **Cat** | Walking, zoomies, jumping | Stalking and pouncing on a toy mouse, making biscuits, batting at the air | Mugs, pot plants, yarn |
| **Dog** | Trotting, galloping (ears flying), jumping | Chasing a ball (and jumping down after it if it rolls off a ledge), wag and pant, digging, scratching an ear, play-bow ("woof!") | Balls, bones |
| **Otter** | Waddling, belly-sliding, jumping | Juggling a pebble, grooming, cracking a shell on its tummy; sleeps on its back | n/a |
| **Owl** | Hopping and flying; flutters down instead of falling | Hooting, big quizzical head tilts, wing stretches | n/a |
| **Parrot** | Side-stepping and flying | Dancing, talking in speech bubbles, hanging upside down, preening | Crackers, mugs |

Every pose is on the pose sheets in [`docs/previews/`](docs/previews).

## Using it

- **Tap** your pet to make it walk, run or jump (birds fly), about ⅓ each.
- **Long-press** it to open the ProwlCat screen. From there you can:
  - choose a character;
  - put the pet away or bring it back;
  - stop the service.
- When it starts, the pet appears in the middle of the screen and drops onto the nearest ledge. When it settles it's
  always fully on screen; it only goes off the top briefly during jumps and flights.
- If a ledge disappears from under it (you scrolled, or switched app), it falls (or flutters) to the next one down.

## Install

ProwlCat isn't on Google Play (see [Privacy and permissions](#privacy-and-permissions) for why), so you build
or sideload it:

1. Build the APK (see [Building](#building)), or download one from this repo's Releases if one is published there.
2. Install it: `adb install ProwlCat-<version>.apk` (or `app-debug.apk` if you built it yourself), or copy it to the phone and open it.
   - Play Protect may warn about, or block, an app from an unknown developer. If there's no "install anyway"
     option, pause scanning (*Play Store → profile → Play Protect → ⚙*), install, then turn it back on.
   - **"App blocked to protect your device… can request access to sensitive data"** with only an OK button is
     Play Protect's *enhanced fraud protection*. In the countries where Google has enabled it, it blocks apps
     that use an accessibility service when they're installed from a browser, messaging app or file manager.
     ProwlCat needs an accessibility service, so it always triggers this check. Pause Play Protect scanning as
     above, or install over USB with `adb install`, which this check doesn't cover.
   - Samsung phones with **Auto Blocker** on (One UI 6+) block sideloading until you turn it off in
     *Settings → Security and privacy*.
3. Open ProwlCat → **Open accessibility settings** → ProwlCat → turn it on.
   - Android 13+: the toggle is greyed out for sideloaded apps until you go to *App info → ⋮ →
     Allow restricted settings*. The app has a button for App info.
4. If the pet keeps disappearing after a while, set *App info → Battery* to **Unrestricted**. Some phone makers'
   battery savers stop background services.

Requires Android 8.0 (API 26) or newer.

**Upgrading from 0.5.0 or earlier:** 0.6.0 changed the app's package name to `io.github.axis75.prowlcat`, so it
installs as a separate app. Uninstall the old ProwlCat first, then turn the new one on in Accessibility settings.

### With automatic updates: Obtainium
[Obtainium](https://github.com/ImranR98/Obtainium) installs and updates apps straight from their GitHub releases.
Install Obtainium, tap *Add app*, enter `https://github.com/axis75/prowlcat`, and install. It then offers each new
release as an update. Whether installs through Obtainium avoid the fraud-protection block above isn't confirmed by
Google, so if you still see it, use one of the workarounds above.

## Privacy and permissions

- **No internet access.** The app declares no permissions at all, so it can't send anything anywhere.
- It runs as an **accessibility service**, because that's the only way an app can see where things are on screen
  and draw over other apps without extra permissions. From each on-screen element it reads only the **position
  and size** (and whether it's visible), to find ledges. It never reads text or content, and it stores nothing
  about what's on screen.
- The only things it saves are its settings and a short local diagnostic log (service started / stopped / crashed),
  which you can see on the app screen.
- Google Play only allows accessibility services that help people with disabilities, or that disclose and justify
  other uses. A desktop pet doesn't qualify, which is why this is a sideload project.

## How it works

```
PetService (AccessibilityService)
 ├─ LedgeScanner  - accessibility tree → "ledges" (top edges of visible elements)  [background thread]
 └─ PetEngine     - frame loop + overlay windows                                   [main thread]
     ├─ PetBrain  - behaviour state machine + physics, driven by a Species profile
     └─ PetPainter - Canvas drawing (no image assets); one subclass per species
```

- **Ledges:** each scan walks every window's accessibility tree from the top-most window down. The top edge of each
  visible element at least 40 dp wide becomes a ledge. Parts hidden behind higher windows (like the keyboard) are
  clipped off, and the screen bottom is always a floor. Scans run after the screen has been quiet for 300 ms, at
  most 1 s apart while it keeps changing, and never while the screen is off.
- **Drawing:** the pet is drawn in small overlay windows that follow it around. They're accessibility overlays, so
  no "Display over other apps" permission is needed. Each sprite has two windows, and the one showing the pet is
  never moved: the empty spare moves ahead and takes over, which avoids ghost frames.
- **Frame rate** adapts to what the pet is doing: 60 fps for jumps, flights and running, 30 for other movement, and
  12 for sitting or sleeping, which is most of the time.
- **Behaviour** is a weighted random state machine. Each species is a data profile (speeds, jump reach, behaviour
  weights, special animations), so adding a character is mostly drawing work.

Full details, with every tuning number: [0.1 spec](docs/SPEC-0.1.md) (engine, ledges, behaviour, performance) and
[0.2+ spec](docs/SPEC-0.2.md) (characters and later changes). Version history: [CHANGELOG](CHANGELOG.md).

### Performance
Measured in simulation (Robolectric, 30 minutes per character, 120 Hz display), not on a device:

| | Cat | Dog | Otter | Owl | Parrot |
|---|---|---|---|---|---|
| Average frames per second | ≈ 24 | ≈ 24 | ≈ 21 | ≈ 26 | ≈ 31 |
| Pet window moves per minute | ≈ 22 | ≈ 16 | ≈ 11 | ≈ 20 | ≈ 21 |

Per frame, the brain allocates ≈ 1–5 bytes on average, and drawing a pet ≈ 0–10 bytes. On a phone, the debug
overlay (app screen → *Show detected ledges*) shows live scan time, elements visited and frame rate.

## Building

Requirements: JDK 17+ and the Android SDK with platform 35 (set `sdk.dir` in `local.properties`, or `ANDROID_HOME`).

```sh
./gradlew assembleDebug          # → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # behaviour, rendering and performance tests (Robolectric)
```

The tests cover, for every species:
- staying on ledges and visiting all of them;
- using every special animation;
- the tap split;
- falling when a ledge vanishes;
- never getting stuck off-screen;
- spawning mid-screen and settling fully visible;
- drawing extents;
- frame rate;
- allocations per frame.

`PetRenderPreview` writes the pose sheets to `app/build/previews/`.

### Release signing

Release APKs are built and signed by GitHub Actions ([`.github/workflows/release.yml`](.github/workflows/release.yml))
with a private keystore that is never committed (`keystore.properties`, `*.jks` and `*.keystore` are in
`.gitignore`). Create the keystore once, keep it backed up, and reuse it for every release: Android only installs
an update over an existing install if both are signed with the same key.

```sh
keytool -genkeypair -v -keystore prowlcat-release.jks -alias prowlcat -keyalg RSA -keysize 4096 -validity 10000
```

Add these repository secrets (*Settings → Secrets and variables → Actions*):

| Secret | Value |
|---|---|
| `PROWLCAT_KEYSTORE_BASE64` | the `.jks` file, base64-encoded |
| `PROWLCAT_KEYSTORE_PASSWORD` | keystore password |
| `PROWLCAT_KEY_ALIAS` | `prowlcat` |
| `PROWLCAT_KEY_PASSWORD` | key password (the same as the keystore password for PKCS12 keystores, the JDK 9+ default) |

To release, bump `versionName`/`versionCode`, then push a matching tag:

```sh
git tag v0.4.3 && git push origin v0.4.3
```

The workflow checks the tag matches `versionName`, builds `assembleRelease`, and attaches `ProwlCat-<version>.apk`
to the GitHub release for that tag (creating it from `docs/releases/<version>.md` if it doesn't exist yet). It can
also be run by hand from the Actions tab.

To build a signed release locally instead (needs the Android SDK), create `keystore.properties` in the repo root,
or set the `PROWLCAT_KEYSTORE_FILE`, `PROWLCAT_KEYSTORE_PASSWORD`, `PROWLCAT_KEY_ALIAS` and `PROWLCAT_KEY_PASSWORD`
environment variables (values in the file win). `storeFile` is resolved relative to the repo root.

```properties
storeFile=prowlcat-release.jks
storePassword=...
keyAlias=prowlcat
keyPassword=...
```

```sh
./gradlew assembleRelease        # → app/build/outputs/apk/release/app-release.apk
```

Without signing configured, debug builds work as normal and release packaging stops with a message saying
what's missing.

Releases up to and including 0.4.2 were debug-signed. A release-signed build can't install over one of those,
so uninstall the old app once first (then re-enable the accessibility service). The same applies to 0.6.0, which
changed the package name from `com.example.prowlcat` to `io.github.axis75.prowlcat`.

### Store listing (F-Droid / IzzyOnDroid)
App-store listing text and images are in [`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US)
(the layout F-Droid and IzzyOnDroid read): title, short and full description, a changelog per `versionCode`, icon,
feature graphic and five phone screenshots. The images are rendered from the app's own drawing and behaviour code
on a mock screen:
```sh
./gradlew testDebugUnitTest --tests '*StoreListingRender*' -PrenderStore
```
Add `changelogs/<versionCode>.txt` (500 characters max) for each release.

### Regenerating the animations
```sh
./gradlew testDebugUnitTest --tests '*ReadmeGifRender*' -PrenderGifs   # frames → app/build/readme-frames/
python3 tools/make_gifs.py                                             # → docs/media/*.gif (needs Pillow)
```
The scenes use seeded randomness. For each pet, the renderer simulates 2 minutes and keeps the liveliest
10 seconds.

## Project layout

| Path | What |
|---|---|
| `app/src/main/java/io/github/axis75/prowlcat/` | `PetService`, `LedgeScanner`, `PetEngine`, `Overlay` (windows), `PetBrain`, `Species`, `PetPainter` + one painter per species, `MainActivity`, `CrashLog` |
| `app/src/test/java/io/github/axis75/prowlcat/` | Tests, pose-sheet and README renderers |
| `docs/` | Specs, pose sheets, README animations, release notes |
| `fastlane/metadata/android/en-US/` | App-store listing text and images |
| `tools/make_gifs.py` | Builds the README GIFs from rendered frames |

## Known limitations

- Apps that don't expose an accessibility tree (many games, some Flutter / Unity apps) give no ledges, only the floor.
- In lists, every row's top edge is a ledge, so the pet sits *between* rows.
- Fast scrolling knocks the pet off its ledge (it falls to the next one). That's on purpose.
- One pet at a time.
- The parrot's speech bubble can be cut off at the screen edge.
- Battery use hasn't been measured on a device. Figures above are from simulation.

## Licence

[MIT](LICENSE)
