# WanadoLabs features in detail

The [README](../README.md) gives the short version. This page lists every feature and how to try it.

## Workshop artwork

| Electronics Bench | Electronics Workshop | PC Hardware Workshop | Puff-Puff, Your Lab Guide |
|:---:|:---:|:---:|:---:|
| <img src="../shared/src/commonMain/composeResources/files/illustrations/electronics-hero/scene.webp" width="190" alt="Electronics workshop hero illustration" /> | <img src="../assets/covers/electronics.png" width="190" alt="Electronics workshop cover" /> | <img src="../assets/covers/hardware.png" width="190" alt="PC Hardware workshop cover" /> | <img src="../shared/src/commonMain/composeResources/files/illustrations/puff-poses.png" width="190" alt="Puff-Puff lab guide expressions" /> |

## What's inside

- **Safety first, without a lecture.** Each workshop has a 2-minute **Chapter 0** safety lab (*Before you build*), suggested on Home before your first lab in that workshop but never forced. The bench itself behaves safely: in Electronics you lift the battery snap connector before changing the circuit, and in PC Hardware you shut down and unplug before touching a part. A refused change explains why and offers the safety lab. Chapter 0 adds no stars and never appears in challenges. See [SAFETY_UPDATE.md](SAFETY_UPDATE.md).
- **36 scored hands-on labs across two workshops (38 labs including Chapter 0):**
  - *Electronics* (20 scored labs across 4 chapters + Chapter 0):
    1. *Light an LED*: power the breadboard, trace connected holes, orient an LED, choose a resistor, add a switch, and build freehand.
    2. *Read and control*: read resistor colour bands, wire a push button, dim with a trimmer potentiometer, and compare series vs. parallel LEDs.
    3. *Measure and fix*: measure voltage, current (including moving the red lead between sockets), and continuity with a multimeter, and diagnose faults.
    4. *Mix colours*: read circuit diagrams and mix colours with an RGB LED.
  - *PC Hardware* (16 scored labs across 4 chapters + Chapter 0):
    1. *The brain and memory*: identify parts, seat the CPU, apply thermal paste and cooling, and install dual-channel memory in pairs.
    2. *Power and first boot*: fit and wire the PSU, install M.2 storage with its screw, and read motherboard debug lights (`CPU`, `DRAM`, `VGA`, `BOOT`).
    3. *The graphics card*: seat, power, and connect a GPU, size the power supply, and run a benchmark.
    4. *Build your own PC*: assemble a full PC from scratch, diagnose a mystery no-boot, and upgrade the GPU.
- **Real simulators, not a slideshow.** Circuits are solved live by a DC nodal solver (`CircuitSolver`), so a missing resistor really burns the LED, a reversed LED stays dark, and the multimeter shows what the circuit is actually doing (including blowing its fuse if mis-wired on current). In PC Hardware, `PcSim` walks the motherboard POST order, models CPU temperatures without paste/fan/cooler, checks PSU load (tripping after overload), and computes frame rates.
- **A workbench that behaves like one.** Parts can rest anywhere on the mat. The multimeter has a working dial (`OFF`, `V` on its 20 V range, `mA`, `CONT`, and a `2V` range), sockets for the red lead (`VΩ`, `mA`, `10A`, with the black lead in `COM`), movable probes, and a continuity beep. At the end of a lab, parts go back in their own drawers, as in a shared workshop.
- **Lab Studio.** Describe a lab in your own words and **WanadoLabs AI** writes it, with no setup: Claude, free with a daily limit, through a small Cloudflare Worker that keeps the Anthropic key off the app and out of the repository (source in `ai-proxy/`). WanadoLabs validates the lab with the same checker the bundled labs use and replays its solution on the simulator before you see it (problems go back to the AI to fix, with up to three tries in all), so every lab can be finished. Give it your own title, description, and picture (a photo from your device, or a cover drawn by Gemini through the same Worker), then save it to your account. **See an example** shows the whole flow from a recorded session.
- **Works offline.** Lab content ships in versioned packs bundled with the app; only new or updated packs are downloaded from Firebase Hosting.
- **Accounts are optional.** Every bundled lab works on the device without an account. Signing in keeps your stars, XP, level, scientific rank (*Apprentice* through *Science Legend*), daily streak, and the labs you create in Lab Studio.
- **Stars you earn.** Three stars for a lab finished with no hints and no mistakes, two for one or two combined, one for more. The result sheet explains why, and the first hint you open notes once that hints and mistakes lower a lab's stars.
- **Learning together.** Ranked or friendly **Challenges** on the same labs for 2 to 8 friends (ranked by labs finished, then stars, then total time); private **Leagues** with rounds run by their owner; and one **Library**, where *Explore* holds labs learners shared once a moderator approves them (with search, workshop chips, and a *Recent* or *Popular* sort), *Mine* holds every lab you made with its status, and *Saved* holds labs you kept. A bell shows unread activity, share links open directly into challenges, leagues, or labs (`/c/{token}`, `/l/{token}`, `/lab/{id}`), and learners can be reported or blocked. There is no server code: Firestore security rules validate every write. See [SOCIAL_BACKEND.md](SOCIAL_BACKEND.md).
- **Designed for every screen.** On a phone held upright, one column with a floating capsule navigation bar (*Home*, *Library*, *Challenges*, *Profile*) that stays put while pages change; turned sideways, the bar stays along the bottom, shorter, with each page's icon beside its name (as Material recommends for medium widths), and a lab's parts rack moves down the right side. On a desktop browser, a sidebar that can collapse to a rail and a right-hand rail. Pages preserve state and scroll position, and reduced motion, screen-reader labels, and haptics are supported.

## Key features and how to try them

| Feature | How to try it |
|---|---|
| **Offline Workshops & Bench Safety** | Disconnect network/Wi-Fi and open any bundled Electronics or PC Hardware lab. Try moving a part while the battery is clipped on or the PC mains is connected to see the safety guard intervene. |
| **Lab Studio (No-Key Example)** | Open **Lab Studio → See an example → Try it**. Demonstrates prompt → AI draft → lab check and solution replay → bench play, with no key. |
| **Lab Studio (WanadoLabs AI)** | In **Lab Studio**, enter a prompt (e.g., *"Make a lab where two LEDs in series look dim"*): WanadoLabs AI (Claude, free with a daily limit, no key) writes it. Edit its card, add a photo or tap **Draw one with AI** for a cover drawn by Gemini through the same Worker, and save to **Mine**. |
| **Challenges & Leagues** | Sign in from **Profile** and set up your profile → **Challenges → Challenge friends** (2–8 participants) or **Challenges → My leagues** → create a league and start rounds with your own scoring standings. |
| **Community Library & Moderation** | Open **Library → Explore** to search, filter by workshop with the chips, sort by *Recent* or *Popular*, play, **Save** (it then appears in **Saved**), or **Report lab**. From **Mine**, tap one of your labs to open it in Lab Studio, then **Submit to Explore** (a moderator, listed in `admins/{uid}`, approves it before it appears publicly). |
