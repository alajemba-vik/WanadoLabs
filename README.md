# WanaDoLabs app code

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

The app works with no server: `AppConfig.PACKS_BASE_URL` is blank, so it reads the copy of the packs bundled under `composeResources/files/packs`.

## Changing content

- Labs are defined in `tools/make_labs.py`. Run `python3 tools/make_labs.py`, then `python3 tools/build_packs.py`. The second script rebuilds `manifest.json` and refreshes the bundled copy.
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

## Switching to Firebase

1. Owner: create a Firebase project, enable Hosting, and deploy `firebase/public` (it contains `packs/`; put the web build beside it so web requests stay same-origin).
2. Set `AppConfig.PACKS_BASE_URL` to `https://<project>.web.app/packs`.
3. Remove `composeResources/files/packs` from the app (and the copy step in `build_packs.py`) so the binary stays small.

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
- **Accessibility:** controls have labels, but the bench does not yet expose a text summary of its state.
- **The system font scale and reduced-motion setting are not read.**
- Lab positions follow `tools/make_labs.py`, which differs from `LABS.md` in a few holes (noted at the top of `LABS.md`).
