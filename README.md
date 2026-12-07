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
  <p>98.6% of the Kotlin is shared across Android, iOS and the web (WebAssembly)</p>

  <p>
    <a href="https://wanadolabs.web.app"><strong>Open the web app</strong></a> ·
    <a href="https://github.com/alajemba-vik/WanadoLabs/releases/latest"><strong>Download the Android APK</strong></a> ·
    <a href="https://youtu.be/H9_lw8sVAcA"><strong>Watch the demo</strong></a> ·
    <a href="ESSAY.md"><strong>Essay</strong></a> ·
    <a href="#judges-walkthrough"><strong>Judge's walkthrough</strong></a>
  </p>
</div>

## Screenshots

| **Home** | **Electronics bench** | **A burnt LED** | **PC Hardware bench** |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/01-home.png" width="200" alt="Home with the workshops and the next lab" /> | <img src="docs/screenshots/02-lab-bench.png" width="200" alt="An Electronics lab on the breadboard" /> | <img src="docs/screenshots/03-lab-fault.png" width="200" alt="A lab where the LED burns out and Puff-Puff explains why" /> | <img src="docs/screenshots/04-pc-bench.png" width="200" alt="A PC Hardware lab with the motherboard and debug lights" /> |

| **Lab Studio** | **Challenges** | **Library** |
|:---:|:---:|:---:|
| <img src="docs/screenshots/05-lab-studio.png" width="200" alt="Lab Studio writing a lab with WanadoLabs AI" /> | <img src="docs/screenshots/06-challenges.png" width="200" alt="Challenge standings" /> | <img src="docs/screenshots/07-library.png" width="200" alt="The Library with Explore, Mine and Saved" /> |

**WanadoLabs** is a pocket workshop for learning electronics and PC building by doing. You pick up real parts, plug them into a breadboard or a motherboard, and see what happens: an LED lights, a fuse blows, a PC boots or stops on its debug lights. **Puff-Puff, your lab guide**, explains each step and what went wrong when something burns out. Nothing to buy and nothing to break.

Built with Kotlin Multiplatform and Compose Multiplatform for the [Kotlin Multiplatform Contest](https://kotlinconf.com/contest/).

> [!NOTE]
> No setup and no keys: a fresh clone builds and runs on every target, and Lab Studio's AI works out of the box.

---

## Demo Video

[![WanadoLabs demo video](https://img.youtube.com/vi/H9_lw8sVAcA/maxresdefault.jpg)](https://youtu.be/H9_lw8sVAcA)

**[Watch the demo on YouTube](https://youtu.be/H9_lw8sVAcA)** (4 minutes): the benches upright and sideways, Lab Studio and learning together, on iPhone and in a browser.

---

## How to Run

### Try it without building

| Platform | How to try |
|---|---|
| **Web (Wasm)** | Open **[wanadolabs.web.app](https://wanadolabs.web.app)** in a current Chrome, Edge, Firefox, or Safari. Nothing to install. |
| **Android** | Download `WanadoLabs.apk` from the **[latest GitHub release](https://github.com/alajemba-vik/WanadoLabs/releases/latest)** and open it on Android 7.0+ (API 24+), allowing installs from your browser when prompted. |
| **iOS** | Install it with **[TestFlight](https://testflight.apple.com/join/e1KMNVKs)**, open **[wanadolabs.web.app](https://wanadolabs.web.app)** in Safari on iOS 18.2+ (the same shared Kotlin code), or build with Xcode as below; the Simulator needs no paid Apple Developer account. |

### Build from source

**Prerequisites:** JDK 17+ (Gradle provisions JDK 21 itself), Android Studio with Android Gradle Plugin 9.1 support, Xcode 26+ on macOS, and a browser with WebAssembly GC.

```bash
git clone https://github.com/alajemba-vik/WanadoLabs.git
cd WanadoLabs
```

No `local.properties` or private credentials are needed: the public endpoints have `BuildKonfig` defaults in `shared/build.gradle.kts`.

| Target | Command / Steps |
|---|---|
| **Android** | `./gradlew :androidApp:installDebug` with a device or emulator connected, or run the `androidApp` configuration in Android Studio. (`./gradlew :androidApp:assembleDebug` builds the APK.) |
| **iOS** | Open `iosApp/iosApp.xcodeproj` in Xcode, pick an iPhone Simulator, and run the `iosApp` scheme. Xcode builds the shared Kotlin framework itself (the first build takes a few minutes). For a physical iPhone, see [Troubleshooting](docs/ARCHITECTURE.md#troubleshooting). |
| **Web (Wasm)** | `./gradlew :webApp:wasmJsBrowserDevelopmentRun`, then open the local URL it prints. Production bundle: `./gradlew :webApp:wasmJsBrowserDistribution`. |
| **Tests** | `./gradlew :shared:testAndroidHostTest` and `./gradlew spotlessCheck` |

Configuration overrides, the Firestore rules tests and troubleshooting are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#configuration-buildkonfig).

---

## Judge's Walkthrough

Follow these 9 steps (on the live web app, Android, or iOS) to see the core experience in a few minutes:

1. **Start safely.** Open Home. On a first visit, the top card suggests **Start with safety**, a 2-minute bench check with Puff-Puff, your lab guide, or lets you jump straight into Lab 1. After that, Home surfaces your next lab automatically.
2. **Build a circuit.** On Home, open the *Electronics* workshop and start Lab 1 (*Power the board*). Drag parts from the parts rack onto the breadboard and follow Puff-Puff's steps. Tap the hint button if you get stuck.
3. **Break something on purpose.** Open Electronics Lab 4 (*Choose the right resistor*). It starts with the battery connected, so lift the snap connector first, fit the 100 Ω resistor, then clip the snap back on: the simulator computes the excessive current, burns the LED, and Puff-Puff explains why.
4. **Measure with the multimeter.** In Electronics Labs 12–15 (*Measure voltage* to *Find the fault*), turn the multimeter dial (`V`, `mA`, `CONT`), move the red lead between sockets when asked, and touch the probes to the circuit. Every reading and continuity beep comes live from `CircuitSolver`.
5. **Build a PC.** Open the *PC Hardware* workshop, seat the CPU and RAM, connect PSU cables, and press the case power button. Watch the motherboard debug lights (`CPU`, `DRAM`, `VGA`, `BOOT`) and the monitor respond to your wiring.
6. **Rotate the phone.** On mobile (or a narrow browser window), turn the phone sideways: the parts rack moves to the right side of the bench, and portrait stays fully usable.
7. **Make a lab in Lab Studio (no key needed).** Open **Lab Studio** (from the sidebar on desktop and web, or **Library → Mine → Lab Studio** on a phone) and tap **See an example**. It replays a recorded AI authoring session, checks and replays the lab's solution, and shows the preview; tap **Try it** to play the lab on the bench. To write your own, describe it (e.g., *"Make a lab where two LEDs in series look dim"*) and WanadoLabs AI (Claude) writes it, with no setup. **Draw one with AI** adds a cover picture drawn by Gemini.
8. **Learn together.** Create an optional account from **Profile** and choose **Set up your profile** (a name and a Puff-Puff). Then open **Challenges → Challenge friends**, create a challenge, and send its link with **Invite friends**. Open the link in a second browser or device with a second account to join and race on the same labs; standings rank by labs finished, then stars, then total time. Check **Library → Explore** for labs other learners shared (search them, filter by workshop, or sort by *Recent* or *Popular*), and **Challenges → My leagues** for private rounds.
9. **Start over cleanly.** Go to **Profile → Settings → Reset learning progress** to clear the progress kept on this device and return to Home (labs you made in Lab Studio are kept).

---

## Origin Story

The idea came from **Teen2Tech** in Ghana, a STEM initiative for children, co-founded by the author, that has run free AI, robotics, and coding workshops for more than 150 students. We never had enough electronics kits for every student. WanadoLabs lets them, and learners everywhere from first-timers to hobbyists, do real labs on the phones they already own, with skills that carry over to real hardware. Read the full story in [ESSAY.md](ESSAY.md).

---

## Key Features

### 1. Real simulators, not a slideshow
`CircuitSolver` solves every circuit live, so a missing resistor burns the LED and the multimeter reads what the circuit really does. `PcSim` walks the motherboard's POST order, models CPU temperatures and power supply load, and computes frame rates.

### 2. 36 scored labs in two workshops
*Electronics* (20 labs) and *PC Hardware* (16 labs), each with a 2-minute safety lab in Chapter 0. The bench asks you to disconnect power before changing a circuit or touching a part.

### 3. Lab Studio
Describe a lab and WanadoLabs AI writes it; WanadoLabs checks it and replays its solution on the simulator before you see it, so every lab can be finished.

### 4. Learning together
Optional accounts with stars, XP and streaks; **Challenges** for 2 to 8 learners; private **Leagues**; and a **Library** where learners share the labs they make.

### 5. Works offline, on every screen
Labs ship inside the app. Phones get a floating navigation capsule; desktop browsers get a sidebar and a right-hand rail.

Every feature, with how to try it: [docs/FEATURES.md](docs/FEATURES.md).

---

## Tech Stack & KMP Architecture

| Layer | Technology |
|---|---|
| **Language** | Kotlin 2.4.21 |
| **Platforms** | Android (API 24+), iOS, Web (`wasmJs`): 98.6% of the Kotlin in `commonMain` |
| **UI** | Compose Multiplatform 1.12.2 (own design system; the bench is drawn on a `Canvas` in millimetres) |
| **Navigation** | Navigation Compose 2.10.0 (type-safe `@Serializable` routes, browser history on the web) |
| **Architecture** | MVVM (`ViewModel` + `StateFlow`) with repository interfaces |
| **DI** | Koin 4.2.2 |
| **Networking** | Ktor 3.6.2 (OkHttp on Android, Darwin on iOS, Fetch on the web) |
| **Serialization & storage** | kotlinx.serialization 1.13.0, multiplatform-settings 1.3.0 |
| **Backend** | Firebase Auth and Firestore over REST, with no server code: `firebase/firestore.rules` checks every write |
| **AI** | WanadoLabs AI, a Cloudflare Worker (`ai-proxy/`) in front of Claude and Gemini that keeps the keys out of the app |
| **Quality** | Spotless 8.12.0 + ktfmt 0.64 (`kotlinlangStyle`), GitHub Actions |

### Structure

The code share counts lines in `.kt` files: 58,113 in `commonMain` against 843 in all platform source sets and app entry points together.

- `commonMain`: the lab engine (`core/`), the circuit solver and PC model (`fields/`), Lab Studio (`studio/`), the data layer (`data/`), and every screen, ViewModel and bench drawing.
- `androidMain`: the settings store, pack cache, picture picker, continuity beep, system bar icons and the system's reduced-motion setting. `androidApp/` holds `MainActivity`.
- `iosMain`: the same pieces on iOS (`NSUserDefaults`, `PHPicker`), plus `MainViewController`, which `iosApp/` hosts in SwiftUI.
- `wasmJsMain`: the browser's address bar and history, file input, pack cache and sound. `skiaMain` holds the little that iOS and the web share because both draw with Skia. `webApp/` starts the app in the browser.

### What sets it apart

- **Three platforms from one codebase**, including a live web app.
- **More than 440 Kotlin tests** replay every lab's solution and check every pack; emulator tests cover the Firestore rules. CI runs Spotless, the tests and all three builds.
- **Kotlin conventions enforced** with Spotless and ktfmt's `kotlinlangStyle`, plus `.editorconfig`.
- **Current toolchain:** Kotlin 2.4.21, Compose Multiplatform 1.12.2, Koin 4.2.2, Ktor 3.6.2.
- **No server to run:** Firebase's free plan with the rules as the backend, and a Cloudflare Worker for AI.

The full architecture, project layout, configuration and test details: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). The learning-together backend: [docs/SOCIAL_BACKEND.md](docs/SOCIAL_BACKEND.md).

---

## License

MIT. See [LICENSE](LICENSE).
