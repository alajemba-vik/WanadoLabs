# WanadoLabs

A pocket workshop for learning electronics and PC building by doing. You pick up real parts, plug them into a breadboard or a motherboard, and see what happens: an LED lights, a fuse blows, a PC boots or shows its debug lights. Puff-Puff, your lab guide, explains each step and what went wrong when something burns out. Nothing to buy and nothing to break.

One Kotlin Multiplatform codebase runs on **Android**, **iOS** and the **web** (WebAssembly). More than **95% of the code is shared** in `commonMain`: the circuit simulator, the lab engine, every screen and every drawing on the bench.

Live web version: https://wanadolabs.web.app

## What's inside

- **36 hands-on labs in two workshops.**
  - *Electronics* (20 labs): power a breadboard, light an LED, choose a resistor, read colour bands, measure voltage and current with a multimeter, find faults and mix colours with an RGB LED.
  - *PC Hardware* (16 labs): seat the CPU, fit memory in pairs, wire the power supply, read the debug lights, add a graphics card and fix a PC that won't boot.
- **A real simulator, not a slideshow.** Circuits are solved as they are built, so a missing resistor really burns the LED and the meter shows what the circuit is actually doing.
- **A workbench that behaves like one.** Parts can rest anywhere on the mat. The multimeter has a working dial, sockets and probes. At the end of a lab, parts go back in their own drawers, as in a shared workshop.
- **Lab Studio.** Describe a lab in your own words and your own AI writes it (Anthropic, OpenAI, Gemini, OpenRouter or a local Ollama model). WanadoLabs then checks the lab and replays its solution on the simulator before you see it, so every lab can be finished. Give it your own title, description and picture (a photo, or one drawn by your AI), then save it to your account. A recorded example shows the whole flow without any AI set up.
- **Works offline.** Lab content ships in versioned packs bundled with the app; only new or updated packs are downloaded.
- **Accounts are optional.** Progress is kept on the device. An account only syncs the labs you make in Lab Studio.
- **Designed for every screen.** One column on a phone held upright, the parts rack down the side when it is turned, and a sidebar with a right-hand rail on a desktop browser. Reduced motion, screen-reader labels and haptics are supported.

## Run it

You need JDK 17 or newer. For iOS you also need a Mac with Xcode.

| Target | How |
|---|---|
| Android | `./gradlew :androidApp:installDebug` with a device or emulator connected, or run `androidApp` from Android Studio. |
| iOS | Open `iosApp/iosApp.xcodeproj` in Xcode and run the `iosApp` scheme on a simulator or an iPhone. |
| Web | `./gradlew :webApp:wasmJsBrowserDevelopmentRun`, then open the address it prints. You need a browser with WebAssembly garbage collection (current Chrome, Edge, Firefox or Safari). |
| Tests | `./gradlew :shared:testAndroidHostTest` |

The tests check every lab file and replay each lab's solution through the lab engine, so a lab that can no longer be finished fails the build. They also check the pack manifest, the catalog and the Lab Studio example.

## How it is built

MVVM with a repository layer, the structure most Kotlin Multiplatform apps use, plus two parts of its own: a lab engine with no UI code (`core/`), and one plug-in package per workshop (`fields/`).

```
shared/src/commonMain/kotlin/com/wanadolabs/
  App.kt          theme, splash screen and the NavHost
  di/             Koin: dataModule, viewModelModule, platformModule (expect/actual), initKoin()
  navigation/     NavDestinations (@Serializable routes), AppNavHost, graphs/ per area, transitions
  data/
    model/        @Serializable content (manifest, catalog, part texts), Account, UserLab, LabProgress
    local/        PreferencesManager on multiplatform-settings
    remote/       PackSource: packs bundled with the app or downloaded from Firebase Hosting
    repository/   Content, Progress, Auth and UserLabs repositories: an interface and an Impl each
  core/           the lab engine: scene, conditions, lab runner, lab checker, simulator interface
  fields/         one package per workshop: electronics (breadboard, circuit solver) and
                  hardware (PC case, power and boot model), each with its renderer
  studio/         Lab Studio: the AI client and LabAuthor, which writes, checks and repairs labs
  ui/
    theme/  components/  mascot/
    bench/        the bench canvas: BenchView, Tray, PartsRack, PartViews, BenchInteraction, Camera
    screens/      one folder per feature: Screen + ViewModel + UiState
                  splash, onboarding, home, pathway, lab (+ components/), studio, account, settings
shared/src/androidMain/  iosMain/  wasmJsMain/   platform pieces: settings store, files, HTTP,
                                                 picture picker, sound, haptics, browser history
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
- **Repositories** are the only way to reach data, behind interfaces, so tests use in-memory fakes.
- **`core`** knows nothing about electricity or PCs. **`fields/`** plug a workshop into it, so a new subject is a new package with no change to the engine.
- **Navigation Compose** with type-safe `@Serializable` routes. On the web the NavController is bound to the browser, so the address bar shows the page (`#lab/…`, `#workshop/electronics`), the back and forward buttons work, and a link opens the same page.
- **kotlinx.serialization** decodes the pack manifest, the catalog and part descriptions into data classes. Lab files are read as JSON trees because their parts and steps are open-ended.

Libraries, each with a wasmJs build: Koin, Navigation Compose, lifecycle ViewModel, kotlinx.serialization and multiplatform-settings. Their versions are in `gradle/libs.versions.toml`.

- **UI:** Compose Multiplatform for every screen and for the bench, which is drawn in millimetres on a Canvas and works the same on every platform.
- **Platform code** uses `expect`/`actual` for the little that differs: the settings store, files, HTTP, the photo picker (PHPicker on iOS, the system picker on Android, a file input on the web), audio and haptics.
- **Content** is data, not code. Labs are JSON in versioned packs, generated by the scripts in `tools/`. To change a lab, edit `tools/make_labs.py` or `tools/make_hardware_labs.py`, then run:

  ```
  python3 tools/make_labs.py && python3 tools/make_hardware_labs.py && python3 tools/build_packs.py
  ```

  and run the tests. Never edit the pack JSON by hand; the next rebuild overwrites it.
- **Lab Studio** sends the person's request to their chosen AI together with what the app knows about the workshop: its parts, sockets, the facts its simulator reports and the bundled labs as examples. The answer is validated with the same checker the bundled labs use, and its solution is replayed on the simulator. Problems go back to the AI to fix, up to three times. The person's API key stays on their device and is sent only to their provider.
- **Accounts and saved labs** use Firebase Authentication and Firestore over their REST APIs; the rules are in `firebase/firestore.rules`. The Firebase key in `AppConfig.kt` is a public web key; access is controlled by those rules.

## Project layout

| Path | What it is |
|---|---|
| `shared` | The app: engine, workshops, data and every screen. |
| `androidApp` | Android entry point. |
| `iosApp` | Xcode project for iOS. |
| `webApp` | WebAssembly entry point for the browser. |
| `firebase` | Hosting for the web app and content packs, and the Firestore rules. |
| `tools` | Python scripts that generate the labs and build the packs (`labkit.py` holds their shared builders), draw the map and cover art with Pillow (`art_kit.py`), and deploy the site. |

## Licence

MIT. See [LICENSE](LICENSE).
