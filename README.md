# WanadoLabs app code

This project's app code is written to `SPEC.md`. Read "What has and has not been checked" before anything else.

## What has and has not been checked

**Compiled and tested (39 tests pass)** with the Kotlin command-line compiler:

- `core/`: JSON reader, scene, conditions, lab runner, lab checker.
- `fields/electronics/` except `render/`: breadboard model, net builder, circuit solver, field definition.
- `data/model/`, `data/repository/ProgressRepository.kt`, `utils/`.
- All 20 lab files: each one validates, and each one's recorded solution is replayed through the lab runner and reaches its goal (including all five variants of lab 16).
- The pack manifest matches the files on disk, and the catalog lists every lab.

**Written but never compiled:** everything that uses Compose or a platform API. That is `App.kt`, `Bundled.kt`, `ui/`, `fields/electronics/render/`, `data/remote/`, `data/repository/ContentRepository.kt`, `di/`, `navigation/`, `androidMain/`, `wasmJsMain/`, `iosMain/` and `shared/build.gradle.kts`. A syntax-only pass found no parse errors, but expect a round of compile fixes (wrong imports, small API differences between library versions). None of it has been run, so layout and touch behaviour are untested.

## Project layout

| Module | What it is |
|---|---|
| `shared` | The whole app: engine, labs, data and every screen, in `commonMain`. Platform code is in `androidMain`, `wasmJsMain` and `iosMain`. |
| `androidApp` | Android entry point. `MainActivity` hands the app context to `shared` and shows `App()`. Locked to landscape. |
| `webApp` | Web entry point. Builds for WebAssembly only, so it needs a browser with WebAssembly garbage collection (current Chrome, Edge, Firefox and Safari). |
| `iosApp` | Xcode project. Shows `MainViewController()` from `shared`. iPhone is landscape only. The iOS code has never been compiled. |
| `tools/` | Python scripts that generate the lab files and the pack manifest. |
| `firebase/public/packs` | The content packs: labs, part texts, pictures. |

`shared` uses no extra libraries beyond what the wizard set up: Compose runtime, foundation, UI and resources. Downloads use each platform's built-in networking. Every version comes from `gradle/libs.versions.toml`.

## Run it

1. Open the project in Android Studio and let Gradle sync.
2. In the run configurations, delete any left over from before the fix (`WanaDoLabs.androidApp.androidTest`, `.unitTest`, `.main`). Keep `androidApp`, `iosApp` and `webApp [wasmJs]`.
3. Android: run `androidApp` on a landscape emulator or phone.
4. Web: run `webApp [wasmJs]`, or `./gradlew :webApp:wasmJsBrowserDevelopmentRun`.
5. iOS (Mac with Xcode): run `iosApp`, or open `iosApp/iosApp.xcodeproj` in Xcode.
6. Tests: `./gradlew :shared:allTests`. `LabFilesTest` runs with the Android host tests and reads `firebase/public/packs`.

If sync or the build fails, copy the first error into the chat rather than the whole log.

Packs are served from `https://wanadolabs.web.app/packs` (`AppConfig.PACKS_BASE_URL`), and a copy is also bundled under `composeResources/files/packs`. A pack whose version matches the bundled copy is read from the app, so nothing is downloaded and it works offline; only new or updated packs are downloaded. Blank the URL to use only the bundled copy.

## Changing content

- Electronics labs are defined in `tools/make_labs.py` and PC Hardware labs in `tools/make_hardware_labs.py`. Run all three, in this order: `python3 tools/make_labs.py && python3 tools/make_hardware_labs.py && python3 tools/build_packs.py`. `make_labs.py` rewrites the catalog with electronics only, so skipping the hardware script drops that field from the app. `build_packs.py` rebuilds `manifest.json` and refreshes the bundled copy.
- Never edit the JSON under `firebase/public/packs` or `composeResources/files/packs` by hand; the next rebuild overwrites it.
- New pictures and sounds go under `firebase/public/packs/<pack>/<version>/` at the paths in `PROMPTS.md`, followed by `build_packs.py`.
- Run the tests after any content change. A lab whose solution no longer reaches its goal fails `LabFilesTest`.

## Fonts

The app compiles and runs with system fonts. To use the real ones, ask the owner to download them from Google Fonts and save them in `shared/src/commonMain/composeResources/font/` with these names:

`gabarito_bold.ttf`, `gabarito_extrabold.ttf`, `onest_regular.ttf`, `onest_medium.ttf`, `onest_semibold.ttf`, `onest_bold.ttf`, `pixelify_sans_bold.ttf`, `jetbrains_mono_medium.ttf`

Then replace `InstallBundledFonts` in `Bundled.kt` with:

```kotlin
@Composable
fun InstallBundledFonts() {
    Fonts.display = FontFamily(Font(Res.font.gabarito_bold, FontWeight.Bold), Font(Res.font.gabarito_extrabold, FontWeight.ExtraBold))
    Fonts.body = FontFamily(Font(Res.font.onest_regular, FontWeight.Normal), Font(Res.font.onest_medium, FontWeight.Medium),
        Font(Res.font.onest_semibold, FontWeight.SemiBold), Font(Res.font.onest_bold, FontWeight.Bold))
    Fonts.readout = FontFamily(Font(Res.font.pixelify_sans_bold, FontWeight.Bold))
    Fonts.mono = FontFamily(Font(Res.font.jetbrains_mono_medium, FontWeight.Medium))
}
```

with imports for `org.jetbrains.compose.resources.Font`, `androidx.compose.ui.text.font.FontFamily`, `androidx.compose.ui.text.font.FontWeight`, `com.wanadolabs.ui.theme.Fonts` and the generated `font` accessors.

## Accounts, My labs and Lab Studio

Signing up is optional. An account only exists so labs a person makes in **Lab Studio** (web only) are saved and appear under **My labs** on every device. Lab Studio uses the person's own AI: Claude (default model `claude-opus-5-5`) or any OpenAI-compatible API. Their key is stored only in their browser and sent only to that provider.

With the two Firebase values blank, accounts and My labs are hidden; Lab Studio still works on the web without saving.

How a lab is made: `studio/LabAuthor.kt` builds the AI's instructions from what the app already knows (each field's part types, sockets, the facts its simulator reports, and every bundled lab of that field as examples), asks the AI, then runs `LabCheck` and replays the lab's solution. Problems go back to the AI to fix, up to three times, so a person only sees a lab that can be finished. Tests: `StudioTest`.

## Where this code differs from SPEC.md

Finish or change these; do not assume they are done.

- **Dependency injection, navigation and view models are hand-written** (`di/AppModule.kt`, `navigation/Navigator.kt`, plain state-holder classes) to keep the dependency list short. The package layout matches the spec, so libraries can replace them later.
- **Parts are drawn in code**, including the resistor and LED. Only the battery and bench use photos. Photo support for other parts is not written.
- **Puff-Puff stays at its home spot.** It changes pose, bobs and speaks, but does not glide to parts or move out of the way of a drag.
- **Name tags do not avoid each other.**
- **No sounds.** Haptics fire on a successful snap only.
- **The multimeter dial changes mode on tap**, not by turning. The potentiometer turns by dragging sideways across it.
- **No confetti or camera bloom on success**; the result sheet appears directly.
- **"What if" prompts** appear as Puff-Puff's line after a lab is complete; nothing tracks whether they were tried.
- **No Android system back handling**; use the on-screen back buttons.
- **Web keeps downloaded packs in memory** for the session (see `Platform.wasmJs.kt`).
- **The app now writes to Firebase** (accounts and each person's own labs), against section 13's "nothing in the app writes to Firebase". It uses Firebase's REST APIs, so there is still no Firebase SDK.
- **Accessibility:** controls have labels, but the bench does not yet expose a text summary of its state.
- **The system font scale and reduced-motion setting are not read.**
- Lab positions follow `tools/make_labs.py`, which differs from `LABS.md` in a few holes (noted at the top of `LABS.md`).
