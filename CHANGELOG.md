# Changelog

ProwlCat uses `0.MINOR.PATCH` while it's pre-1.0. Builds before 0.4.1 carried different labels; the
"Old label" column maps them (the APK's internal `versionCode` has always increased, so every build
installs over the previous one).

| Version | Old label | versionCode | Commit | What changed |
|---|---|---|---|---|
| **0.6.0** | n/a | 16 | (this release) | Package name `io.github.axis75.prowlcat` (was `com.example.prowlcat`): installs as a new app, so uninstall the old one first and re-enable the service. App-store listing files (fastlane layout). No behaviour changes |
| 0.5.0 | n/a | 15 | `6dc852a` | First release-signed APK, built by GitHub Actions on a `v*` tag. Can't install over the debug-signed 0.4.2: uninstall once, then re-enable the service |
| 0.4.2 | n/a | 14 | `80fa288` | Settings screen no longer hidden under the title bar on Android 15 (edge-to-edge): own title, padded by the system bar sizes |
| 0.4.1 | n/a | 13 | `3bb5c7e` | "pet", not "cat", in settings and code; service renamed to `PetService` (re-enable it once after updating); versions renumbered |
| 0.4.0 | 2.5 | 12 | `99cfc24` | Cat stalks and pounces on a toy mouse; dog chases a ball and follows it down ledges |
| 0.3.0 | 2.4 | 11 | `4cf4d1e` | Efficiency audit (allocation-free hot paths, faster scans, transparent idle window); public README with animations; MIT licence |
| 0.2.3 | 2.3 | 10 | `e477cc0` | Spawns mid-screen; always settles fully visible (measured per-species extents) |
| 0.2.2 | 2.2 | 9 | `b8e1822` | Fix ghost flashes while moving (two-pane sprite windows) |
| 0.2.1 | 2.1 | 8 | `e338b82` | Long-press opens the app; put-away toggle and stop-service button |
| 0.2.0 | 2.0 | 7 | `7d5cbb0` | Five characters: cat, dog, otter, owl, parrot |
| 0.1.0 | 0.6 ("V1") | 6 | `3f6918b` | The cat: ledge detection, behaviour, knock-offs, tap/long-press, adaptive frame rate, background scans |

Earlier proof-of-concept builds (0.1–0.5) were never committed.

Specs: [0.1](docs/SPEC-0.1.md) (engine) · [0.2+](docs/SPEC-0.2.md) (characters and every later change, one section each).
