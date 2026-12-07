# WanadoLabs

<div align="center">
  <img src="assets/icon/app_icon_v2.png" alt="WanadoLabs — Puff-Puff, your lab guide" width="128" />
  <br />
  <br />

  [![Kotlin Multiplatform](https://img.shields.io/badge/Kotlin-2.4%20Multiplatform-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/docs/multiplatform.html)
  [![Compose Multiplatform](https://img.shields.io/badge/Compose%20Multiplatform-1.12-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://www.jetbrains.com/compose-multiplatform/)
  ![Android](https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white)
  ![iOS](https://img.shields.io/badge/iOS-000000?style=for-the-badge&logo=apple&logoColor=white)
  ![WebAssembly](https://img.shields.io/badge/Web-Wasm-654FF0?style=for-the-badge&logo=webassembly&logoColor=white)
  [![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg?style=for-the-badge)](LICENSE)

  <h3>A pocket workshop for learning electronics and PC building by doing</h3>
  <p>Over 95% shared Kotlin code across Android, iOS, and Web (WebAssembly)</p>

  <p>
    <a href="https://wanadolabs.web.app"><strong>Live Web App</strong></a> ·
    <a href="https://github.com/alajemba-vik/WanadoLabs/releases/latest"><strong>Android APK</strong></a> ·
    <a href="https://testflight.apple.com/join/e1KMNVKs"><strong>iOS TestFlight</strong></a> ·
    <a href="ESSAY.md"><strong>Contest Essay</strong></a> ·
    <a href="#judges-walkthrough"><strong>Judge's Walkthrough</strong></a>
  </p>
</div>

---

WanadoLabs is a pocket workshop for learning electronics and PC building by doing. You pick up real parts, plug them into a breadboard or a motherboard, and see what happens: an LED lights, a fuse blows, a PC boots or stops on its debug lights. **Puff-Puff, your lab guide**, explains each step and what went wrong when something burns out. Nothing to buy and nothing to break.

One Kotlin Multiplatform codebase (Kotlin 2.4, Compose Multiplatform 1.12) runs on **Android**, **iOS**, and the **web** (WebAssembly). More than **95% of the code is shared** in `commonMain`: the circuit simulator, the PC boot and thermal model, the lab engine, every screen, and every drawing on the bench.

> [!NOTE]
> **Setup for judges:** Every target comes preconfigured (`BuildKonfig` defaults in `shared/build.gradle.kts`), so **Web**, **Android**, and **iOS** build and run with no `local.properties`. Nothing needs a key: every bundled lab, accounts, challenges, leagues and the Library, and writing a new lab in **Lab Studio**, which uses **WanadoLabs AI**: Claude, free with a daily limit, through a small Cloudflare Worker that keeps the Anthropic key off the app and out of the repository (source in `ai-proxy/`). **See an example** replays a recorded authoring session.

## Table of Contents

- [Origin Story](#origin-story)
- [Workshop Artwork](#workshop-artwork)
- [What's Inside](#whats-inside)
- [Try It Without Building](#try-it-without-building)
- [Build & Run](#build--run)
- [Judge's Walkthrough](#judges-walkthrough)
- [Key Features & How to Try Them](#key-features--how-to-try-them)
- [Tech Stack & Architecture](#tech-stack--architecture)
- [Project Layout](#project-layout)
- [What's Next](#whats-next)
- [Licence](#licence)

---

## Origin Story

The idea came from **Teen2Tech** in Ghana, a STEM initiative for children, co-founded by the author, that has run free AI, robotics, and coding workshops for more than 150 students. We never had enough electronics kits for every student. WanadoLabs lets them do real labs on the phones they already own, with skills that carry over to real hardware. Read the full story in [ESSAY.md](ESSAY.md).

## Workshop Artwork

| Electronics Bench | Electronics Workshop | PC Hardware Workshop | Puff-Puff, Your Lab Guide |
|:---:|:---:|:---:|:---:|
| <img src="shared/src/commonMain/composeResources/files/illustrations/electronics-hero/scene.webp" width="190" alt="Electronics workshop hero illustration" /> | <img src="assets/covers/electronics.png" width="190" alt="Electronics workshop cover" /> | <img src="assets/covers/hardware.png" width="190" alt="PC Hardware workshop cover" /> | <img src="shared/src/commonMain/composeResources/files/illustrations/puff-poses.png" width="190" alt="Puff-Puff lab guide expressions" /> |

---

## What's Inside

- **Safety first, without a lecture.** Each workshop has a 2-minute **Chapter 0** safety lab (*Before you build*), suggested on Home before your first lab in that workshop but never forced. The bench itself behaves safely: in Electronics you lift the battery snap connector before changing the circuit, and in PC Hardware you shut down and unplug before touching a part. A refused change explains why and offers the safety lab. Chapter 0 adds no stars and never appears in challenges.
- **36 scored hands-on labs across two workshops (38 labs including Chapter 0):**
  - *Electronics* (20 scored labs across 4 chapters + Chapter 0):
    1. *Light an LED* — power the breadboard, trace connected holes, orient an LED, choose a resistor, add a switch, and build freehand.
    2. *Read and control* — read resistor colour bands, wire a push button, dim with a trimmer potentiometer, and compare series vs. parallel LEDs.
    3. *Measure and fix* — measure voltage, current (including moving the red lead between sockets), and continuity with a multimeter, and diagnose faults.
    4. *Mix colours* — read circuit diagrams and mix colours with an RGB LED.
  - *PC Hardware* (16 scored labs across 4 chapters + Chapter 0):
    1. *The brain and memory* — identify parts, seat the CPU, apply thermal paste and cooling, and install dual-channel memory in pairs.
    2. *Power and first boot* — fit and wire the PSU, install M.2 storage with its screw, and read motherboard debug lights (`CPU`, `DRAM`, `VGA`, `BOOT`).
    3. *The graphics card* — seat, power, and connect a GPU, size the power supply, and run a benchmark.
    4. *Build your own PC* — assemble a full PC from scratch, diagnose a mystery no-boot, and upgrade the GPU.
- **Real simulators, not a slideshow.** Circuits are solved live by a DC nodal solver (`CircuitSolver`), so a missing resistor really burns the LED, a reversed LED stays dark, and the multimeter shows what the circuit is actually doing (including blowing its fuse if mis-wired on current). In PC Hardware, `PcSim` walks the motherboard POST order, models CPU temperatures without paste/fan/cooler, checks PSU load (tripping after overload), and computes frame rates.
- **A workbench that behaves like one.** Parts can rest anywhere on the mat. The multimeter has a working dial (`OFF`, `V` on its 20 V range, `mA`, `CONT`, and a `2V` range), sockets for the red lead (`VΩ`, `mA`, `10A`, with the black lead in `COM`), movable probes, and a continuity beep. At the end of a lab, parts go back in their own drawers, as in a shared workshop.
- **Lab Studio.** Describe a lab in your own words and **WanadoLabs AI** writes it, with no setup: Claude, free with a daily limit, through a small Cloudflare Worker that keeps the Anthropic key off the app and out of the repository (source in `ai-proxy/`). WanadoLabs validates the lab with the same checker the bundled labs use and replays its solution on the simulator before you see it (problems go back to the AI to fix, with up to three tries in all), so every lab can be finished. Give it your own title, description, and picture (a photo from your device, or a cover drawn by Gemini through the same Worker), then save it to your account. **See an example** shows the whole flow from a recorded session.
- **Works offline.** Lab content ships in versioned packs bundled with the app; only new or updated packs are downloaded from Firebase Hosting.
- **Accounts are optional.** Every bundled lab works on the device without an account. Signing in keeps your stars, XP, level, scientific rank (*Apprentice* through *Science Legend*), daily streak, and the labs you create in Lab Studio.
- **Stars you earn.** Three stars for a lab finished with no hints and no mistakes, two for one or two combined, one for more. The result sheet explains why, and the first hint you open notes once that hints and mistakes lower a lab's stars.
- **Learning together.** Ranked or friendly **Challenges** on the same labs for 2 to 8 friends (ranked by labs finished, then stars, then total time); private **Leagues** with rounds run by their owner; and one **Library**, where *Explore* holds labs learners shared once a moderator approves them, *Mine* holds every lab you made with its status, and *Saved* holds labs you kept. A bell shows unread activity, share links open directly into challenges, leagues, or labs (`/c/{token}`, `/l/{token}`, `/lab/{id}`), and learners can be reported or blocked. There is no server code: Firestore security rules validate every write. See [docs/SOCIAL_BACKEND.md](docs/SOCIAL_BACKEND.md).
- **Designed for every screen.** On a phone held upright, one column with a floating capsule navigation bar (*Home*, *Library*, *Challenges*, *Profile*) that stays put while pages change; turned sideways, the bar stays along the bottom, shorter, with each page's icon beside its name (as Material recommends for medium widths), and a lab's parts rack moves down the right side. On a desktop browser, a sidebar that can collapse to a rail and a right-hand rail. Pages preserve state and scroll position, and reduced motion, screen-reader labels, and haptics are supported.

---

## Try It Without Building

Nothing to build or configure, and no key: Lab Studio writes labs through WanadoLabs AI (Claude, with a daily limit).

| Platform | How to try |
|---|---|
| **Web (Wasm)** | Open **[https://wanadolabs.web.app](https://wanadolabs.web.app)** in a current Chrome, Edge, Firefox, or Safari. Nothing to install, with the full desktop sidebar layout. In Lab Studio, **See an example** replays a recorded session, and describing your own lab has WanadoLabs AI write it, with no key. |
| **Android** | Download `WanadoLabs.apk` from the **[latest GitHub release](https://github.com/alajemba-vik/WanadoLabs/releases/latest)** and open it on an Android 7.0+ (API 24+) device (allow installs from your browser when prompted). |
| **iOS** | Install via **[TestFlight](https://testflight.apple.com/join/e1KMNVKs)**, or open **[https://wanadolabs.web.app](https://wanadolabs.web.app)** in Safari on iOS 18.2+ (the same shared Kotlin code, nothing to install). To build from source, use Xcode as below (runs on the Simulator without a paid Apple Developer account). |

---

## Build & Run

### Prerequisites

- **Git**
- **JDK 17+** on your path to launch Gradle (the build automatically provisions JDK 21 via `gradle/gradle-daemon-jvm.properties`)
- **Android Studio** supporting Android Gradle Plugin **9.1** (with the Kotlin Multiplatform plugin) for Android builds
- **Xcode 26+** (tested on 26.6) on macOS for iOS builds
- A modern browser with **WebAssembly GC** support (Chrome, Edge, Firefox, or Safari 18.2+) for the web target

### 1. Clone the repository

```bash
git clone https://github.com/alajemba-vik/WanadoLabs.git
cd WanadoLabs
```

### 2. Run on any target

No `local.properties` or private credentials are needed: a fresh clone builds and runs as is.

| Target | Command / Steps |
|---|---|
| **Android** | `./gradlew :androidApp:installDebug` with a device or emulator connected, or run the `androidApp` configuration in Android Studio. (`./gradlew :androidApp:assembleDebug` builds the APK.) |
| **iOS** | Open `iosApp/iosApp.xcodeproj` in Xcode, pick an iPhone Simulator, and run the `iosApp` scheme. Xcode compiles the shared Kotlin framework automatically via `:shared:embedAndSignAppleFrameworkForXcode` (the first build takes a few minutes). To run on a physical iPhone, set `TEAM_ID` in `iosApp/Configuration/Config.xcconfig`; with a free personal team, remove the Associated Domains capability (`applinks:wanadolabs.web.app`, used only for share links). |
| **Web (Wasm)** | `./gradlew :webApp:wasmJsBrowserDevelopmentRun`, then open the local URL printed in the terminal. For a production bundle: `./gradlew :webApp:wasmJsBrowserDistribution` (or `tools/deploy_site.sh --dry-run` to assemble `firebase/build/site`). |
| **Kotlin Tests** | `./gradlew :shared:testAndroidHostTest` |
| **Code Style** | `./gradlew spotlessCheck` |
| **Firestore Rules Tests** | Needs Node.js with npm and the Firebase CLI (`firebase` on `PATH`). Run `cd firebase/test && npm install`, then `./run.sh` (runs the Firestore security rules suite in a throwaway Firestore emulator). |

The Kotlin test suite validates every lab file, replays every lab's solution (including variants) through the lab engine, and verifies the pack manifest SHA-256 checksums, catalog, network DTOs, Koin modules, Lab Studio checker/example, and `RulesMirrorTest` parity with `firebase/firestore.rules`. GitHub Actions (`.github/workflows/build.yml`) runs on every push to `main` and on pull requests: Spotless, the tests, the Android debug APK, a compile of the iOS simulator Kotlin target (`:shared:compileKotlinIosSimulatorArm64`, not the Xcode app), and the web bundle.

### Configuration (`BuildKonfig`)

The app reads its public endpoints from `BuildKonfig`, generated at build time by the [BuildKonfig](https://github.com/yshrsmz/BuildKonfig) plugin in `shared/build.gradle.kts`. Defaults point to WanadoLabs' live project so a fresh clone runs immediately; you can override any key in a root `local.properties` file:

| Key in `local.properties` | What it does |
|---|---|
| `PACKS_BASE_URL` | Where content packs are downloaded from. Blank uses only the packs bundled inside the app. |
| `FIREBASE_API_KEY` | The Firebase project's web API key (Firebase console → Project settings → Your apps). |
| `FIREBASE_PROJECT_ID` | The Firebase project holding accounts, challenges, leagues, and saved labs. |
| `AI_PROXY_URL` | The WanadoLabs AI Worker (`ai-proxy/`) Lab Studio writes labs through. Blank turns writing with AI off. |

Leave either Firebase value blank to disable accounts and *My labs* cleanly. None of these values are secrets: `firebase/firestore.rules` enforces all read/write authorization.

### Troubleshooting

- **Xcode first build seems slow:** Xcode runs `./gradlew :shared:embedAndSignAppleFrameworkForXcode` on the first build to compile the Kotlin/Native framework (`Shared`). Subsequent incremental builds are much faster.
- **iOS personal Apple ID signing error:** When running on a physical device with a free personal team, update `TEAM_ID` in `iosApp/Configuration/Config.xcconfig` and remove the Associated Domains entitlement (`iosApp/iosApp/iosApp.entitlements`). Simulators run without signing changes.
- **WebAssembly app fails to load in an older browser:** Ensure you are using a current browser with WasmGC enabled (Safari 18.2+ on iOS/macOS, or up-to-date Chrome, Edge, or Firefox).
- **Firestore rules test script fails to start:** `firebase/test/run.sh` requires the Firebase CLI (`firebase` on `PATH`) and `npm install` inside `firebase/test/`.

---

## Judge's Walkthrough

Follow these 9 steps (on the live web app, Android, or iOS) to see the core experience in a few minutes:

1. **Start safely.** Open Home. On a first visit, the top card suggests *Start with safety*, a 2-minute bench check with Puff-Puff, your lab guide, or lets you jump straight into Lab 1. After that, Home surfaces your next lab automatically.
2. **Build a circuit.** On Home, open the *Electronics* workshop and start Lab 1 (*Power the board*). Drag parts from the parts rack onto the breadboard and follow Puff-Puff's steps. Tap the hint button if you get stuck.
3. **Break something on purpose.** Open Electronics Lab 4 (*Choose the right resistor*). It starts with the battery connected, so lift the snap connector first, fit the 100 Ω resistor, then clip the snap back on: the simulator computes the excessive current, burns the LED, and Puff-Puff explains why.
4. **Measure with the multimeter.** In Electronics Lab 12–15, turn the multimeter dial (`V`, `mA`, `CONT`), move the red lead between sockets when asked, and touch the probes to the circuit. Every reading and continuity beep comes live from `CircuitSolver`.
5. **Build a PC.** Open the *PC Hardware* workshop, seat the CPU and RAM, connect PSU cables, and press the case power button—watch the motherboard debug lights (`CPU`, `DRAM`, `VGA`, `BOOT`) and monitor output respond to your wiring.
6. **Rotate the phone.** On mobile (or a narrow browser window), turn the phone sideways: the parts rack moves to the right side of the bench while keeping portrait mode fully usable.
7. **Author a lab in Lab Studio (no key needed).** Open **Lab Studio** (from the sidebar on desktop/web, or **Library → Mine → Make a lab in Lab Studio** on mobile) and tap **See an example**. It replays a recorded AI authoring session, validates and replays the lab's solution, and shows the preview—tap **Try it** to play the generated lab on the bench. To write your own lab, describe it (e.g., *"Make a lab where two LEDs in series look dim"*) and WanadoLabs AI (Claude) writes it, with no setup.
8. **Learn together.** Create an optional account from **Profile** and choose **Set up your profile** (a name and a Puff-Puff). Then open **Challenges → Challenge friends**, create a challenge, and send its link with **Invite friends**. Open the link in a second browser/device with a second account to join and race on the same labs; standings rank by labs finished, then stars, then total time. Check **Library → Explore** for moderated community labs and **My leagues** for private rounds.
9. **Start over cleanly.** Go to **Profile → Settings → Reset learning progress** to clear the progress kept on this device and return to Home (labs you made in Lab Studio are kept).

---

## Key Features & How to Try Them

| Feature | How to try it |
|---|---|
| **Offline Workshops & Bench Safety** | Disconnect network/Wi-Fi and open any bundled Electronics or PC Hardware lab. Try moving a part while the battery is clipped on or the PC mains is connected to see the safety guard intervene. |
| **Lab Studio (No-Key Example)** | Open **Lab Studio → See an example → Try it**. Demonstrates prompt → AI draft → lab check and solution replay → bench play, with no key. |
| **Lab Studio (WanadoLabs AI)** | In **Lab Studio**, enter a prompt (e.g., *"Make a lab where two LEDs in series look dim"*): WanadoLabs AI (Claude, free with a daily limit, no key) writes it. Edit its card, add a photo or tap **Draw one with AI** for a cover drawn by Gemini through the same Worker, and save to **Mine**. |
| **Challenges & Leagues** | Sign in from **Profile** and set up your profile → **Challenges → Challenge friends** (2–8 participants) or **My leagues** → create a league and start rounds with your own scoring standings. |
| **Community Library & Moderation** | Open **Library → Explore** to browse, filter by workshop, play, save (it then appears in **Saved**), or report a lab. From **Mine**, open any saved lab to **Submit to Explore** (requires moderator approval via `admins/{uid}` before appearing publicly). |

---

## Tech Stack & Architecture

### Tech Stack

| Layer | Technology |
|---|---|
| **Language** | Kotlin 2.4.21 |
| **Targets** | Android (API 24+), iOS (`iosArm64`, `iosSimulatorArm64`), Web (`wasmJs`) — >95% shared in `commonMain` |
| **UI** | Compose Multiplatform 1.12.2 (custom workshop design system, Canvas bench rendering in millimetres) |
| **Navigation** | Navigation Compose 2.10.0 (`@Serializable` type-safe routes + browser URL history binding on web) |
| **Architecture** | MVVM (`androidx.lifecycle` ViewModel + `StateFlow`) + Repository interfaces |
| **DI** | Koin 4.2.2 (`dataModule`, `studioModule`, `viewModelModule`, `platformModule`) |
| **Networking** | Ktor 3.6.2 (shared `HttpClient` with OkHttp on Android, Darwin on iOS, Fetch on Web) |
| **Serialization & Storage** | kotlinx.serialization 1.13.0, multiplatform-settings 1.3.0 |
| **Backend** | Serverless Firebase Auth REST + Firestore REST + Hosting + `firebase/firestore.rules` |
| **Build & Quality** | BuildKonfig 0.24.1, Spotless 8.12.0 + ktfmt 0.64 |

### How It Is Built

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
- **Lab Studio authoring loop:** Sends the learner's prompt together with the workshop's parts, sockets, simulator facts, and bundled example labs to Claude through WanadoLabs AI, a Cloudflare Worker (`ai-proxy/`) that adds the Anthropic key and keeps per-visitor and daily limits. The response is validated by the same checker the bundled labs use and replayed on the simulator; problems are sent back to the AI to repair, with up to three tries in all (`LabAuthor.MAX_ATTEMPTS`).
- **Serverless Firebase backend:** Calls Firebase Authentication and Firestore REST endpoints via Ktor, requiring no platform Firebase SDKs. Because the project runs on Firebase's free Spark plan, `firebase/firestore.rules` is the whole backend: it checks every write, from XP ledger entries to invitation limits, and `RulesMirrorTest` keeps rule constants equal to Kotlin constants.

---

## Project Layout

| Path | What it is |
|---|---|
| `shared` | The app: lab engine (`core/`), workshops (`fields/`), data & social layers (`data/`), Lab Studio (`studio/`), and Compose UI (`ui/`). |
| `androidApp` | Android entry point (`MainActivity`). |
| `iosApp` | Xcode project for iOS (`iOSApp.swift`, `ContentView.swift`). |
| `webApp` | WebAssembly entry point for the browser (`webApp/src/webMain/.../main.kt`). |
| `firebase` | Hosting for the web app and content packs, Firestore security rules, indexes, and emulator rules tests. |
| `docs` | The learning-together backend design ([SOCIAL_BACKEND.md](docs/SOCIAL_BACKEND.md)) and the safety update ([SAFETY_UPDATE.md](docs/SAFETY_UPDATE.md)). |
| `tools` | Python scripts that generate labs and build packs (`labkit.py`, `safety_curriculum.py`, `layout_check.py`), draw artwork with Pillow (`make_hardware_cover.py` using `art_kit.py`), and deploy the site (`deploy_site.sh`). |

---

## What's next

Planned updates, kept out of this release on purpose:

- **More AI providers in Lab Studio.** The learner's own AI provider key (Claude, OpenAI, Gemini), OpenRouter, local models through Ollama, and any service with an OpenAI-style API are built but hidden for this release: WanadoLabs AI already shows the whole flow with no setup.
- **Content migrations.** When lab rules change (as the bench safety rules did), a one-time migration will upgrade stored community labs and running challenges automatically and flag the few it can't for their authors to update with their AI. Until then, older content is labelled "Made for an older version".
- **Real circuit diagrams** drawn from the circuit's connections, in place of the reference card's symbol grid.
- **A PC drawn to true scale.** The monitor beside the case is drawn smaller than the motherboard so every PC Hardware lab fits a phone held sideways; a real-scale layout needs a taller bench.

## Licence

MIT. See [LICENSE](LICENSE).
