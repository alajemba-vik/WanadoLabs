#!/usr/bin/env python3
"""Writes the PC Hardware lab files, part texts and reactions, and adds the workshop to the catalog.

Run after tools/make_labs.py (which starts the catalog afresh), then tools/build_packs.py:
    python3 tools/make_labs.py && python3 tools/make_hardware_labs.py && python3 tools/build_packs.py
Each lab carries a "solution" block; the test suite replays it to prove the lab can be completed.
"""

from labkit import (
    CORE_DIR,
    FROM_TRAY,
    IN_TRAY,
    NEXT,
    PARTS_TRAY,
    TURN_ROUND,
    LabBook,
    all_of,
    answer,
    do,
    drag_from_tray,
    fact,
    fact_is,
    flip,
    goal,
    hinted,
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
    run_from_tray,
    say,
    status_is,
    status_reaction,
    toggle,
    variant,
    variants,
    write_json,
    stage_pack_versions,
)
from safety_curriculum import hardware as add_safety_curriculum

# The whole desk: the monitor on the left, the case on its side on the right. An upright phone
# frames only the case (the renderer's narrowViewBounds); the monitor is a pan away.
OVERVIEW = {"x": -218, "y": -10, "w": 342, "h": 172}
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


# ---------------------------------------------------------------- words for the case
# Names as the bench prints them: on the board ("CPU_FAN", "24-PIN"), on the case ("POWER",
# "PSU BAY") and under each part in the parts tray ("24-pin power cable").

POWER_BUTTON = "the POWER button on the case's front panel, at the right"
PRESS_POWER = f"Tap {POWER_BUTTON}."
PSU_BAY_RING = "the glowing ring in the dashed PSU BAY outline at the bottom of the case"
TOP_SLOT = "the top slot, labelled PCIe x16"
GPU_POWER_CABLE = "16-pin GPU power cable"
GPU_POWER_SOCKET = "power socket on the graphics card's top edge, at the right"
GPU_DISPLAY_PORT = "the graphics card's port, on its bracket at the back of the case"

# Focus rectangles (x, y, w, h) in the case's millimetres.
FOCUS_CPU = (14, 6, 44, 44)
FOCUS_RAM = (56, 2, 34, 58)
FOCUS_BOARD_TOP = (-2, -4, 104, 64)
FOCUS_GPU = (-8, 56, 110, 60)
FOCUS_PSU = (10, 112, 96, 46)
FOCUS_FRONT = (58, 40, 66, 90)
# The display cable's run: from under the monitor, across the desk, into the case's back panel.
FOCUS_DISPLAY = (-60, 30, 160, 96)

# ================================================================ Project 1: The brain and memory
lab(
    "p1",
    1,
    "Meet the parts",
    "identify",
    "A PC is a few big parts, each with one job: the CPU thinks, RAM holds what it is working on, the SSD keeps your files, the graphics card draws the picture and the power supply feeds them all.",
    preplaced=[MONITOR, power_button()],
    tray=[in_tray(CPU), in_tray(RAM1), in_tray(GPU), in_tray(SSD), psu(in_bay=False, on=False)],
    hideValues=True,
    steps=[
        say(
            "intro1",
            "This is an open PC case. The big board inside is the motherboard: every part plugs into it.",
        ),
        say("intro2", "Each part has one job, and they all wait in the parts tray. Let's meet them before we build."),
        pick_step(
            "find",
            "Find",
            "Tap each part in the parts tray as it is described.",
            [
                pick_round(
                    "Tap the CPU in the parts tray. It is the computer's brain: it runs every instruction.", ["cpu"]
                ),
                pick_round(
                    "Now tap a stick of RAM: fast short-term memory that forgets everything when the power goes off.",
                    ["ram1"],
                ),
                pick_round(
                    "Tap the SSD, the drive. It keeps your files and the operating system (like Windows), even when the PC is off.",
                    ["ssd"],
                ),
                pick_round(
                    "Tap the graphics card, also called the GPU. Thousands of tiny cores in it draw every frame on the screen.",
                    ["gpu"],
                ),
                pick_round(
                    "Last one: tap the power supply (PSU). It turns power from the wall socket into the steady voltages the parts need.",
                    ["psu"],
                ),
            ],
        ),
    ],
    goal=goal("Five parts found"),
    hints=[
        f"Every part waits {IN_TRAY}, unnamed for now. The CPU is the small square with a gold triangle in one corner. The graphics card is the long one with fans.",
        "The RAM stick is long and thin with a row of chips. The SSD is a small flat card. The power supply is the big box with a fan.",
    ],
    solution=[NEXT, NEXT, pick("cpu"), pick("ram1"), pick("ssd"), pick("gpu"), pick("psu")],
)

lab(
    "p1",
    2,
    "Seat the CPU",
    "build",
    "The CPU only fits one way: match its gold triangle to the gold mark on its socket, the square on the motherboard.",
    preplaced=BENCH,
    tray=[part("cpu", "cpu", rot=True)],  # no readout: nothing to measure until lab 3
    reactions={
        status_reaction(
            "pc", "NO_RAM"
        ): "The CPU is in. The light marked DRAM on the board means it is looking for memory (RAM) next. That is the next lab."
    },
    steps=[
        say(
            "intro",
            "The CPU, the computer's brain, waits in the parts tray. Someone has wired the power for you; you will do that yourself in the next chapter, Power and first boot.",
        ),
        predict(
            "guess",
            "Guess first, don't move anything yet. The CPU has a small gold triangle in one corner. Where should that corner go?",
            [
                "Over the gold mark on the CPU socket",
                "Any corner, it is square",
                "Toward the memory slots",
            ],
            0,
            "Hundreds of tiny contacts must line up exactly, so the triangle must sit over the socket's mark.",
            point_at="CPU",
        ),
        do(
            "seat",
            "CPU",
            f"Tap the CPU {IN_TRAY} to turn it until its gold triangle is top-left. Then drag it onto the square socket on the motherboard.",
            status_is("cpu", "SEATED"),
            FOCUS_CPU,
            "CPU",
            hints=[
                f"The socket's gold mark is in its top-left corner. Tap the CPU {IN_TRAY} until its gold triangle is top-left too.",
                f"Then drag it onto the glowing ring on the CPU socket. If it went in turned, {TURN_ROUND}.",
            ],
        ),
    ],
    goal=goal("CPU seated", all_of(status_is("cpu", "SEATED"))),
    hints=[],
    solution=[NEXT, answer(0), flip("cpu"), place("cpu", "CPU")],
)

lab(
    "p1",
    3,
    "Keep it cool",
    "measure",
    "A CPU turns its power into heat. Thermal paste and a cooler with a spinning fan carry that heat away.",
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
            "This PC has no cooler on its CPU. A real one heats up over seconds or minutes; here it is sped up so you can watch the temperature.",
            names=True,
        ),
        do(
            "try",
            "Power",
            "Tap the POWER button on the case, then watch the CPU temperature in the readings panel.",
            presses_at_least(),
            FOCUS_FRONT,
            hints=[f"{PRESS_POWER} Then watch the CPU temperature in the readings panel."],
        ),
        predict(
            "guess",
            "Guess first: what is thermal paste, the grey paste in the syringe in the parts tray, for?",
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
            "Drag the thermal paste from the parts tray onto the middle of the CPU. It leaves a pea-sized dot there, ready for the cooler.",
            status_is("paste", GOOD),
            FOCUS_CPU,
            "PASTE",
            hints=[drag_from_tray("thermal paste", "onto the glowing ring in the middle of the CPU")],
        ),
        do(
            "cooler",
            "Cooler",
            "Now drag the CPU cooler, the block with a fan, from the parts tray onto the CPU, over the paste.",
            status_is("cooler", GOOD),
            FOCUS_CPU,
            "COOLER",
            hints=[drag_from_tray("CPU cooler", "onto the glowing ring over the CPU, on top of the paste")],
        ),
        do(
            "fan",
            "Fan",
            "The fan needs power. Take the fan cable from the parts tray: one end goes on the cooler's fan, the other on the pins labelled CPU_FAN at the top of the board.",
            joined("COOLER_FAN", "CPU_FAN"),
            FOCUS_CPU,
            "CPU_FAN",
            hints=[
                run_from_tray(
                    "fan cable",
                    "the fan on the cooler",
                    "the glowing CPU_FAN header, on the board's top edge between the CPU and the memory slots",
                )
            ],
        ),
        do(
            "on",
            "Power",
            "Tap the POWER button again and watch the temperature.",
            BOOTS,
            FOCUS_FRONT,
            hints=[f"{PRESS_POWER} Then watch the CPU temperature in the readings panel."],
        ),
    ],
    goal=goal("Running cool", all_of(BOOTS, fact("cpu.temp", max=60))),
    whatIf="Try this: drag the cooler off (the paste comes away with it), put the cooler back without paste and see how hot it runs.",
    hints=[],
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
    "Two RAM sticks in the slots labelled A2 and B2 run in dual channel: two paths to memory at once.",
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
            "RAM, the computer's short-term memory, comes in pairs. The CPU has two paths to memory, called channels A and B. One stick in each channel uses both paths.",
        ),
        predict(
            "guess",
            "Guess first, don't move anything yet. Right of the CPU are four long slots, labelled A1, A2, B1 and B2. Which two should your two sticks go in?",
            ["A1 and A2", "A2 and B2", "B1 and B2"],
            1,
            "One stick in each channel. The manual picks A2 and B2 because they are wired best for speed.",
            hints=[
                "The letter of a slot's name is its channel: A1 and A2 are channel A, B1 and B2 are channel B. Dual channel needs one stick in each."
            ],
        ),
        do(
            "place",
            "RAM",
            "Drag both RAM sticks from the parts tray into A2 and B2, the two light-grey slots. The board fills those first.",
            all_of(placed("ram1"), placed("ram2")),
            FOCUS_RAM,
            "DIMM_A2",
            hints=[
                f"Drag each 8 GB RAM stick {FROM_TRAY} into a light-grey slot: one into the glowing A2 slot and one into B2."
            ],
        ),
        predict(
            "compare",
            "Guess: which moves data faster, one 16 GB stick or two 8 GB sticks in A2 and B2?",
            ["One 16 GB stick", "Two 8 GB sticks"],
            1,
            "Two sticks use dual channel: two paths carry data between the CPU and memory.",
        ),
        do(
            "on",
            "Power",
            "Press the power button.",
            presses_at_least(),
            FOCUS_FRONT,
            hints=[PRESS_POWER],
        ),
    ],
    goal=goal("Dual channel", all_of(status_is("ram", GOOD), BOOTS)),
    hints=[
        "Both sticks must sit in the light-grey slots, A2 and B2. Drag a stick to move it, then press the POWER button again.",
    ],
    solution=[NEXT, answer(1), place("ram1", "DIMM_A2"), place("ram2", "DIMM_B2"), answer(1), PRESS],
)

# ================================================================ Project 2: Power and first boot
NO_POWER = [MONITOR, power_button(), FP, HDMI_MB] + COOLING + MEMORY
lab(
    "p2",
    5,
    "Fit the power supply",
    "build",
    "The power supply (PSU) feeds the motherboard through a wide 24-pin cable and the CPU through its own 8-pin cable.",
    preplaced=NO_POWER,
    tray=[psu(on=False, in_bay=False), in_tray(C24), in_tray(C8)],
    reactions={reaction("board.power", GOOD): "", status_reaction("psu", "OVERSIZED"): ""},
    steps=[
        say(
            "intro",
            "Now you wire the power yourself. The PSU, the power supply box, goes in the dashed PSU BAY outline at the bottom of the case.",
            names=True,
        ),
        do(
            "bay",
            "PSU",
            "Drag the 650 W power supply from the parts tray into the PSU BAY.",
            placed("psu"),
            FOCUS_PSU,
            "PSU_BAY",
            hints=[drag_from_tray("650 W power supply", f"into {PSU_BAY_RING}")],
        ),
        do(
            "atx",
            "24-pin",
            "Take the wide 24-pin power cable from the parts tray. One end goes on top of the power supply, the other in the socket labelled 24-PIN on the board's right edge.",
            joined("PSU_24", "MB_24"),
            (10, 20, 96, 138),
            "MB_24",
            hints=[
                run_from_tray(
                    "24-pin power cable",
                    "the right-hand socket on top of the power supply",
                    "the glowing 24-PIN header on the board's right edge",
                )
            ],
        ),
        do(
            "eps",
            "8-pin",
            "Now the 8-pin CPU power cable: one end on top of the power supply, the other in the socket labelled CPU 8-PIN, in the board's top-left corner.",
            joined("PSU_EPS", "MB_EPS"),
            (-2, -4, 104, 162),
            "MB_EPS",
            hints=[
                run_from_tray(
                    "8-pin CPU power cable",
                    "the middle socket on top of the power supply",
                    "the glowing CPU 8-PIN header in the board's top-left corner",
                )
            ],
        ),
        do(
            "switch",
            "Switch",
            "Tap the power supply in its bay to flip its switch from O (off) to I (on).",
            fact("psu.on", min=1),
            FOCUS_PSU,
            hints=["The switch is on the power supply itself, not the case. Tap the power supply once."],
        ),
    ],
    goal=goal("Standby power", all_of(fact_is("board.power", GOOD), fact("psu.on", min=1))),
    hints=[],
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
    "The case's POWER button is just a switch on a cable: it only works once the front-panel cable reaches the board.",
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
            "Guess first, don't press anything yet. The front-panel cable joins the case's POWER button to the board, and it is not plugged in. What happens if you press POWER?",
            ["Nothing happens", "The PC turns on anyway", "The PSU blows a fuse"],
            0,
            "The button is only a switch on a thin cable. If the cable is not on the board, the board never hears it.",
            point_at="F_PANEL",
        ),
        do(
            "try",
            "Press",
            "Now try it: tap the POWER button on the case.",
            presses_at_least(),
            FOCUS_FRONT,
            hints=[PRESS_POWER],
        ),
        say("nothing", "Nothing happened. Now give the button a way to reach the board."),
        do(
            "fp",
            "Front panel",
            "Plug the front-panel cable from the parts tray into the case's front panel and into the pins labelled F_PANEL, at the bottom-right of the board.",
            joined("CASE_FP", "F_PANEL"),
            FOCUS_FRONT,
            "F_PANEL",
            hints=[
                run_from_tray(
                    "front-panel cable",
                    "the round socket low on the case's front panel",
                    "the glowing F_PANEL pins at the bottom-right of the board",
                )
            ],
        ),
        do(
            "on",
            "Press",
            "Tap the POWER button again.",
            presses_at_least(2),
            FOCUS_FRONT,
            hints=[f"Tap {POWER_BUTTON} once more."],
        ),
    ],
    goal=goal("It starts", all_of(status_is("pc", "NO_BOOT"))),
    goalSay="Tap the POWER button on the case to start it.",
    hints=[],
    solution=[answer(0), PRESS, NEXT, pin("fp", "b", "F_PANEL"), pin("fp", "a", "CASE_FP"), PRESS],
)

lab(
    "p2",
    7,
    "Give it storage",
    "build",
    "A PC needs a drive with an operating system (like Windows) to start from. An M.2 SSD, a small, fast, flat drive, plugs straight into the board.",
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
            "Drag the M.2 SSD from the parts tray into the slot labelled M.2, just below the CPU.",
            placed("ssd"),
            FOCUS_BOARD_TOP,
            "M2_1",
            hints=[drag_from_tray("M.2 SSD", "into the glowing slot marked M.2, just below the CPU")],
        ),
        pick_step(
            "fasten",
            "Screw",
            "Screw the SSD down.",
            [
                pick_round(
                    "Tap the end of the SSD to fasten it with its M.2 screw. The screw holds it flat, and it is tiny and easy to lose!",
                    ["ssd"],
                )
            ],
        ),
    ],
    goal=goal("Desktop ready", all_of(BOOTS)),
    hints=[],
    solution=[NEXT, place("ssd", "M2_1"), pick("ssd")],
)

lab(
    "p2",
    8,
    "Read the debug lights",
    "fix",
    "When a PC will not start, the four debug lights on the board show which check failed: CPU, DRAM (memory), VGA (graphics) or BOOT (drive).",
    preplaced=FULL_NO_GPU,
    tray=[],
    variants=[
        missing("no-memory", RAM1, RAM2),
        missing("no-cpu-power", C8),
        missing("no-drive", SSD),
        # The fan cable hangs off the cooler, unplugged at the board, so the tray gives nothing away.
        variant("fan-unplugged", [cable("cfan", "fan", "COOLER_FAN")], remove=["cfan"]),
    ],
    steps=[
        say(
            "intro",
            "This PC will not start properly. Look at the four small debug lights beside the 24-PIN socket on the board, and read the monitor on the desk. The lit light or the message points to the fix.",
        )
    ],
    goal=goal("Desktop ready", all_of(BOOTS)),
    goalSay="Find the fault and get it to the desktop.",
    hints=[
        "Look for the lit debug light beside the 24-PIN header. CPU means the CPU or its 8-pin cable, DRAM the memory, VGA the graphics card, BOOT the drive.",
        "If the monitor shows a message, it is telling you exactly what is missing.",
        f"A missing part waits {IN_TRAY}, and a cable may be plugged in at one end only. Put it where the light or the message points to.",
    ],
    solution=[
        variants(
            [NEXT, place("ram1", "DIMM_A2"), place("ram2", "DIMM_B2")],
            [NEXT, pin("c8", "a", "PSU_EPS"), pin("c8", "b", "MB_EPS")],
            [NEXT, place("ssd", "M2_1")],
            [NEXT, pin("cfan", "b", "CPU_FAN")],
        )
    ],
)

# ================================================================ Project 3: The graphics card
lab(
    "p3",
    9,
    "Seat the graphics card",
    "build",
    "The top long slot, labelled PCIe x16, has 16 lanes (data paths) to the CPU: that is where the graphics card goes. The screen stays dark until the card has its own power and the screen plugs into it: the next two labs.",
    preplaced=FULL_NO_GPU,
    tray=[in_tray(GPU)],
    reactions={
        status_reaction("pc", "NO_DISPLAY"): "",
        status_reaction("display", "ONBOARD_PORT"): "",
        status_reaction(
            "gpu", "NO_POWER"
        ): "In its slot. The screen goes dark for now: with a card fitted, the picture comes from the card, and it has no power cable yet. The next two labs connect its power and the screen.",
    },
    steps=[
        say(
            "intro",
            "A graphics card (GPU) has thousands of small cores that all work at once. Games, video and AI all lean on it.",
            names=True,
        ),
        predict(
            "guess",
            "Guess first, don't move anything yet. There are two long slots below the CPU. Which one gives the graphics card full speed?",
            ["The top one, nearest the CPU", "The bottom one", "Both are the same"],
            0,
            "They look alike, but the top slot is wired with 16 lanes to the CPU. The lower one only has 4.",
            hints=[
                "Read the labels under the two long slots: PCIe x16 and PCIe x4. The number is how many lanes each one has."
            ],
            point_at="PCIE1",
            point_next="PCIE2",
        ),
        do(
            "seat",
            "GPU",
            "Drag the RX-320 graphics card from the parts tray into the top slot, labelled PCIe x16.",
            placed("gpu", ["PCIE1"]),
            FOCUS_GPU,
            "PCIE1",
            hints=[drag_from_tray("RX-320 graphics card", f"into the glowing ring on {TOP_SLOT}")],
        ),
    ],
    goal=goal("16 lanes", all_of(fact("gpu.lanes", min=16))),
    hints=[],
    solution=[NEXT, answer(0), place("gpu", "PCIE1")],
)

lab(
    "p3",
    10,
    "Feed the GPU",
    "predict",
    "A powerful graphics card needs its own power cable from the power supply; its slot only gives 75 W.",
    preplaced=[spec for spec in FULL if spec is not CPCIE],
    tray=[in_tray(CPCIE)],
    instrument=FPS,
    steps=[
        predict(
            "guess",
            "Guess first, don't change anything yet. The graphics card is in its slot and the screen is plugged into it. Will it work yet?",
            ["No, it needs its own power cable", "Yes, the slot powers it", "Only at low settings"],
            0,
            "The slot only gives 75 W, and this card needs 320 W. The rest comes through its own power cable from the power supply.",
            point_at="PCIE1",
        ),
        do(
            "cable",
            "GPU power",
            f"Take the {GPU_POWER_CABLE} from the parts tray. One end goes on top of the power supply, the other in the power socket on the graphics card's top edge.",
            joined("PSU_PCIE", "GPU1_PWR"),
            (-2, 56, 104, 102),
            "GPU1_PWR",
            hints=[
                run_from_tray(
                    GPU_POWER_CABLE,
                    "the left-hand socket on top of the power supply",
                    f"the glowing {GPU_POWER_SOCKET}",
                )
            ],
        ),
    ],
    goal=goal("Card powered", all_of(status_is("gpu", GOOD), BOOTS)),
    hints=[],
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
            "Everything spins and the lights are on, but the screen says No signal. No debug light is lit, so the PC itself passed its checks.",
        ),
        predict(
            "guess",
            "Guess first, don't move anything yet. The display cable runs from the monitor to the back of the case. Now that there is a graphics card, where should it plug in?",
            ["Into the graphics card's port", "The motherboard's port is fine", "Either one works"],
            0,
            "Once a graphics card is in, it's the one making the picture, so the screen plugs into the card.",
            hints=["Which part makes the picture once a graphics card is fitted?"],
            point_at="MB_HDMI",
            point_next="GPU1_HDMI",
        ),
        do(
            "move",
            "Display",
            "Drag the display cable's end out of the board's HDMI port, on the back wall of the case, into the graphics card's port just below it.",
            joined("MON_HDMI", "GPU1_HDMI"),
            FOCUS_DISPLAY,
            "GPU1_HDMI",
            hints=[
                "Follow the display cable from the monitor across the desk: it ends in the HDMI port on the back panel, the board's own port.",
                f"Drag that end out of the board's HDMI port and drop it in {GPU_DISPLAY_PORT}, just below.",
            ],
        ),
    ],
    goal=goal("Picture on screen", all_of(BOOTS)),
    hints=[],
    solution=[NEXT, answer(0), pin("hdmi", "b", "GPU1_HDMI")],
)

lab(
    "p3",
    12,
    "Pick the power supply",
    "choose",
    "Add up the power the parts use and pick a power supply with some room to spare, but not far more than you need.",
    preplaced=[spec for spec in FULL if spec["id"] != "psu"],
    tray=[
        psu("psu450", 450, in_bay=False),
        psu("psu650", 650, in_bay=False),
        psu("psu850", 850, in_bay=False),
    ],
    instrument=LOAD,
    steps=[
        say(
            "intro",
            "The PSU BAY is empty, and three power supplies wait in the parts tray. The parts use: CPU 125 W, graphics card 320 W, everything else about 50 W.",
        ),
        predict(
            "guess",
            "Guess first: that is about 495 W in all. Which power supply should you pick?",
            ["450 W", "650 W", "850 W"],
            1,
            "450 W is less than the parts need, so the PC would switch off. 650 W gives them what they need with some room to spare. 850 W works too, but it's more than you need.",
            hints=[
                "Aim for the parts to use between 60% and 85% of the power supply at full power.",
                "495 W out of 650 W is about 76%.",
            ],
        ),
        do(
            "fit",
            "PSU",
            "Drag the power supply you chose from the parts tray into the PSU BAY at the bottom of the case.",
            placed("psu"),
            FOCUS_PSU,
            "PSU_BAY",
            hints=[drag_from_tray("650 W power supply", f"into {PSU_BAY_RING}")],
        ),
        do(
            "on",
            "Power",
            "Press the power button.",
            presses_at_least(),
            FOCUS_FRONT,
            hints=[PRESS_POWER],
        ),
    ],
    goal=goal("Right-sized PSU", all_of(status_is("psu", GOOD), BOOTS)),
    goalSay="Swap the power supply until it is the right size, then press the button.",
    hints=[
        f"Drag the power supply out of its bay to {PARTS_TRAY}, drag the 650 W one into the PSU BAY, then tap {POWER_BUTTON}.",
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
    "Same parts, different slots: the graphics card in the 16-lane slot and RAM in both channels make the same PC much faster.",
    preplaced=SLOW,
    tray=[],
    instrument=FPS,
    steps=[
        say(
            "intro",
            "This PC works, but it is slow in the game test, the benchmark in the readings panel. Get it to 140 frames per second (FPS) by moving parts, without buying any.",
        ),
        predict(
            "guess",
            "Guess first, before you move anything: what is slowing this PC down?",
            ["The graphics card is in the 4-lane slot", "Both RAM sticks are in one channel", "Both of those"],
            2,
            "Both. At the start the card sat in the lower slot, which has only 4 lanes, and both sticks were in channel A.",
            hints=[
                "Check two labels on the board: the one under the card's slot, and the names of the slots the RAM sticks are in."
            ],
            point_at="PCIE2",
            point_next="DIMM_A1",
        ),
    ],
    goal=goal("140 FPS", all_of(BOOTS, fact("pc.fps", min=140))),
    goalSay="Rearrange the parts until the benchmark reads 140 FPS or more.",
    **hinted(
        (
            f"Drag the graphics card up from the PCIe x4 slot into {TOP_SLOT}. Its cables stay where they were, so move them next.",
            placed("gpu", ["PCIE1"]),
        ),
        (
            f"Move the {GPU_POWER_CABLE}'s end to the {GPU_POWER_SOCKET}, and the display cable's end to {GPU_DISPLAY_PORT}.",
            all_of(joined("PSU_PCIE", "GPU1_PWR"), joined("MON_HDMI", "GPU1_HDMI")),
        ),
        (
            "Both RAM sticks are in channel A, slots A1 and A2. Drag the one in A1 to slot B2.",
            fact_is("ram.status", GOOD),
        ),
        (f"Then tap {POWER_BUTTON} and watch the benchmark.", None),
    ),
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
            "No steps this time. Build the whole PC from the parts tray and get the benchmark to 140 FPS. Tap me if you get stuck.",
        )
    ],
    goal=goal(
        "Full build at 140 FPS", all_of(BOOTS, fact("pc.fps", min=140), fact("cpu.temp", max=60))
    ),
    goalSay="Build the PC, then tap the POWER button on the case.",
    reactions={status_reaction("psu", "OVERSIZED"): ""},
    **hinted(
        (
            "Start on the board: the CPU in its socket with its gold triangle top-left, then the thermal paste, the CPU cooler, and the fan cable from the cooler to CPU_FAN.",
            all_of(
                status_is("cpu", "SEATED"),
                status_is("cooler", GOOD),
                joined("COOLER_FAN", "CPU_FAN"),
            ),
        ),
        (
            "Next, the RAM sticks in the light-grey A2 and B2 slots, the M.2 SSD in the slot marked M.2, and the graphics card in the top PCIe x16 slot.",
            all_of(fact_is("ram.status", GOOD), placed("ssd"), placed("gpu", ["PCIE1"])),
        ),
        (
            f"Power: the power supply into the PSU BAY, then the 24-pin cable to 24-PIN, the 8-pin cable to CPU 8-PIN and the {GPU_POWER_CABLE} to the card's top edge.",
            all_of(
                placed("psu"),
                joined("PSU_24", "MB_24"),
                joined("PSU_EPS", "MB_EPS"),
                joined("PSU_PCIE", "GPU1_PWR"),
            ),
        ),
        (
            f"Last, the front-panel cable to F_PANEL and the display cable from the monitor to the graphics card. Then tap {POWER_BUTTON}.",
            None,
        ),
    ),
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
        # Lab 11 teaches the board's port; here the display cable is in at the monitor only.
        variant("loose-display-cable", [cable("hdmi", "hdmi", "MON_HDMI")], remove=["hdmi"]),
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
        f"Tap {POWER_BUTTON}. If nothing happens at all, check the power supply's switch shows I (on); tap the power supply to flip it.",
        f"If it starts but stops, read the lit debug light beside the 24-PIN header and the message on the monitor. A missing part waits {IN_TRAY}.",
        "Follow every cable from end to end. One may be plugged in at only one end, or into the wrong port.",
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
            "Your power supply is 650 W and you want at least 140 FPS in the benchmark. The CPU and the other parts use 175 W. Three graphics cards wait in the parts tray.",
        ),
        predict(
            "guess",
            "Guess first: which card should you buy?",
            ["RX-160: 160 W, 90 FPS", "RX-320: 320 W, 160 FPS", "RX-450: 450 W, 210 FPS"],
            1,
            "The RX-160 is too slow. The RX-450 would push the power supply to about 96% of its limit. The RX-320 hits the goal at about 76%.",
            hints=[
                "Add each card's watts to the 175 W the rest uses and compare with the 650 W power supply. The card also needs at least 140 FPS."
            ],
        ),
        do(
            "fit",
            "GPU",
            "Drag the card you chose from the parts tray into the top slot, labelled PCIe x16. Its power and display cables are already waiting there.",
            placed("gpu"),
            FOCUS_GPU,
            "PCIE1",
            hints=[
                drag_from_tray(
                    "graphics card you chose", f"into the glowing ring on {TOP_SLOT}"
                )
            ],
        ),
    ],
    goal=goal(
        "140 FPS with headroom", all_of(BOOTS, fact("pc.fps", min=140), status_is("psu", GOOD))
    ),
    goalSay="Try the cards until you hit 140 FPS with the power supply's load in the green.",
    hints=[
        "Watch two things: the FPS in the readings panel, and whether Puff-Puff, your lab guide, warns that the power supply is close to its limit.",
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
    ("p3", "The graphics card", "Fit, power and connect a graphics card, pick the right power supply and test its speed."),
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
    "panel": (
        "Side panel",
        "The case's removable side. It comes off so you can reach the parts inside.",
        "The side panel is a sheet of steel (sometimes glass) held at the back of the case by two thumbscrews. Before you take it off, shut the PC down and unplug it from the wall, because the board still gets standby power while it is plugged in. Then touch the bare metal of the case to let static in your body go to the case instead of a part. Undo the screws, slide the panel back and lift it away.",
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
    ): "The CPU debug light is on: the CPU has no power. The 8-pin CPU power cable goes from the power supply to CPU 8-PIN, in the board's top-left corner.",
    status_reaction("pc", "NO_CPU"): "The CPU debug light is on. There is no CPU seated in the socket.",
    status_reaction(
        "cpu", "ROTATED"
    ): f"The gold triangles don't line up, so the contacts can't meet. A real CPU turned like this won't drop in, and pressing it down bends the socket's pins. To turn it, {TURN_ROUND}.",
    status_reaction(
        "pc", "NO_RAM"
    ): "The DRAM debug light is on: no memory (RAM) found. The CPU needs RAM to work with.",
    status_reaction(
        "pc", "OVERHEAT"
    ): "It hit {cpu.temp} °C and switched off to protect the CPU. It needs a cooler.",
    status_reaction(
        "pc", "FAN_ERROR"
    ): "CPU fan error! The cooler's fan cable is not plugged into the pins labelled CPU_FAN.",
    status_reaction(
        "pc", "NO_DISPLAY"
    ): "The PC is running but the screen gets no picture. Check where the screen cable goes, and that the graphics card has power.",
    # Why there is no picture: said instead of the line above, so the learner knows where to look.
    status_reaction(
        "display", "NO_CABLE"
    ): "No signal, though no debug light is lit: the PC is fine, but the monitor has no display cable. Run one from the monitor to the port where the picture comes from: the graphics card's bracket, or the board's HDMI port if there is no card.",
    status_reaction(
        "display", "CABLE_LOOSE"
    ): f"No signal, though no debug light is lit: the display cable comes from the monitor, but its other end is not plugged in. Drag that end onto {GPU_DISPLAY_PORT}, until it snaps in.",
    status_reaction(
        "display", "ONBOARD_PORT"
    ): "No signal, though no debug light is lit: the card works, but the screen is plugged into the board's own HDMI port. With a graphics card fitted, the picture comes out of the card, so move the cable to the card's port.",
    status_reaction(
        "display", "CARD_UNPOWERED"
    ): f"No signal, and the VGA light is lit: the screen is plugged into the graphics card, but the card has no power. Run the {GPU_POWER_CABLE} from the power supply to the {GPU_POWER_SOCKET}.",
    status_reaction(
        "display", "WRONG_PORT"
    ): "No signal, though no debug light is lit: the display cable is not in the port that makes the picture. Plug it into the graphics card's port, or the board's HDMI port if there is no card.",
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
    ): "That works, but this supply is far bigger than these parts need: they use under 60% of it.",
    status_reaction(
        "psu", "TIGHT"
    ): "It runs, but the supply is close to its limit. A little more headroom is safer.",
    status_reaction(
        "ram", "SINGLE"
    ): "Only one memory channel is in use, so memory has one path. For dual channel, one stick goes in A2 and one in B2.",
    status_reaction(
        "cooler", "BARE"
    ): "The cooler is sitting on a bare CPU. Without paste, tiny air gaps trap the heat. Lift the cooler off, put a dot of paste on the CPU, then refit the cooler.",
    status_reaction(
        "paste", "ON_COOLER"
    ): "Paste goes on the CPU, under the cooler, not on top of it. Lift the cooler off (the paste comes away with it), put a dot of paste on the CPU, then refit the cooler.",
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
    stage_pack_versions()
    add_safety_curriculum(HARDWARE, FULL)
    HARDWARE.write_labs()
    check_activities_alternate([lab for lab in HARDWARE.labs if lab["order"] > 0])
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
