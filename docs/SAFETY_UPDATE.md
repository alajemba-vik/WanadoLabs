# WanadoLabs: safety update and integration

## Status

Source-level candidate based on WanadoLabs(5).zip. The existing app is the source of truth.
This overlay does not include unrelated social feature changes.

The generators were executed successfully and their current output has been checked.
Kotlin/Compose compilation, ktfmt/Spotless, native rendering, real LabRunner solution replays,
Firebase deployment, and device interactions have not been verified in this environment.
Do not label the candidate submission-ready until these gates pass.

## Product behaviour

- Both workshops have an actual Chapter 0, "Before you build": Your first safe circuit and
  Prepare your PC bench. These are separate from the 20 electronics and 16 hardware scored labs.
- The safety lab is suggested, never forced. Opening any lab opens it; the bench's interlocks
  refuse unsafe changes in every lab. Home's first card suggests "Start with safety" before a
  learner's first lab in a workshop, with "Or jump into Lab 1" beside it. While a workshop's safety
  lab isn't done, a refusal in an ordinary lab (a workshop lab or the learner's own) offers it in
  the safety rail; it opens over the lab and "Back to your lab" returns there. Labs played for
  others (Community, challenges, rounds, reviews) offer no detour. A catalogue without a safety
  chapter still opens every lab. Finished from its card, a first safety lab leads on to Lab 1 and
  a revisit goes back to the workshop.
- Induction completion is a local per-device flag, reset with learning progress. It is not a
  server-verified qualification or a per-account attestation. Shared-device learners can revisit
  training; every simulated run is still subject to the same interlocks.
- The power strip reports the actual simulated state and offers shutdown, unplug and reconnect
  actions for PC Hardware. The PC mains connection is independent of the PSU rocker and case
  button. Electronics uses the existing physically movable battery snap connector.
- Unsafe changes are refused at LabRunner's action boundary. They do not award or deduct points.
  Existing operating controls and voltage measurements remain available when appropriate.
  The multimeter follows a real meter: while it is OFF or on volts its probes move freely on a
  live circuit; current and continuity are set up with the battery off, so on a live circuit
  their probes stay put and the dial doesn't turn to or from them while a probe touches the
  circuit; turning the dial to OFF is always allowed. A clipped battery stays refused while
  continuity probes touch the circuit. Warnings are localised, independent of Show Puff-Puff,
  and use an accessible live region; a warning shows until it is dealt with (the power state
  changes, an accepted move, a new step) or for at most 8 seconds. Puff-Puff's alarm pose
  supplements them when enabled.
- Undo (Lab options, or Ctrl/Cmd+Z on the bench) takes the last bench move back. It is refused
  with a word when the interlocks would refuse moving those parts by hand (the power is on).
- New safety induction artwork uses the original Puff-Puff guide and five separate sculptural
  equipment/achievement images. No human figures are used in these new assets.
- Lab Studio's prompt and recorded electronics example teach isolation. Old generated experiments
  with recorded solutions rejected by the new interlocks require regeneration or repair. The
  lab-opening check reports this in learner-facing language.

## Scientific boundaries

This is education using simulated low-voltage circuits and simulated computer hardware.
The induction explains appropriate eye protection, dry and clear work surfaces, ESD precautions,
the need to follow the actual manufacturer's residual-charge instructions, and not opening
power-supply enclosures. Ordinary gloves and an ESD strap are not electrical-shock protection.

There is no simulation of mains voltage, residual capacitor charge, ESD discharge, electrical
injury, lockout/tagout equipment, or physical PPE compliance. The PC shutdown action is a
simulation control, not an operating-system model. The two chapter-zero exercises require
physical simulated changes and a test/power-down sequence; they do not prove competence to
service real hardware. Existing fault-demonstration labs are simulation-only, and the thermal
failure example explicitly warns never to reproduce the uncooled-CPU experiment on real hardware.
No mandatory glove rule is introduced.

A generated plug illustration was rejected because its connector shapes were inconsistent.
The final artwork package uses only the five retained illustrations. The equipment images
are illustrations rather than wiring diagrams.

## Architecture

- `core/field/BenchSafety.kt` defines typed equipment-action and power contracts.
- `core/lab/SafetyGate.kt` owns run-local feedback and delegates to the field. LabRunner guards
  every authoritative learner mutation, including pin changes, placement, removal, controls and
  recovery. The core stays independent of Compose, Firestore and concrete workshop fields.
- `fields/electronics/ElectronicsSafety.kt` uses the real Nets connector state;
  `fields/hardware/HardwareSafety.kt` adds an external supply state which PcSim honours.
- `LabUi`, `LabSession`, `SafetyRail` and `SafetyIntroCard` integrate the UI with existing shared
  tokens, Glyphs, illustration loader and Puff-Puff motion. Existing reduced-motion support is
  reused; no independent new looping or video animation is introduced.
- `ProgressRepository` owns the induction flags. Chapter-zero metadata is outside
  `WorkshopInfo.chapters` and `Catalog.labs`; the public catalog lookup can still open a safety lab.
  Challenge generation and normal completion totals therefore exclude Chapter 0.
- The Firestore official-lab key and ranked challenge rules, and the mirrored Kotlin regex,
  exclude p0. Deploy these rules with the new client and packs.

## Content generation and versioning

`tools/safety_curriculum.py` applies explicit, per-lab safety changes to the authored curriculum,
rather than manually patching JSON. The new labs and revised solution sequences are generated
through the existing labkit and pack pipeline. The recorded Studio example is a separate bundled
recording, updated directly as that recording.

Pack version 2 is a new immutable version. Version 1 hosted files are retained; they are not
overwritten. The manifest now points to v2 and the bundled resources contain current packs.
Old challenge attempts pinned to v1 may not open in the current client, whose version lookup
uses the current manifest. This is a development-phase change; recreate test challenges and
regenerate incompatible development drafts rather than rewriting historic records. Do not delete
a deployed database or existing accounts automatically.

## Integration instructions

1. Inspect the manifest `SAFETY-OVERLAY-MANIFEST.json`. Compare with the local repo before
   replacing any changed file, because it may have newer work since the supplied snapshot.
2. Apply added/modified files. The archive is not the whole repository. Preserve all unrelated
   local source and backend work. The manifest's deletions are stale **bundled** v1 files only.
   Do not delete hosted v1 files.
3. From the project root regenerate the content:
   `python3 tools/make_labs.py`, `python3 tools/make_hardware_labs.py`,
   `python3 tools/build_packs.py`. The last command removes stale bundled versions.
4. Run the existing Spotless formatter/check, Android/JVM host tests and all common tests.
   Adapt any newer local changes to the new safety contracts. Do not weaken existing replay
   assertions to force a green build.
5. Run native Android/iOS and web compilation and capture actual screen renders. Check the
   increased toolbar height in landscape, the guide and tray geometry, accessibility text
   scaling, the touch targets and power feedback with the mascot disabled.
6. Replay **all** current official labs and every variant through the actual Kotlin
   `LabCheck.runSolution`. A structural Python sequence audit cannot prove these physics
   conditions. Fix any failure in the generator source, then regenerate, not in generated JSON.
7. Deploy Firestore rules and Firebase Hosting content together with the compatible app.
   Test the security rules with the existing emulator/rules suite. Do not expose the new
   content to an old build that cannot interpret `safety.power` or power commands.
8. Update the local CLAUDE.md or AGENTS.md to reflect these decisions if it exists. Neither
   file was present in the supplied ZIP. This safety document is the new architectural record.

## Verification performed in this environment

- Both authoring generators and the pack builder executed with exit code zero.
- 38 current lab files: 36 scored labs plus 2 safety inductions.
- 49 recorded variant sequences / 357 operations checked by a separate structural power-state
  audit. No prohibited structural operation was detected. This audit is not the numerical solver.
- All 54 active manifest file byte lengths and SHA-256 checksums verified.
- Every active hosted pack file matches its bundled counterpart.
- All changed Kotlin `Res.string` references resolve to a defined string name.
- Five retained raster files read successfully. No human figures in the new artwork.
- Source test additions include live-action refusal, PC standby versus mains isolation, induction
  flags, current pack version enumeration, and exclusion of Chapter 0 from ranked challenges.
  These tests were authored but have not been executed as Kotlin tests.

## Release gate scenarios

- Fresh device: Home suggests "Start with safety"; both it and "Or jump into Lab 1" open at once.
- In Lab 1 without the safety lab, make a refused change: the safety rail offers the safety lab;
  finish it and "Back to your lab" returns to Lab 1 as it was left; the offer is gone.
- Revisit a done safety lab from its card: it ends on "Back to workshop", without earning points.
- Opening a challenge, Studio draft, shared or community lab on a fresh device opens it directly.
- Electronics: try to move a live resistor or live connector lead; refuse. Disconnect cap,
  make the change, inspect, reconnect and test. Allow voltage probing, normal switch operation,
  push-button operation and potentiometer adjustment. Reject powered current/continuity edits.
- PC: while running, refuse moving RAM/GPU/CPU/cables, unplugging, or normal PSU rocker shutdown.
  Shut down, unplug, move parts, reconnect, and boot. An off-but-plugged PC is still refused.
- Run an intentional simulation fault safely, then repair with power isolated.
- Confirm the learning journey still totals 36, official stars remain scoped to those labs,
  and no p0 challenge or XP submission is permitted.
- Verify old dev drafts/pinned attempts show a recoverable error or are regenerated.
- Validate dark/light bench chrome, short landscape, native touch and web pointer cancellation.
- Verify the original Puff-Puff is used, no new human figures exist, all five new illustrations
  match the existing visual system, and reduced motion remains effective.

## Remaining limitations / decisions

- No native compilation or simulator replay certification in this environment.
- No separate physical unplug animation or simulated ESD-strap manipulation: power is an
  explicit virtual control, and PPE is taught through guidance and illustrations.
- No separate generated human or mascot character, and no inaccurate plug asset.
- `LabSession` and `LabRunner` are slightly above the project's approximate 400-line preference
  (429 and 424 lines at the source review). Safety rules themselves are separated into dedicated
  files. Run the local formatting gate and make any further responsibility-based splits only if
  they are safe.
- Safety lab completion is device-local and not a server-enforced safety certification.
- Public content moderation still needs actual scientific review. An engine-compatible replay
  does not establish real-world scientific accuracy or safety.
