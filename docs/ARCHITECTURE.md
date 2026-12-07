# WanadoLabs architecture

The [README](../README.md) has the short version. This page covers the full tech stack, how the code is organised, the project layout, configuration, testing and troubleshooting.

- [Tech stack](#tech-stack)
- [Code share](#code-share)
- [How it is built](#how-it-is-built)
- [Project layout](#project-layout)
- [Configuration (`BuildKonfig`)](#configuration-buildkonfig)
- [Tests and CI](#tests-and-ci)
- [Troubleshooting](#troubleshooting)

## Tech stack

| Layer | Technology |
|---|---|
| **Language** | Kotlin 2.4.21 |
| **Targets** | Android (API 24+), iOS (`iosArm64`, `iosSimulatorArm64`), Web (`wasmJs`); 98.6% of the Kotlin lives in `commonMain` |
| **UI** | Compose Multiplatform 1.12.2 (custom workshop design system, Canvas bench rendering in millimetres) |
| **Navigation** | Navigation Compose 2.10.0 (`@Serializable` type-safe routes + browser URL history binding on web) |
| **Architecture** | MVVM (`androidx.lifecycle` ViewModel + `StateFlow`) + Repository interfaces |
| **DI** | Koin 4.2.2 (`dataModule`, `studioModule`, `viewModelModule`, `platformModule`) |
| **Networking** | Ktor 3.6.2 (shared `HttpClient` with OkHttp on Android, Darwin on iOS, Fetch on Web) |
| **Serialization & Storage** | kotlinx.serialization 1.13.0, multiplatform-settings 1.3.0 |
| **Backend** | Serverless Firebase Auth REST + Firestore REST + Hosting + `firebase/firestore.rules` |
| **AI** | WanadoLabs AI, a Cloudflare Worker (`ai-proxy/`) in front of Claude (labs) and Gemini (cover pictures) |
| **Build & Quality** | BuildKonfig 0.24.1, Spotless 8.12.0 + ktfmt 0.64, GitHub Actions |

## Code share

Measured on 7 Dec 2026 by counting lines in `.kt` files at the current commit:

| Source set | Kotlin lines |
|---|---:|
| `shared/src/commonMain` | 58,113 |
| `shared/src/wasmJsMain` | 338 |
| `shared/src/iosMain` | 233 |
| `shared/src/androidMain` | 191 |
| `androidApp/src` | 42 |
| `shared/src/skiaMain` (iOS and web) | 25 |
| `webApp/src` | 14 |

58,113 of 58,956 lines are in `commonMain`: **98.6%**. Tests are not counted. The iOS app adds 29 lines of Swift (`iosApp/`) that host the shared Compose view.

## How it is built

MVVM with a repository layer, plus two parts of its own: a lab engine with no UI code (`core/`), and one plug-in package per workshop (`fields/`).

```
shared/src/commonMain/kotlin/com/wanadolabs/
  App.kt          fonts, screen-size locals, and the splash screen fading into the NavHost
  di/             Koin: dataModule, studioModule, viewModelModule (viewModelOf), platformModule
                  (expect/actual), initKoin()
  navigation/     NavDestinations (@Serializable routes), AppNavHost, graphs/ per area, transitions
  data/
    model/        @Serializable content (manifest, catalog, part texts), Account, UserLab, LabProgress
    local/        PreferencesManager on multiplatform-settings
    remote/       the Ktor HttpClient, @Serializable DTOs (Firebase Auth, Firestore, error replies)
                  and PackSource: packs bundled with the app or downloaded from Firebase Hosting;
                  remote/firestore/ is the one Firestore REST client every repository uses
    identity/  progression/  challenge/  league/  community/  activity/  safety/  link/
                  the learning-together backend, one package per area; social/ runs the
                  follow-ups between areas (XP, streak days, activity entries)
    repository/   Content, Progress, Auth and UserLabs repositories: an interface and an Impl each
  core/           the lab engine: scene, conditions, lab runner, lab checker, simulator interface
  fields/         one package per workshop: electronics (breadboard, circuit solver) and
                  hardware (PC case, power and boot model), each with its renderer
  studio/         Lab Studio: the AI client and LabAuthor, which writes, checks and repairs labs
  ui/
    theme/  components/  mascot/
    bench/        the bench canvas: BenchView, Tray, PartsRack, PartViews, BenchInteraction, Camera
    screens/      one folder per feature: Screen + ViewModel + UiState
                  splash, home, pathway, lab (+ components/), studio, account, settings,
                  library, challenges, leagues, community, activity, moderation
shared/src/androidMain/  iosMain/  wasmJsMain/   platform pieces: settings store, pack files, picture
                                                 picker, sound, system bars, browser history
shared/src/skiaMain/                             code shared by iOS and the web, which both draw
                                                 with Skia (shrinking a picture, clipboard text)
androidApp/  iosApp/  webApp/                    thin entry points: initKoin(), then App()
```

How the layers talk:

```
Screen --events--> ViewModel --> Repository (interface) --> local / remote
   ^                   |
   +---- StateFlow ----+         LabViewModel --> LabSession --> core/LabRunner --> fields/<workshop>
```

- **Screens** draw their state and pass on what the learner does. They never reach the data layer.
- **ViewModels** (lifecycle `ViewModel`, provided by Koin) expose a `StateFlow` of one `…UiState` and turn events into repository or engine calls. `LabViewModel` loads a lab (`Loading`, `Failed`, `Ready`) and owns a `LabSession`, the live state of one run on the bench.
- **Repositories** are the only way to reach data, behind interfaces, so tests use in-memory fakes. Calls that go over the network return a `Result` instead of throwing.
- **`core` knows nothing about electricity or PCs.** `fields/` plug a workshop into it, so adding a new subject means adding a new package with no change to the engine.
- **Navigation Compose** uses type-safe `@Serializable` routes. On the web the `NavController` is bound to the browser, so the address bar shows clean paths (`/lab/electronics-p1-05`, `/workshop/electronics`), back/forward buttons work, and a link or reload opens the same page.
- **kotlinx.serialization** decodes the pack manifest, catalog, and part descriptions into data classes. Lab files are read as JSON trees because their parts and steps are open-ended.
- **UI & Drawing:** Compose Multiplatform renders every screen and every bench, drawn in millimetres on a `Canvas` so layouts and touch targets behave identically across platforms.
- **Networking:** One Ktor `HttpClient` with JSON content negotiation shared through Koin. Each platform adds only its engine dependency (`OkHttp` on Android, `Darwin` on iOS, browser `fetch` on Web).
- **Platform code** uses `expect`/`actual` for the little that differs: settings store, pack cache, photo picker (`PHPicker` on iOS, system picker on Android, file input on Web), continuity beep, system bar icons, back gesture, and browser address bar.
- **Content pipeline:** Labs are JSON in versioned packs generated by Python scripts in `tools/`. To modify a lab, edit `tools/make_labs.py` or `tools/make_hardware_labs.py` and run:

  ```bash
  python3 tools/make_labs.py && python3 tools/make_hardware_labs.py && python3 tools/build_packs.py
  ```

  then run `./gradlew :shared:testAndroidHostTest`. Never edit pack JSON by hand; the next rebuild overwrites it. The generators handle:
  - Guide reactions (`REACTIONS` in `make_labs.py` and `make_hardware_labs.py`).
  - Smart hints with `hintsDone` (`labkit.hinted(...)`) that skip hints whose condition already holds on the bench.
  - Circuit reference cards with `"names": false` when identifying symbols is the question.
  - Layout validation (`tools/layout_check.py`) so `build_packs.py` refuses labs that plug a part into a hole hidden under another part's body (such as a trimmer).
- **Lab Studio authoring loop:** Sends the learner's prompt together with the workshop's parts, sockets, simulator facts, and bundled example labs to Claude through WanadoLabs AI, a Cloudflare Worker (`ai-proxy/`) that adds the Anthropic key, accepts only its listed models and only requests from the WanadoLabs website and apps, and rate-limits each visitor (best effort); the spend limits on the keys are the real cap on cost. Cover pictures go through the same Worker to Gemini. The response is validated by the same checker the bundled labs use and replayed on the simulator; problems are sent back to the AI to repair, with up to three tries in all (`LabAuthor.MAX_ATTEMPTS`).
- **Serverless Firebase backend:** Calls Firebase Authentication and Firestore REST endpoints via Ktor, requiring no platform Firebase SDKs. Because the project runs on Firebase's free Spark plan, `firebase/firestore.rules` is the whole backend: it checks every write, from XP ledger entries to invitation limits, and `RulesMirrorTest` keeps rule constants equal to Kotlin constants. Collections, rules, indexes and progression numbers are documented in [SOCIAL_BACKEND.md](SOCIAL_BACKEND.md).

## Project layout

| Path | What it is |
|---|---|
| `shared` | The app: lab engine (`core/`), workshops (`fields/`), data & social layers (`data/`), Lab Studio (`studio/`), and Compose UI (`ui/`). |
| `androidApp` | Android entry point (`MainActivity`). |
| `iosApp` | Xcode project for iOS (`iOSApp.swift`, `ContentView.swift`). |
| `webApp` | WebAssembly entry point for the browser (`webApp/src/webMain/.../main.kt`). |
| `firebase` | Hosting for the web app and content packs, Firestore security rules, indexes, and emulator rules tests. |
| `ai-proxy` | WanadoLabs AI: the Cloudflare Worker that keeps the Claude and Gemini keys off the app. |
| `docs` | This page, [FEATURES.md](FEATURES.md), the learning-together backend design ([SOCIAL_BACKEND.md](SOCIAL_BACKEND.md)) and the safety update ([SAFETY_UPDATE.md](SAFETY_UPDATE.md)). |
| `tools` | Python scripts that generate labs and build packs (`labkit.py`, `safety_curriculum.py`, `layout_check.py`), draw artwork with Pillow (`make_hardware_cover.py` using `art_kit.py`), and deploy the site (`deploy_site.sh`). |

## Configuration (`BuildKonfig`)

Every target comes preconfigured, so **Web**, **Android**, and **iOS** build and run with no `local.properties` and no key. The app reads its public endpoints from `BuildKonfig`, generated at build time by the [BuildKonfig](https://github.com/yshrsmz/BuildKonfig) plugin in `shared/build.gradle.kts`. Defaults point to WanadoLabs' live project so a fresh clone runs immediately; you can override any key in a root `local.properties` file:

| Key in `local.properties` | What it does |
|---|---|
| `PACKS_BASE_URL` | Where content packs are downloaded from. Blank uses only the packs bundled inside the app. |
| `FIREBASE_API_KEY` | The Firebase project's web API key (Firebase console → Project settings → Your apps). |
| `FIREBASE_PROJECT_ID` | The Firebase project holding accounts, challenges, leagues, and saved labs. |
| `AI_PROXY_URL` | The WanadoLabs AI Worker (`ai-proxy/`) Lab Studio writes labs through. Blank turns writing with AI off. |

Leave either Firebase value blank to disable accounts and *My labs* cleanly. None of these values are secrets: `firebase/firestore.rules` enforces all read/write authorization.

## Tests and CI

| What | Command |
|---|---|
| **Kotlin tests** | `./gradlew :shared:testAndroidHostTest` |
| **Code style** | `./gradlew spotlessCheck` (ktfmt `kotlinlangStyle`, plus `.editorconfig`) |
| **Firestore rules tests** | Needs Node.js with npm and the Firebase CLI (`firebase` on `PATH`). Run `cd firebase/test && npm install`, then `./run.sh` (runs the Firestore security rules suite in a throwaway Firestore emulator). |

The Kotlin test suite (more than 440 `@Test` functions in `commonTest` and `androidHostTest`) validates every lab file, replays every lab's solution (including variants) through the lab engine, and verifies the pack manifest SHA-256 checksums, catalog, network DTOs, Koin modules, Lab Studio checker/example, and `RulesMirrorTest` parity with `firebase/firestore.rules`.

GitHub Actions (`.github/workflows/build.yml`) runs on every push to `main` and on pull requests: Spotless, the tests, the Android debug APK, a compile of the iOS simulator Kotlin target (`:shared:compileKotlinIosSimulatorArm64`, not the Xcode app), and the web bundle.

## Troubleshooting

- **Xcode first build seems slow:** Xcode runs `./gradlew :shared:embedAndSignAppleFrameworkForXcode` on the first build to compile the Kotlin/Native framework (`Shared`). Subsequent incremental builds are much faster.
- **iOS personal Apple ID signing error:** When running on a physical device with a free personal team, update `TEAM_ID` in `iosApp/Configuration/Config.xcconfig` and remove the Associated Domains entitlement (`iosApp/iosApp/iosApp.entitlements`). Simulators run without signing changes.
- **WebAssembly app fails to load in an older browser:** Ensure you are using a current browser with WasmGC enabled (Safari 18.2+ on iOS/macOS, or up-to-date Chrome, Edge, or Firefox).
- **The website shows a note instead of the app:** The browser has WebGL 2 or WebAssembly turned off, which the bench needs. This happens in Chrome on Android emulators; use the APK there, or a real phone's browser.
- **Firestore rules test script fails to start:** `firebase/test/run.sh` requires the Firebase CLI (`firebase` on `PATH`) and `npm install` inside `firebase/test/`.
