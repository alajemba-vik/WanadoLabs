# WanadoLabs

A pocket workshop for learning electronics and PC building by doing. You pick up real parts, plug them into a breadboard or a motherboard, and see what happens: an LED lights, a fuse blows, a PC boots or shows its debug lights. Puff-Puff, your lab guide, explains each step and what went wrong when something burns out. Nothing to buy and nothing to break.

One Kotlin Multiplatform codebase (Kotlin 2.4, Compose Multiplatform 1.12) runs on **Android**, **iOS** and the **web** (WebAssembly). More than **95% of the code is shared** in `commonMain`: the circuit simulator, the lab engine, every screen and every drawing on the bench.

Live web version: https://wanadolabs.web.app

Contest essay: [ESSAY.md](ESSAY.md). To see the main features quickly, follow the [Judge's walkthrough](#judges-walkthrough).

## What's inside

- **Safety first, without a lecture.** Each workshop has a 2-minute Chapter 0 safety lab, suggested on Home but never forced. The bench itself behaves safely: in Electronics you disconnect the battery before changing the circuit, and in PC Hardware you shut down and unplug before touching a part. A refused change explains why and offers the safety lab. Chapter 0 adds no stars and never appears in challenges.
- **36 hands-on labs in two workshops.**
  - *Electronics* (20 labs): power a breadboard, light an LED, choose a resistor, read colour bands, measure voltage and current with a multimeter, find faults and mix colours with an RGB LED.
  - *PC Hardware* (16 labs): seat the CPU, fit memory in pairs, wire the power supply, read the debug lights, add a graphics card and fix a PC that won't boot.
- **A real simulator, not a slideshow.** Circuits are solved as they are built, so a missing resistor really burns the LED and the meter shows what the circuit is actually doing.
- **A workbench that behaves like one.** Parts can rest anywhere on the mat. The multimeter has a working dial, sockets and probes. At the end of a lab, parts go back in their own drawers, as in a shared workshop.
- **Lab Studio.** Describe a lab in your own words and your own AI writes it (Anthropic, OpenAI or Gemini). WanadoLabs then checks the lab and replays its solution on the simulator before you see it, so every lab can be finished. Give it your own title, description and picture (a photo, or one drawn by your AI), then save it to your account. Writing a new lab uses the learner's own AI key (entered in *AI setup*, kept on their device); a recorded example shows the whole flow with no key and no setup.
- **Works offline.** Lab content ships in versioned packs bundled with the app; only new or updated packs are downloaded.
- **Accounts are optional.** Every lab works on the device without one. An account keeps your stars, XP, rank and streak, and the labs you make in Lab Studio.
- **Stars you earn.** Three stars for a lab finished with no hints and no mistakes, two for one or two, one for more. The result says why, and the first hint you open notes once that hints and mistakes lower a lab's stars.
- **Learning together.** Ranked or friendly challenges on the same labs for 2 to 8 friends, ranked by labs finished, then stars, then total time; private leagues with rounds run by their owner; and one Library, where Explore holds the labs learners share once a moderator approves them, Mine holds every lab you made with its status, and Saved holds the labs you kept. A bell shows new activity, and learners can be reported or blocked. There is no server code: Firestore security rules check every write. The design is in [docs/SOCIAL_BACKEND.md](docs/SOCIAL_BACKEND.md).
- **Designed for every screen.** On a phone held upright, one column with a floating navigation bar (Home, Library, Challenges, Profile) that stays put while pages change; turned sideways, the bar stays along the bottom, shorter, with each page's icon beside its name (as Material recommends for medium widths), and a lab's parts rack moves down the right side. On a desktop browser, a sidebar and a right-hand rail. Pages keep their place and scroll position when you come back to them. Reduced motion, screen-reader labels and haptics are supported.

## Try it without building

| Platform | How |
|---|---|
| Web | Open https://wanadolabs.web.app in a current Chrome, Edge, Firefox or Safari. Nothing to install, and Lab Studio is here. |
| Android | Download `WanadoLabs.apk` from the [latest release](https://github.com/alajemba-vik/WanadoLabs/releases/latest) and open it on an Android 7.0+ phone (allow installs from your browser when asked). |
| iOS | Install the app with TestFlight: https://testflight.apple.com/join/e1KMNVKs. Or open https://wanadolabs.web.app in Safari on iOS 18.2 or later (the same Kotlin code, nothing to install). To build it yourself, use Xcode as below; it runs on the simulator without an Apple developer account. |

## Run it

**Prerequisites:** Git; a current Android Studio that supports Android Gradle Plugin 9.1 (with the Kotlin Multiplatform plugin); for iOS, a Mac with Xcode 26 or newer (tested on 26.6). Gradle needs any JDK 17+ to start and then downloads JDK 21 for the build by itself (`gradle/gradle-daemon-jvm.properties`). No keys or `local.properties` are needed: a fresh clone builds and runs as is.

```
git clone https://github.com/alajemba-vik/WanadoLabs.git
cd WanadoLabs
```

| Target | How |
|---|---|
| Android | `./gradlew :androidApp:installDebug` with a device or emulator connected, or run `androidApp` from Android Studio. |
| iOS | Open `iosApp/iosApp.xcodeproj` in Xcode, pick an iPhone simulator and run the `iosApp` scheme. Xcode builds the shared Kotlin framework itself (the first build takes a few minutes). To run on your own iPhone, set `TEAM_ID` in `iosApp/Configuration/Config.xcconfig` to your team; with a free personal team, also remove the Associated Domains capability, which only share links use. |
| Web | `./gradlew :webApp:wasmJsBrowserDevelopmentRun`, then open the address it prints. You need a browser with WebAssembly garbage collection (current Chrome, Edge, Firefox or Safari). |
| Tests | `./gradlew :shared:testAndroidHostTest` |
| Rules tests | `cd firebase/test && npm install`, then `firebase/test/run.sh` (runs the Firestore rules tests inside a throwaway emulator). |

The tests check every lab file and replay each lab's solution through the lab engine, so a lab that can no longer be finished fails the build. They also check the pack manifest, the catalog, the network DTOs, the Koin modules and the Lab Studio example. GitHub Actions (`.github/workflows/build.yml`) checks the code style, runs the tests and builds Android, iOS and the web on every push and pull request.

### Configuration

The app reads its server addresses from `BuildKonfig`, generated at build time by the [BuildKonfig](https://github.com/yshrsmz/BuildKonfig) plugin in `shared/build.gradle.kts`. Each value can be set in `local.properties` at the project root; without it, the project's own public values are used, so a fresh clone builds and runs as is.

| Key in `local.properties` | What it does |
|---|---|
| `PACKS_BASE_URL` | Where content packs are downloaded from. Blank uses only the packs bundled in the app. |
| `FIREBASE_API_KEY` | The Firebase project's web API key (Firebase console, Project settings, Your apps). |
| `FIREBASE_PROJECT_ID` | The Firebase project that holds accounts and saved labs. |

Leave either Firebase value blank and the app hides accounts and "My labs". None of these are secrets: the Firestore rules, not the key, keep each person's labs private.

## Judge's walkthrough

1. **Start safely.** The app opens on Home. On a first visit its first card suggests *Start with safety*, a 2-minute bench check with Puff-Puff, your lab guide, or lets you jump straight into Lab 1; after that it offers your next lab.
2. **Build a circuit.** On Home, open the *Electronics* workshop and start its first lab. Drag parts from the parts rack onto the breadboard and follow Puff-Puff's steps. Tap the hint when you are stuck.
3. **Break something on purpose.** In Electronics Lab 4, *Choose the right resistor*, fit the 100 Ω resistor and power the circuit: the simulator burns the LED and Puff-Puff explains why.
4. **Measure it.** In a multimeter lab, turn the dial and touch the probes to the circuit. The reading is what the simulator computes.
5. **Build a PC.** Open *PC Hardware*, seat the CPU and memory, wire the power supply and read the debug lights when it will not boot.
6. **Turn the phone sideways.** The parts rack moves down the right side; portrait stays fully usable.
7. **Make a lab.** Open Lab Studio (in the sidebar on a desktop browser; on a phone, Library → *Mine* → *Make a lab in Lab Studio*) and choose *See an example*. It plays a recorded session, so no AI key is needed, then shows the lab preview. Choose *Try it* to play the new lab on the bench.
8. **Learn together.** Create an account from Profile, then open *Challenges* → *Challenge friends*, create the challenge and send its link with *Invite friends*. A second account (another browser or device) opens the link, joins and plays the same labs; the standings rank you by labs finished, then stars, then time. *Library* → *Explore* holds labs other learners have shared, once a moderator approves them.
9. **Start over.** Profile → Settings → *Reset learning progress* clears the progress kept on this device and returns to Home. Labs you made are kept.

## How it is built

MVVM with a repository layer, the structure most Kotlin Multiplatform apps use, plus two parts of its own: a lab engine with no UI code (`core/`), and one plug-in package per workshop (`fields/`).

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
                  splash, home, pathway, lab (+ components/), studio, account, settings
shared/src/androidMain/  iosMain/  wasmJsMain/   platform pieces: settings store, pack files, picture
                                                 picker, sound, system bars, browser history
shared/src/skiaMain/                             code shared by iOS and the web, which both draw
                                                 with Skia (shrinking a picture)
androidApp/  iosApp/  webApp/                    thin entry points: initKoin(), then App()
```

How the layers talk:

```
Screen --events--> ViewModel --> Repository (interface) --> local / remote
   ^                   |
   +---- StateFlow ----+         LabViewModel --> LabSession --> core/LabRunner --> fields/<workshop>
```

- **Screens** draw their state and pass on what the learner does. They never reach the data layer.
- **ViewModels** (lifecycle `ViewModel`, provided by Koin) expose a `StateFlow` of one `…UiState` and turn events into repository or engine calls. `LabViewModel` loads a lab (Loading, Failed, Ready) and owns a `LabSession`, the live state of one run on the bench.
- **Repositories** are the only way to reach data, behind interfaces, so tests use in-memory fakes. Calls that go over the network return a `Result` instead of throwing.
- **`core`** knows nothing about electricity or PCs. **`fields/`** plug a workshop into it, so a new subject is a new package with no change to the engine.
- **Navigation Compose** with type-safe `@Serializable` routes. On the web the NavController is bound to the browser, so the address bar shows the page (`#lab/…`, `#workshop/electronics`), the back and forward buttons work, and a link opens the same page.
- **kotlinx.serialization** decodes the pack manifest, the catalog and part descriptions into data classes. Lab files are read as JSON trees because their parts and steps are open-ended.

Libraries, each with a wasmJs build: Koin, Navigation Compose, lifecycle ViewModel, Ktor, kotlinx.serialization and multiplatform-settings, plus the BuildKonfig Gradle plugin. Their versions are in `gradle/libs.versions.toml`.

- **UI:** Compose Multiplatform for every screen and for the bench, which is drawn in millimetres on a Canvas and works the same on every platform.
- **Networking** is one Ktor `HttpClient` with JSON content negotiation, shared through Koin. Each platform adds only its engine as a dependency (OkHttp on Android, Darwin on iOS, the browser's fetch on the web), so no networking code is written per platform.
- **Platform code** uses `expect`/`actual` for the little that differs: the settings store, the pack cache, the photo picker (PHPicker on iOS, the system picker on Android, a file input on the web), the continuity beep, the system bar icons, the back gesture and the browser's address bar.
- **Content** is data, not code. Labs are JSON in versioned packs, generated by the scripts in `tools/`. To change a lab, edit `tools/make_labs.py` or `tools/make_hardware_labs.py`, then run:

  ```
  python3 tools/make_labs.py && python3 tools/make_hardware_labs.py && python3 tools/build_packs.py
  ```

  and run the tests. Never edit the pack JSON by hand; the next rebuild overwrites it. A few things the generators handle that are easy to miss:
  - Every workshop's reactions (what the guide says when the bench shows a status or an event) are generated too: `REACTIONS` in `make_labs.py` for Electronics and in `make_hardware_labs.py` for Hardware.
  - A lab's hints can carry a `hintsDone` list (written with `labkit.hinted(...)`): one condition per hint, or null. A hint whose condition already holds on the bench is skipped, so the next hint is about what is still missing.
  - A circuit card with `"names": false` draws its symbols without their names, for labs where the symbols are the question.
  - `build_packs.py` refuses a layout that plugs a part into a hole under another part's body (a trimmer's), checked by `tools/layout_check.py` from the preplaced parts through the solution.
- **Lab Studio** sends the person's request to their chosen AI together with what the app knows about the workshop: its parts, sockets, the facts its simulator reports and the bundled labs as examples. The answer is validated with the same checker the bundled labs use, and its solution is replayed on the simulator. Problems go back to the AI to fix, up to three times. The person's API key stays on their device and is sent only to their provider.
- **Accounts, progression and learning together** call Firebase Authentication and Firestore's REST endpoints with Ktor, so the same code runs on every platform without a Firebase SDK. The project stays on Firebase's free plan, so `firebase/firestore.rules` is the whole backend: it checks every write, from XP that only rises with a ledger entry to invitation limits, and `RulesMirrorTest` keeps the rules' numbers equal to the Kotlin ones. The Firebase key and project come from `BuildKonfig` (see Configuration).

## Project layout

| Path | What it is |
|---|---|
| `shared` | The app: engine, workshops, data and every screen. |
| `androidApp` | Android entry point. |
| `iosApp` | Xcode project for iOS. |
| `webApp` | WebAssembly entry point for the browser. |
| `firebase` | Hosting for the web app and content packs, the Firestore rules and indexes. |
| `docs` | The learning-together backend design (`SOCIAL_BACKEND.md`) and the safety update (`SAFETY_UPDATE.md`). |
| `tools` | Python scripts that generate the labs and build the packs (`labkit.py` holds their shared builders), draw the PC Hardware cover with Pillow (`make_hardware_cover.py`, using `art_kit.py`), and deploy the site. |

## What's next

Planned updates, kept out of this release on purpose:

- **More AI providers in Lab Studio.** OpenRouter, local models through Ollama, and any service with an OpenAI-style API are built but hidden: Anthropic, OpenAI and Gemini already show the whole flow.
- **Content migrations.** When lab rules change (as the bench safety rules did), a one-time migration will upgrade stored community labs and running challenges automatically and flag the few it can't for their authors to update with their AI. Until then, older content is labelled "Made for an older version".
- **Web addresses without the `#`** (`/lab/…` instead of `/#lab/…`), once lab and share-link routes are separated.
- **Real circuit diagrams** drawn from the circuit's connections, in place of the reference card's symbol grid.
- **More hands-on steps found in testing.** A continuity-meter step in *Find the fault*, an M.2 screw when fitting the SSD, a one-stick versus two-sticks comparison in *Memory in pairs*, and a word from Puff-Puff when an LED or resistor stands with both legs in one column.
- **A multimeter whose red lead you move** to the mA socket yourself, with the blown fuse or empty reading a real meter gives when you forget.

## Licence

MIT. See [LICENSE](LICENSE).
