#!/usr/bin/env python3
"""Writes the PC Hardware lab files, part texts and reactions, and adds the workshop to the catalog.

Run after tools/make_labs.py (which starts the catalog afresh), then tools/build_packs.py:
    python3 tools/make_labs.py && python3 tools/make_hardware_labs.py && python3 tools/build_packs.py
Each lab carries a "solution" block; the test suite replays it to prove the lab can be completed.
"""

from labkit import (
    CORE_DIR,
    NEXT,
    LabBook,
    all_of,
    answer,
    do,
    fact,
    fact_is,
    flip,
    goal,
    in_tray,
    joined,
    part,
    pick,
    pick_round,
    pick_step,
    pin,
    place,
    placed,
    predict,
    press,
    read_json,
    reaction,
    readout,
    say,
    status_is,
    status_reaction,
    toggle,
    variant,
    variants,
    write_json,
)

OVERVIEW = {"x": -48, "y": -8, "w": 154, "h": 166}
HARDWARE = LabBook("hardware", workspace={"type": "pc-case"}, overview=OVERVIEW)
lab = HARDWARE.add

TEMP = readout("pcmon", "cpu.temp", "Simulated CPU temperature")
FPS = readout("pcmon", "pc.fps", "Simulated game benchmark")
LOAD = readout("pcmon", "psu.load", "Estimated full-load power")

# ---------------------------------------------------------------- parts

MONITOR = part("monitor", "monitor")


def power_button(on: bool = False) -> dict:
    return part("pwr", "power", on=on)


def psu(part_id: str = "psu", watts: int = 650, on: bool = True, in_bay: bool = True) -> dict:
    props = {"watts": watts, "on": on}
    if in_bay:
        props["at"] = "PSU_BAY"
    return part(part_id, "psu", **props)


def cable(part_id: str, kind: str, a: str | None = None, b: str | None = None) -> dict:
    """A cable of one kind (atx24, eps8, gpu16, fp, fan, hdmi), with the sockets its ends are in."""
    props = {"kind": kind}
    if a:
        props["a"] = a
    if b:
        props["b"] = b
    return part(part_id, "cable", **props)


def gpu_card(part_id: str, name: str, watts: int, fps: int) -> dict:
    return part(part_id, "gpu", name=name, watts=watts, fps=fps)


C24 = cable("c24", "atx24", "PSU_24", "MB_24")
C8 = cable("c8", "eps8", "PSU_EPS", "MB_EPS")
FP = cable("fp", "fp", "CASE_FP", "F_PANEL")
HDMI_MB = cable("hdmi", "hdmi", "MON_HDMI", "MB_HDMI")
HDMI_GPU = cable("hdmi", "hdmi", "MON_HDMI", "GPU1_HDMI")
CPCIE = cable("cpcie", "gpu16", "PSU_PCIE", "GPU1_PWR")
CFAN = cable("cfan", "fan", "COOLER_FAN", "CPU_FAN")
CPU = part("cpu", "cpu", at="CPU")
PASTE = part("paste", "paste", at="PASTE")
COOLER = part("cooler", "cooler", at="COOLER")
RAM1 = part("ram1", "ram", gb=8, at="DIMM_A2")
RAM2 = part("ram2", "ram", gb=8, at="DIMM_B2")
SSD = part("ssd", "ssd", at="M2_1")
GPU = gpu_card("gpu", "RX-320", 320, 160) | {"at": "PCIE1"}


def test_bench(powered: bool) -> list[dict]:
    """A working "test bench": power, front panel, screen. Project 1 uses it so the learner can
    focus on the parts."""
    return [MONITOR, power_button(powered), psu(), C24, C8, FP, HDMI_MB]


BENCH = test_bench(True)
COOLING = [CPU, PASTE, COOLER, CFAN]
MEMORY = [RAM1, RAM2]
FULL_NO_GPU = BENCH + COOLING + MEMORY + [SSD]
FULL = (
    [MONITOR, power_button(True), psu(), C24, C8, FP, HDMI_GPU, CPCIE]
    + COOLING
    + MEMORY
    + [SSD, GPU]
)


def missing(name: str, *parts: dict) -> dict:
    """A variant where these preplaced parts are waiting in the tray instead."""
    return variant(
        name,
        [{**in_tray(spec), "tray": True} for spec in parts],
        remove=[spec["id"] for spec in parts],
    )


# ---------------------------------------------------------------- facts and actions

GOOD = "GOOD"
BOOTS = status_is("pc", "BOOTS")
PRESS = press("pwr")
"""Solution action: presses the case's power button."""


def presses_at_least(count: int = 1) -> dict:
    return fact("pwr.presses", min=count)


# Focus rectangles (x, y, w, h) in the case's millimetres.
FOCUS_CPU = (14, 6, 44, 44)
FOCUS_RAM = (56, 2, 34, 58)
FOCUS_BOARD_TOP = (-2, -4, 104, 64)
FOCUS_GPU = (-2, 56, 104, 60)
FOCUS_PSU = (10, 112, 96, 46)
FOCUS_FRONT = (-40, 40, 70, 90)

# ================================================================ Project 1: The brain and memory
lab(
    "p1",
    1,
    "Meet the parts",
    "identify",
    "A PC is a few big parts with clear jobs: the CPU thinks, RAM remembers for now, the SSD keeps files, the GPU draws, the PSU powers it all.",
    preplaced=[MONITOR, power_button()],
    tray=[in_tray(CPU), in_tray(RAM1), in_tray(GPU), in_tray(SSD), psu(in_bay=False, on=False)],
    steps=[
        say(
            "intro1",
            "This is an open PC case. The big board is the motherboard: every part plugs into it.",
            names=True,
        ),
        say("intro2", "Each part has one job. Let's meet them before we build."),
        pick_step(
            "find",
            "Find",
            "Find the parts.",
            [
                pick_round(
                    "Find the CPU, the computer's brain. It runs every instruction.", ["cpu"]
                ),
                pick_round(
                    "Now a stick of RAM: fast short-term memory that forgets when the power goes off.",
                    ["ram1"],
                ),
                pick_round(
                    "Find the SSD. It keeps your files and the operating system, even when the PC is off.",
                    ["ssd"],
                ),
                pick_round(
                    "Find the graphics card, the GPU. Thousands of tiny cores draw every frame on screen.",
                    ["gpu"],
                ),
                pick_round(
                    "Last one: the power supply. It turns wall power into the steady voltages the parts need.",
                    ["psu"],
                ),
            ],
        ),
    ],
    goal=goal("Five parts found"),
    hints=[
        "The CPU is the small square with a gold triangle in one corner.",
        "The graphics card is the long one with fans.",
    ],
    solution=[NEXT, NEXT, pick("cpu"), pick("ram1"), pick("ssd"), pick("gpu"), pick("psu")],
)

lab(
    "p1",
    2,
    "Seat the CPU",
    "build",
    "A CPU only fits one way: match its gold triangle to the mark on the socket.",
    preplaced=BENCH,
    tray=[part("cpu", "cpu", rot=True)],  # no readout: nothing to measure until lab 3
    reactions={
        status_reaction(
            "pc", "NO_RAM"
        ): "The CPU is in. The DRAM light means it is looking for memory next. That is the next lab."
    },
    steps=[
        say(
            "intro",
            "Someone has wired the power for you. In project 2 you will do that part yourself.",
        ),
        predict(
            "guess",
            "The CPU has a small gold triangle in one corner. Where should it go?",
            [
                "Over the gold mark on the socket",
                "Any corner, it is square",
                "Toward the memory slots",
            ],
            0,
            "Hundreds of tiny contacts must line up exactly, so the triangle must sit over the socket's mark.",
        ),
        do(
            "seat",
            "CPU",
            "Tap the CPU in the tray to turn it until its triangle is top-left, then drop it into the socket.",
            status_is("cpu", "SEATED"),
            FOCUS_CPU,
            "CPU",
        ),
    ],
    goal=goal("CPU seated", all_of(status_is("cpu", "SEATED"))),
    hints=[
        "Look at the socket: its gold triangle is in the top-left corner.",
        "Drag the CPU back to the tray, tap it once to turn it round, and place it again.",
    ],
    solution=[NEXT, answer(0), flip("cpu"), place("cpu", "CPU")],
)

lab(
    "p1",
    3,
    "Keep it cool",
    "measure",
    "A CPU turns its power into heat. Paste and a cooler with a running fan carry that heat away.",
    preplaced=test_bench(False) + [CPU] + MEMORY + [SSD],
    tray=[in_tray(PASTE), in_tray(COOLER), in_tray(CFAN)],
    instrument=TEMP,
    reactions={
        status_reaction(
            "pc", "OVERHEAT"
        ): "It hit {cpu.temp} °C and switched itself off to save the CPU. It needs a cooler."
    },
    steps=[
        say(
            "intro",
            "This PC has no cooler. In a real PC, temperature rises over seconds or minutes; this safe simulation fast-forwards that change so you can watch the reading and learn from it.",
            names=True,
        ),
        do(
            "try",
            "Power",
            "Press the power button, then check the simulated CPU temperature at the top of the bench.",
            presses_at_least(),
            FOCUS_FRONT,
        ),
        predict(
            "guess",
            "What is thermal paste for?",
            [
                "It fills tiny air gaps so heat flows into the cooler",
                "It glues the cooler down",
                "It conducts electricity to the CPU",
            ],
            0,
            "Metal surfaces look flat but have tiny bumps. Air in between blocks heat; paste fills those gaps.",
        ),
        do(
            "paste",
            "Paste",
            "Put a pea-sized dot of paste on the middle of the CPU.",
            placed("paste"),
            FOCUS_CPU,
            "PASTE",
        ),
        do(
            "cooler",
            "Cooler",
            "Now set the cooler on top of the CPU.",
            placed("cooler"),
            FOCUS_CPU,
            "COOLER",
        ),
        do(
            "fan",
            "Fan",
            "Plug the cooler's fan cable into the CPU_FAN header.",
            joined("COOLER_FAN", "CPU_FAN"),
            FOCUS_CPU,
            "CPU_FAN",
        ),
        do(
            "on",
            "Power",
            "Press the power button again and watch the temperature.",
            BOOTS,
            FOCUS_FRONT,
        ),
    ],
    goal=goal("Running cool", all_of(BOOTS, fact("cpu.temp", max=60))),
    whatIf="Lift the paste off (take the cooler off first), put the cooler back and see how hot it runs.",
    hints=[
        "Paste first, then the cooler, then the fan cable.",
        "The CPU_FAN header is the small plug just above the memory slots.",
    ],
    solution=[
        NEXT,
        PRESS,
        answer(0),
        place("paste", "PASTE"),
        place("cooler", "COOLER"),
        pin("cfan", "a", "COOLER_FAN"),
        pin("cfan", "b", "CPU_FAN"),
        PRESS,
    ],
)

lab(
    "p1",
    4,
    "Memory in pairs",
    "choose",
    "Two sticks in slots A2 and B2 run in dual channel: two paths to memory at once.",
    preplaced=test_bench(False) + COOLING + [SSD],
    tray=[in_tray(RAM1), in_tray(RAM2)],
    instrument=FPS,
    reactions={
        status_reaction("pc", "NO_RAM"): "",
        status_reaction("pc", "BOOTS"): "It boots. Check the RAM slots for speed.",
    },
    steps=[
        say(
            "intro",
            "RAM comes in pairs because the CPU has two memory channels, A and B. One stick per channel doubles the paths.",
        ),
        predict(
            "guess",
            "You have two sticks. Which two slots give dual channel the way the board's manual says?",
            ["A1 and A2", "A2 and B2", "B1 and B2"],
            1,
            "One stick in each channel. The manual picks A2 and B2 because they are wired best for speed.",
        ),
        do(
            "place",
            "RAM",
            "Push both sticks into the slots you chose. The light-grey slots are the ones to fill first.",
            all_of(placed("ram1"), placed("ram2")),
            FOCUS_RAM,
            "DIMM_A2",
        ),
        do("on", "Power", "Press the power button.", presses_at_least(), FOCUS_FRONT),
    ],
    goal=goal("Dual channel", all_of(status_is("ram", GOOD), BOOTS)),
    hints=[
        "A and B are the two channels. Each needs one stick.",
        "Use the light-grey slots: A2 and B2.",
    ],
    solution=[NEXT, answer(1), place("ram1", "DIMM_A2"), place("ram2", "DIMM_B2"), PRESS],
)

# ================================================================ Project 2: Power and first boot
NO_POWER = [MONITOR, power_button(), FP, HDMI_MB] + COOLING + MEMORY
lab(
    "p2",
    5,
    "Fit the power supply",
    "build",
    "The PSU feeds the board through the 24-pin cable and the CPU through its own 8-pin cable.",
    preplaced=NO_POWER,
    tray=[psu(on=False, in_bay=False), in_tray(C24), in_tray(C8)],
    reactions={reaction("board.power", GOOD): ""},
    steps=[
        say(
            "intro",
            "Now you wire the power yourself. The PSU sits in the bay at the bottom of the case.",
            names=True,
        ),
        do(
            "bay",
            "PSU",
            "Slide the power supply into the bay.",
            placed("psu"),
            FOCUS_PSU,
            "PSU_BAY",
        ),
        do(
            "atx",
            "24-pin",
            "Connect the wide 24-pin cable from the PSU to the board's right edge.",
            joined("PSU_24", "MB_24"),
            (10, 20, 96, 138),
            "MB_24",
        ),
        do(
            "eps",
            "8-pin",
            "Now the 8-pin CPU cable, up to the top-left corner of the board.",
            joined("PSU_EPS", "MB_EPS"),
            (-2, -4, 104, 162),
            "MB_EPS",
        ),
        do(
            "switch",
            "Switch",
            "Tap the PSU to flip its switch to I (on).",
            fact("psu.on", min=1),
            FOCUS_PSU,
        ),
    ],
    goal=goal("Standby power", all_of(fact_is("board.power", GOOD), fact("psu.on", min=1))),
    hints=[
        "Each cable only fits its own plug.",
        "The 8-pin plug is next to the CPU, in the top-left corner.",
    ],
    solution=[
        NEXT,
        place("psu", "PSU_BAY"),
        pin("c24", "a", "PSU_24"),
        pin("c24", "b", "MB_24"),
        pin("c8", "a", "PSU_EPS"),
        pin("c8", "b", "MB_EPS"),
        toggle("psu"),
    ],
)

lab(
    "p2",
    6,
    "First power-on",
    "predict",
    "The case button is just a switch on a cable: it only works once the front-panel cable reaches the board.",
    preplaced=[MONITOR, power_button(), psu(), C24, C8, HDMI_MB] + COOLING + MEMORY,
    tray=[in_tray(FP)],
    instrument=TEMP,
    reactions={
        status_reaction(
            "pc", "NO_BOOT"
        ): "It started and passed its checks! Now it is looking for a drive to start from."
    },
    steps=[
        predict(
            "guess",
            "The front-panel cable is not plugged in yet. What happens if you press the power button?",
            ["Nothing happens", "The PC turns on anyway", "The PSU blows a fuse"],
            0,
            "The button is only a switch on a thin cable. If the cable is not on the board, the board never hears it.",
        ),
        do("try", "Press", "Try it: press the power button.", presses_at_least(), FOCUS_FRONT),
        say("nothing", "Nothing. Now give the button a way to reach the board."),
        do(
            "fp",
            "Front panel",
            "Plug the front-panel cable into the F_PANEL header at the bottom-left of the board.",
            joined("CASE_FP", "F_PANEL"),
            FOCUS_FRONT,
            "F_PANEL",
        ),
        do("on", "Press", "Press the power button again.", presses_at_least(2), FOCUS_FRONT),
    ],
    goal=goal("It starts", all_of(status_is("pc", "NO_BOOT"))),
    goalSay="Press the power button to start it.",
    hints=[
        "F_PANEL is the tiny row of gold pins at the bottom-left of the board.",
        "After plugging it in, press the button once more.",
    ],
    solution=[answer(0), PRESS, NEXT, pin("fp", "b", "F_PANEL"), pin("fp", "a", "CASE_FP"), PRESS],
)

lab(
    "p2",
    7,
    "Give it storage",
    "build",
    "A PC needs a drive with an operating system to start from. A fast M.2 SSD plugs straight into the board.",
    preplaced=BENCH + COOLING + MEMORY,
    tray=[in_tray(SSD)],
    steps=[
        say(
            "intro",
            "It passes its checks, then stops: No boot drive found. There is nothing to start from.",
        ),
        do(
            "ssd",
            "SSD",
            "Slide the SSD into the M.2 slot just below the CPU.",
            placed("ssd"),
            FOCUS_BOARD_TOP,
            "M2_1",
        ),
    ],
    goal=goal("Desktop ready", all_of(BOOTS)),
    hints=["The M.2 slot is the short connector below the CPU, marked M.2."],
    solution=[NEXT, place("ssd", "M2_1")],
)

lab(
    "p2",
    8,
    "Read the debug lights",
    "fix",
    "When a PC will not start, the debug lights show which check failed: CPU, DRAM, VGA or BOOT.",
    preplaced=FULL_NO_GPU,
    tray=[],
    variants=[
        missing("no-memory", RAM1, RAM2),
        missing("no-cpu-power", C8),
        missing("no-drive", SSD),
        missing("fan-unplugged", CFAN),
    ],
    steps=[
        say(
            "intro",
            "This PC will not start properly. Find the lit debug light beside the 24-pin plug, or read the screen, and fix what it points to.",
        )
    ],
    goal=goal("Desktop ready", all_of(BOOTS)),
    goalSay="Find the fault and get it to the desktop.",
    hints=[
        "CPU light: the CPU or its 8-pin power. DRAM: memory. VGA: the screen. BOOT: the drive.",
        "If the screen shows a message, it is telling you exactly what is missing.",
        "The part you need is waiting in the tray.",
    ],
    solution=[
        variants(
            [NEXT, place("ram1", "DIMM_A2"), place("ram2", "DIMM_B2")],
            [NEXT, pin("c8", "a", "PSU_EPS"), pin("c8", "b", "MB_EPS")],
            [NEXT, place("ssd", "M2_1")],
            [NEXT, pin("cfan", "a", "COOLER_FAN"), pin("cfan", "b", "CPU_FAN")],
        )
    ],
)

# ================================================================ Project 3: The graphics card
lab(
    "p3",
    9,
    "Seat the graphics card",
    "build",
    "The top PCIe slot has 16 lanes straight to the CPU; that is where the graphics card goes.",
    preplaced=FULL_NO_GPU,
    tray=[in_tray(GPU)],
    reactions={
        status_reaction("pc", "NO_DISPLAY"): "",
        status_reaction(
            "gpu", "NO_POWER"
        ): "In its slot. It has no power cable yet; that is the next lab.",
    },
    steps=[
        say(
            "intro",
            "A GPU has thousands of small cores that all work at once. Games, video and AI all lean on it.",
            names=True,
        ),
        predict(
            "guess",
            "There are two long slots. Which one gives the card full speed?",
            ["The top one, nearest the CPU", "The bottom one", "Both are the same"],
            0,
            "They look alike, but the top slot is wired with 16 lanes to the CPU. The lower one only has 4.",
        ),
        do(
            "seat",
            "GPU",
            "Push the graphics card into the top PCIe x16 slot.",
            placed("gpu", ["PCIE1"]),
            FOCUS_GPU,
            "PCIE1",
        ),
    ],
    goal=goal("16 lanes", all_of(fact("gpu.lanes", min=16))),
    hints=["The slots are labelled on the board: PCIe x16 and PCIe x4."],
    solution=[NEXT, answer(0), place("gpu", "PCIE1")],
)

lab(
    "p3",
    10,
    "Feed the GPU",
    "predict",
    "A powerful graphics card needs its own PCIe power cable; the slot only gives 75 W.",
    preplaced=[spec for spec in FULL if spec is not CPCIE],
    tray=[in_tray(CPCIE)],
    instrument=FPS,
    steps=[
        predict(
            "guess",
            "The card is in its slot and the screen is plugged into it. Will it work yet?",
            ["No, it needs its own power cable", "Yes, the slot powers it", "Only at low settings"],
            0,
            "The slot only gives 75 W, and this card needs 320 W. The rest comes through its own power cable from the power supply.",
        ),
        do(
            "cable",
            "GPU power",
            "Plug the power cable into the top edge of the graphics card. Push it all the way in.",
            joined("PSU_PCIE", "GPU1_PWR"),
            (-2, 56, 104, 102),
            "GPU1_PWR",
        ),
    ],
    goal=goal("Card powered", all_of(status_is("gpu", GOOD), BOOTS)),
    hints=[
        "The PCIe cable starts at the left-hand socket on the PSU.",
        "The card's power socket is on its top edge, at the right.",
    ],
    solution=[answer(0), pin("cpcie", "a", "PSU_PCIE"), pin("cpcie", "b", "GPU1_PWR")],
)

lab(
    "p3",
    11,
    "No signal",
    "fix",
    "Once a PC has a graphics card, the screen plugs into the card, not the motherboard.",
    preplaced=[spec for spec in FULL if spec is not HDMI_GPU] + [HDMI_MB],
    tray=[],
    instrument=FPS,
    steps=[
        say(
            "intro",
            "Everything spins and the lights are on, but the screen says No signal. The VGA light is lit.",
        ),
        predict(
            "guess",
            "Where should the screen cable go now that there is a graphics card?",
            ["Into the graphics card's port", "The motherboard's port is fine", "Either one works"],
            0,
            "Once a graphics card is in, it's the one making the picture, so the screen plugs into the card.",
        ),
    ],
    goal=goal("Picture on screen", all_of(BOOTS)),
    goalSay="Move the screen cable to the right port.",
    hints=[
        "Follow the screen cable to where it ends on the board.",
        "The card's port is on its metal bracket, at the left edge.",
    ],
    solution=[NEXT, answer(0), pin("hdmi", "b", "GPU1_HDMI")],
)

lab(
    "p3",
    12,
    "Pick the power supply",
    "choose",
    "Add up what the parts draw and pick a PSU with some headroom, but not far more than you need.",
    preplaced=[spec for spec in FULL if spec["id"] != "psu"],
    tray=[
        psu("psu450", 450, in_bay=False),
        psu("psu650", 650, in_bay=False),
        psu("psu850", 850, in_bay=False),
    ],
    instrument=LOAD,
    steps=[
        say(
            "intro", "Add up the parts: CPU 125 W, graphics card 320 W, everything else about 50 W."
        ),
        predict(
            "guess",
            "That is about 495 W. Which power supply should you pick?",
            ["450 W", "650 W", "850 W"],
            1,
            "450 W is less than the parts need, so the PC would switch off. 650 W gives them what they need with some room to spare. 850 W works too, but it's more than you need.",
        ),
        do("fit", "PSU", "Fit the power supply you chose.", placed("psu"), FOCUS_PSU, "PSU_BAY"),
        do("on", "Power", "Press the power button.", presses_at_least(), FOCUS_FRONT),
    ],
    goal=goal("Right-sized PSU", all_of(status_is("psu", GOOD), BOOTS)),
    goalSay="Swap the power supply until it is the right size, then press the button.",
    hints=[
        "Aim for a power supply that's about two-thirds to most of the way used at full power.",
        "495 W out of 650 W is about 76%.",
    ],
    solution=[NEXT, answer(1), place("psu650", "PSU_BAY"), PRESS],
)

SLOW = (
    [
        MONITOR,
        power_button(True),
        psu(),
        C24,
        C8,
        FP,
        cable("hdmi", "hdmi", "MON_HDMI", "GPU2_HDMI"),
        cable("cpcie", "gpu16", "PSU_PCIE", "GPU2_PWR"),
    ]
    + COOLING
    + [dict(RAM1, at="DIMM_A1"), dict(RAM2, at="DIMM_A2"), SSD, dict(GPU, at="PCIE2")]
)
"""A complete PC with the card in the 4-lane slot and both sticks in channel A."""
lab(
    "p3",
    13,
    "Benchmark it",
    "tune",
    "Same parts, different slots: 16 lanes for the GPU and dual-channel memory make the same PC much faster.",
    preplaced=SLOW,
    tray=[],
    instrument=FPS,
    reactions={
        status_reaction("pc", "NO_DISPLAY"): "The card moved, so its cables need to follow it."
    },
    steps=[
        say(
            "intro",
            "This PC works, but the game benchmark is slow. Get it to 140 frames per second without buying anything.",
        ),
        predict(
            "guess",
            "What could be slowing it down?",
            ["The card is in the 4-lane slot", "The memory is in one channel", "Both of those"],
            2,
            "Both. The lower slot only has 4 lanes, and both sticks are in channel A.",
        ),
    ],
    goal=goal("140 FPS", all_of(BOOTS, fact("pc.fps", min=140))),
    goalSay="Rearrange the parts until the benchmark reads 140 FPS or more.",
    hints=[
        "Move the card to the top slot, then move its power and screen cables with it.",
        "Move one stick so there is one in A2 and one in B2.",
    ],
    solution=[
        NEXT,
        answer(2),
        place("gpu", "PCIE1"),
        pin("cpcie", "b", "GPU1_PWR"),
        pin("hdmi", "b", "GPU1_HDMI"),
        place("ram1", "DIMM_B2"),
    ],
)

# ================================================================ Project 4: Build your own PC
lab(
    "p4",
    14,
    "Build it yourself",
    "free",
    "You can build a working PC from a bare board: CPU, cooling, memory, storage, graphics, power, and the screen.",
    preplaced=[MONITOR, power_button()],
    tray=[
        in_tray(CPU),
        in_tray(PASTE),
        in_tray(COOLER),
        in_tray(CFAN),
        in_tray(RAM1),
        in_tray(RAM2),
        in_tray(SSD),
        in_tray(GPU),
        psu(in_bay=False),
        in_tray(C24),
        in_tray(C8),
        in_tray(CPCIE),
        in_tray(FP),
        in_tray(HDMI_GPU),
    ],
    instrument=FPS,
    steps=[
        say(
            "intro",
            "No steps this time. Build the whole PC and get it to 140 FPS. Tap me if you get stuck.",
        )
    ],
    goal=goal(
        "Full build at 140 FPS", all_of(BOOTS, fact("pc.fps", min=140), fact("cpu.temp", max=60))
    ),
    goalSay="Build the PC, then press the power button.",
    hints=[
        "Start on the board: CPU, paste, cooler and its fan cable.",
        "Memory in A2 and B2, the SSD below the CPU, the card in the top slot.",
        "Power: PSU in the bay, then the 24-pin, 8-pin and PCIe cables. Turn the PSU on.",
        "Front-panel cable to F_PANEL, screen cable to the card, then press the button.",
    ],
    solution=[
        NEXT,
        place("cpu", "CPU"),
        place("paste", "PASTE"),
        place("cooler", "COOLER"),
        pin("cfan", "a", "COOLER_FAN"),
        pin("cfan", "b", "CPU_FAN"),
        place("ram1", "DIMM_A2"),
        place("ram2", "DIMM_B2"),
        place("ssd", "M2_1"),
        place("gpu", "PCIE1"),
        place("psu", "PSU_BAY"),
        pin("c24", "a", "PSU_24"),
        pin("c24", "b", "MB_24"),
        pin("c8", "a", "PSU_EPS"),
        pin("c8", "b", "MB_EPS"),
        pin("cpcie", "a", "PSU_PCIE"),
        pin("cpcie", "b", "GPU1_PWR"),
        pin("fp", "a", "CASE_FP"),
        pin("fp", "b", "F_PANEL"),
        pin("hdmi", "a", "MON_HDMI"),
        pin("hdmi", "b", "GPU1_HDMI"),
        PRESS,
    ],
)

lab(
    "p4",
    15,
    "Mystery no-boot",
    "fix",
    "Check a PC in order, the way it checks itself: power, CPU, memory, display, drive.",
    preplaced=FULL,
    tray=[],
    instrument=FPS,
    variants=[
        missing("no-cpu-power", C8),
        variant("loose-gpu-cable", [cable("cpcie", "gpu16", "PSU_PCIE")], remove=["cpcie"]),
        variant("wrong-screen-port", [HDMI_MB], remove=["hdmi"]),
        variant("psu-off", [psu(on=False), power_button()], remove=["psu", "pwr"]),
        missing("no-memory", RAM1, RAM2),
    ],
    steps=[
        say(
            "intro",
            "A friend built this PC and it will not get to the desktop. One thing is wrong. Find it.",
        )
    ],
    goal=goal("Desktop ready", all_of(BOOTS)),
    goalSay="Find the fault and get it to the desktop.",
    hints=[
        "Is anything happening at all? If not, start at the power supply.",
        "Look at the debug lights and the screen.",
        "Follow every cable from end to end. One may be plugged in at only one end.",
    ],
    solution=[
        variants(
            [NEXT, pin("c8", "a", "PSU_EPS"), pin("c8", "b", "MB_EPS")],
            [NEXT, pin("cpcie", "b", "GPU1_PWR")],
            [NEXT, pin("hdmi", "b", "GPU1_HDMI")],
            [NEXT, toggle("psu"), PRESS],
            [NEXT, place("ram1", "DIMM_A2"), place("ram2", "DIMM_B2")],
        )
    ],
)

lab(
    "p4",
    16,
    "Upgrade the graphics card",
    "choose",
    "The best upgrade is the one that meets your goal and still fits your power supply.",
    preplaced=[spec for spec in FULL if spec["id"] != "gpu"],
    tray=[
        gpu_card("gpu160", "RX-160", 160, 90),
        gpu_card("gpu320", "RX-320", 320, 160),
        gpu_card("gpu450", "RX-450", 450, 210),
    ],
    instrument=FPS,
    reactions={
        status_reaction(
            "psu", "TIGHT"
        ): "It runs, but {psu.draw} W is close to the 650 W limit. Under a long game it could shut off."
    },
    steps=[
        say(
            "intro",
            "Your PSU is 650 W and you want at least 140 FPS. The CPU and the rest use 175 W.",
        ),
        predict(
            "guess",
            "Which card should you buy?",
            ["RX-160: 160 W, 90 FPS", "RX-320: 320 W, 160 FPS", "RX-450: 450 W, 210 FPS"],
            1,
            "The RX-160 is too slow. The RX-450 would push the PSU to about 96%. The RX-320 hits the goal at about 76%.",
        ),
        do(
            "fit",
            "GPU",
            "Fit the card you chose in the top slot. Its cables are waiting for it.",
            placed("gpu"),
            FOCUS_GPU,
            "PCIE1",
        ),
    ],
    goal=goal(
        "140 FPS with headroom", all_of(BOOTS, fact("pc.fps", min=140), status_is("psu", GOOD))
    ),
    goalSay="Try the cards until you hit 140 FPS with the PSU load in the green.",
    hints=[
        "Watch two things: the FPS number and how hard the power supply is working.",
        "Leave the power supply some breathing room. When you shop for real, check the card's recommended power supply too.",
    ],
    solution=[NEXT, answer(1), place("gpu320", "PCIE1")],
)

# ---------------------------------------------------------------- catalog, part texts and reactions
PROJECTS = [
    (
        "p1",
        "The brain and memory",
        "Meet the parts, seat the CPU, keep it cool and fit memory in pairs.",
    ),
    (
        "p2",
        "Power and first boot",
        "Wire the power supply, press the button and read the debug lights.",
    ),
    ("p3", "The graphics card", "Fit, power and connect a GPU, size the PSU and benchmark it."),
    (
        "p4",
        "Build your own PC",
        "Build a whole PC yourself, find a mystery fault and pick an upgrade.",
    ),
]

PARTS = {
    # The motherboard reuses the "breadboard" part type: it is the workspace every part plugs into.
    "breadboard": (
        "Motherboard",
        "The main board. Every part plugs into it, and it carries power and data between them.",
        "The motherboard is a large printed circuit board with copper tracks connecting a socket for the CPU, slots for memory and expansion cards, a slot for an M.2 drive, and headers for power, fans and the case's buttons. It also holds the firmware that runs the power-on checks, called POST, before the operating system starts. This board has four debug lights, CPU, DRAM, VGA and BOOT: if it gets stuck, the light for the check that failed stays on.",
    ),
    "cpu": (
        "CPU",
        "The processor: the computer's brain. It runs every instruction.",
        "The central processing unit carries out the instructions of every program, billions of times a second. Under its metal lid is a silicon chip with billions of transistors. Underneath are hundreds of tiny contacts that must line up with the socket exactly, which is why there is a gold triangle in one corner: it goes over the matching mark on the socket. A CPU turns almost all of the power it uses into heat, so it always needs a cooler.",
    ),
    "paste": (
        "Thermal paste",
        "Fills the tiny air gaps between the CPU and the cooler so heat can flow.",
        "Two metal surfaces that look flat still have tiny gaps between them, and trapped air is bad at moving heat. Thermal paste fills those gaps so heat can flow from the CPU into the cooler. Some coolers come with paste already on, so check the instructions before adding more.",
    ),
    "cooler": (
        "CPU cooler",
        "Carries heat away from the CPU and blows it into the air.",
        "The CPU gets hot fast. The cooler's metal base soaks up that heat, its thin fins spread it out, and the fan blows it away. The fan plugs into CPU_FAN so the motherboard can check it's spinning. Without a cooler, a CPU slows itself down or switches off to protect itself.",
    ),
    "ram": (
        "RAM stick",
        "Fast short-term memory. It holds what the CPU is working on and forgets when the power goes off.",
        "Random-access memory holds the programs and data the CPU is using right now, because reading from it is far faster than reading from a drive. Its contents vanish when the power goes off. The CPU talks to memory over two channels, A and B. One stick in each channel lets it use both at once, which is called dual channel. The board's manual says which slots to fill first, usually A2 and B2, because they are wired for the best signal.",
    ),
    "gpu": (
        "Graphics card",
        "The GPU: thousands of small cores that draw every frame on screen at once.",
        "A graphics card has thousands of small cores working at the same time, perfect for drawing every frame of a game. On this board the top slot has 16 lanes, the fast lanes to the CPU, and the lower one only has 4, even though they look the same. Powerful cards need their own power cable, and the screen plugs into the card.",
    ),
    "ssd": (
        "M.2 SSD",
        "Long-term storage. It keeps the operating system and your files when the power is off.",
        "A solid-state drive stores data on flash memory chips, with no moving parts. The M.2 type is a small card that plugs straight into a slot on the motherboard and is held down by one screw, so it needs no cables. The PC needs a drive with an operating system on it to start: without one, it passes its checks and then stops with a message saying no boot drive was found.",
    ),
    "psu": (
        "Power supply",
        "Turns mains power into the steady low voltages the parts need.",
        "The power supply turns electricity from the wall into the steady, low voltages the parts need. Its watts tell you the most it can give. The PC only takes what it needs, but parts can briefly spike, so pick one with room to spare. Only use the cables that came with your power supply.",
    ),
    "cable": (
        "Cable",
        "Carries power or signal between two connectors. Each kind only fits its own plug.",
        "The wide 24-pin cable powers the motherboard, and the 8-pin cable powers the CPU. Some cables look alike but are wired differently, so read the labels. A plug that's the right one slides in easily, so never force it. Always switch off and unplug the PC before touching the cables inside.",
    ),
    "monitor": (
        "Monitor",
        "Shows the picture. It only gets one if its cable goes to the right port.",
        "The monitor shows whatever arrives through its display cable. If nothing arrives it says No signal, which can mean the PC is off, it failed its checks before the graphics started, or the cable is plugged into the wrong port. Before the operating system loads, the screen also shows messages from the motherboard, such as a missing boot drive or a fan error.",
    ),
    "power": (
        "Power button",
        "A switch on the front of the case. It tells the board to start.",
        "The power button does not carry the PC's power itself. It is a small switch whose thin cable plugs into the F_PANEL header on the motherboard. Pressing it briefly joins two pins, which tells the board to start the power supply and begin its checks. If the front-panel cable is not plugged in, pressing the button does nothing at all.",
    ),
}
"""Part type → (name, short text, long text)."""

REACTIONS = {
    status_reaction(
        "pc", "NO_CPU_POWER"
    ): "The CPU light is on: the CPU has no power. The 8-pin CPU cable goes in the top-left corner.",
    status_reaction("pc", "NO_CPU"): "The CPU light is on. There is no CPU seated in the socket.",
    status_reaction(
        "cpu", "ROTATED"
    ): "The gold triangles don't line up, so the contacts can't meet. Take it out, tap it to turn it, and try again.",
    status_reaction(
        "pc", "NO_RAM"
    ): "The DRAM light is on: no memory found. The CPU needs RAM to work with.",
    status_reaction(
        "pc", "OVERHEAT"
    ): "It hit {cpu.temp} °C and switched off to protect the CPU. It needs a cooler.",
    status_reaction(
        "pc", "FAN_ERROR"
    ): "CPU fan error! The cooler's fan cable is not plugged into the CPU_FAN header.",
    status_reaction(
        "pc", "NO_DISPLAY"
    ): "The PC is running but the screen gets no picture. Check where the screen cable goes, and that the graphics card has power.",
    status_reaction(
        "gpu", "NO_POWER"
    ): "The graphics card has no power cable. The slot alone cannot feed it.",
    status_reaction(
        "gpu", "SLOW"
    ): "The card is in the lower slot, which only has 4 lanes. The top slot has 16.",
    status_reaction(
        "pc", "SHUTDOWN"
    ): "It switched off under load. The parts draw {psu.draw} W, more than this {psu.watts} W supply can give.",
    status_reaction(
        "pc", "NO_BOOT"
    ): "It started, but found nothing to boot from. It needs a drive with an operating system.",
    status_reaction("pc", "BOOTS"): "It boots! Desktop ready.",
    status_reaction(
        "psu", "OVERSIZED"
    ): "That works, but it's much bigger than this PC needs. The 650 W one would do the job.",
    status_reaction(
        "psu", "TIGHT"
    ): "It runs, but the supply is close to its limit. A little more headroom is safer.",
    status_reaction(
        "ram", "SINGLE"
    ): "Both sticks are in one channel, so memory only has one path. Put one in A2 and one in B2.",
    status_reaction(
        "ram", "DUAL_OK"
    ): "That is dual channel, but the manual says A2 and B2 first. They are wired for the best signal.",
}
"""What Puff-Puff says in every hardware lab; a lab's own `reactions` override these."""


def check_activities_alternate(labs: list[dict]) -> None:
    """Two labs in a row never share an activity, so the path keeps changing pace."""
    for previous, current in zip(labs, labs[1:]):
        assert (
            previous["activity"] != current["activity"]
        ), f"labs {previous['order']} and {current['order']} share an activity"


def add_to_catalog() -> None:
    """Replaces the hardware entry in the catalog make_labs.py wrote, keeping the other workshops."""
    catalog_path = CORE_DIR / "catalog.json"
    catalog = read_json(catalog_path)
    entry = HARDWARE.catalog_entry(
        "PC Hardware",
        "Build a real PC part by part: CPU, memory, power and a graphics card.",
        PROJECTS,
    )
    catalog["fields"] = [field for field in catalog["fields"] if field["id"] != HARDWARE.field] + [
        entry
    ]
    write_json(catalog_path, catalog)


def main() -> None:
    HARDWARE.write_labs()
    check_activities_alternate(HARDWARE.labs)
    print(f"wrote {len(HARDWARE.labs)} hardware labs")

    add_to_catalog()

    parts_dir = HARDWARE.parts_dir()
    part_texts = {
        part_type: {"name": name, "short": short, "long": long_text, "cutaway": ""}
        for part_type, (name, short, long_text) in PARTS.items()
    }
    write_json(parts_dir / "parts.json", part_texts)
    write_json(parts_dir / "reactions.json", REACTIONS)
    print(f"wrote hardware catalog entry, {len(PARTS)} part texts and {len(REACTIONS)} reactions")


if __name__ == "__main__":
    main()
