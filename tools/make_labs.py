#!/usr/bin/env python3
"""Writes the Electronics lab files, the catalog and the Electronics part texts.

Edit the lab definitions here, then rebuild every pack:
    python3 tools/make_labs.py && python3 tools/make_hardware_labs.py && python3 tools/build_packs.py
Each lab carries a "solution" block; the test suite replays it to prove the lab can be completed.
"""

from labkit import (
    CORE_DIR,
    FROM_TRAY,
    IN_TRAY,
    NEXT,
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
    hold,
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
    probes_on,
    readout,
    remove,
    removed,
    replacement,
    run_from_tray,
    say,
    sequence,
    status_is,
    status_reaction,
    tap,
    toggle,
    turn,
    variant,
    variants,
    wait,
    write_json,
    stage_pack_versions,
)
from safety_curriculum import electronics as add_safety_curriculum

OVERVIEW = {"x": -42, "y": -4, "w": 128, "h": 64}
METER_OVERVIEW = {"x": -42, "y": -44, "w": 206, "h": 146}
"""Zoomed out far enough to show the multimeter beside the board."""

ELECTRONICS = LabBook("electronics", workspace={"type": "breadboard-half"}, overview=OVERVIEW)
lab = ELECTRONICS.add

# ---------------------------------------------------------------- parts

GOOD, OFF, DIM, FAINT = "GOOD", "OFF", "DIM", "FAINT"
"""LED statuses the circuit solver reports. GOOD means lit at a safe current."""

RGB_CHANNELS = ("red", "green", "blue")
METER_MODES = ["OFF", "V", "mA", "CONT", "2V"]
"""The multimeter dial's positions, in order (MeterMode in ElectronicsNames.kt). V is 20 V."""
METER_JACKS = ["VΩ", "mA", "10A"]
"""The multimeter's sockets for the red lead, in order (MeterJack in ElectronicsNames.kt)."""


def resistor(ohms: int, part_id: str | None = None, at: str | None = None) -> dict:
    props = {"ohms": ohms}
    if at:
        props["at"] = at
    return part(part_id or f"r{ohms}", "resistor", **props)


def jumper(part_id: str, color: str, a: str | None = None, b: str | None = None) -> dict:
    props = {"color": color}
    if a:
        props["a"] = a
    if b:
        props["b"] = b
    return part(part_id, "jumper", **props)


def led(part_id: str = "led1", at: str | None = None, flipped: bool = False) -> dict:
    props = {"color": "red"}
    if at:
        props["at"] = at
    if flipped:
        props["flip"] = True
    return part(part_id, "led", **props)


def led_good(part_id: str = "led1") -> dict:
    return status_is(part_id, GOOD)


def led_off(part_id: str = "led1") -> dict:
    return status_is(part_id, OFF)


def meter_mode(mode: str) -> dict:
    return fact_is("meter.mode", mode)


def meter_reads(low: float, high: float) -> dict:
    return fact("meter.value", min=low, max=high)


def turn_dial(mode: str) -> dict:
    """Solution action: turns the multimeter's dial to a mode."""
    return turn("meter", METER_MODES.index(mode))


def meter_jack(jack: str) -> dict:
    return fact_is("meter.jack", jack)


def plug_red_lead(jack: str) -> dict:
    """Solution action: moves the multimeter's red lead to a socket."""
    return {"plug": "meter", "to": METER_JACKS.index(jack)}


def tap_jack(jack: str, where: str) -> str:
    """A multimeter hint: tapping a socket moves the red lead's plug there."""
    return f"Tap the socket marked {jack}, {where} along the bottom of the multimeter. The red lead's plug moves into it."


BATTERY = part("battery", "battery")
CONN = part("conn", "connector", on=True, red="T+:2", black="B-:2")
CONN_OFF = part("conn", "connector", red="T+:2", black="B-:2")
"""The snap connector wired to the rails but not clipped onto the battery."""
FEED = jumper("feed", "yellow", "T+:8", "A:7")
R1 = resistor(470, "r1", "D:7")
LED1 = led(at="C:12")
RET = jumper("ret", "black", "B:13", "B-:14")
METER = part("meter", "meter", mode="OFF")

AMMETER = readout("ammeter", "led1.mA", "Estimated LED current")
MULTI = readout("multimeter", "meter.text", "Multimeter")
CIRCUIT_DIAGRAM = {"type": "diagram", "symbols": ["battery", "switch", "resistor", "led"]}

NEW_LED = replacement("led1.burned", "Fit a new LED", "led1")
NEW_FUSE = replacement("fuse.blown", "Fit a new fuse", "meter")

BATTERY_CLIPPED = fact_is("conn.at.cap", "BAT")
CLIP_BATTERY = pin("conn", "cap", "BAT")
"""Solution action: clips the snap connector onto the battery."""

# ---------------------------------------------------------------- words for the board

TOP_RAIL = "the top + rail (the very top row of holes, beside the red line)"
BOTTOM_RAIL = "the bottom − rail (the very bottom row of holes, beside the blue line)"
BATTERY_RING = "the glowing ring at the top of the battery"
SNAP = "snap connector (the black clip with a red and a black wire)"
"""The battery's connector, named so a beginner can find it in the tray."""
LOOP = "yellow jumper, 470 Ω resistor, LED, black jumper"
"""The parts of the LED circuit in loop order, from the + rail to the − rail."""


def hole(socket: str) -> str:
    """A board socket as the learner reads it: "A:7" is hole A7."""
    return socket.replace(":", "")


def ring(socket: str) -> str:
    """The pulsing target the step draws on a hole."""
    return f"the glowing {hole(socket)} ring"


def legs_in(sockets: list[str]) -> str:
    """Where a part's legs go, the first in the step's glowing ring, the rest named."""
    first, *rest = sockets
    places = [ring(first)] + [hole(socket) for socket in rest]
    return "so its legs land in " + ", ".join(places[:-1]) + " and " + places[-1]


def led_in(long_leg: str, short_leg: str) -> str:
    """Where an LED goes, long leg first: the long leg is the one toward +."""
    return f"so its long leg lands in {ring(long_leg)} and its short leg in {hole(short_leg)}"


def probes_in(red: str, black: str) -> str:
    """A multimeter hint: where each probe's tip goes."""
    return f"Drag the red probe's tip to {red} and the black probe's tip to {black}."


def dial_to(setting: str) -> str:
    """A multimeter hint: dragging the dial round turns it, and a tap on a printed setting turns
    straight to it."""
    return (
        f"Drag the multimeter's round dial round until it points at {setting}, "
        "or tap that setting where it is printed beside the dial."
    )


DIAL_V20 = "the 20 printed under V⎓, on the dial's upper left"
DIAL_MA = "mA, on the dial's lower left"
DIAL_BEEP = "the beep mark •))), just below the dial"
DIAL_OFF = "OFF, at the top of the dial"

SWITCH_HOLES = ["C:5", "C:6", "C:7"]
POT_HOLES = ["E:7", "E:8", "E:9"]
"""The trimmer's legs in Lab 9, in row E so its body (which covers the three rows above its legs)
leaves row A free for the wires."""
TRIMMER = "trimmer potentiometer"
"""What the labs' potentiometer is: a small square trimmer turned by its rotor, made for boards."""

# ---------------------------------------------------------------- Project 1: Light an LED
lab(
    "p1",
    1,
    "Power the board",
    "build",
    "Electricity only flows around a complete loop, out of the battery's + and back into its −. The long rows of holes along the top and bottom edges, called rails, spread that power along the board.",
    preplaced=[BATTERY],
    tray=[part("conn", "connector")],
    steps=[
        do(
            "snap",
            "Connect the battery",
            f"Start here: drag the {SNAP} {FROM_TRAY} onto the two studs at the top of the battery. A real one only fits one way round.",
            BATTERY_CLIPPED,
            (-40, -3, 34, 20),
            "BAT",
            hints=[drag_from_tray("snap connector", f"and drop its clip on {BATTERY_RING}")],
        ),
        do(
            "red",
            "Red lead",
            "Now drag the end of the red wire (the red lead) into the glowing hole in the very top row of the board, beside the red line. That row is the top + rail: every hole along it is now joined to the battery's +.",
            fact_is("conn.at.red", "T+"),
            (-40, -3, 62, 20),
            "T+:2",
            hints=["Drag the tip of the snap connector's red lead to the glowing ring in the very top row of the board, beside the red line."],
        ),
        do(
            "black",
            "Black lead",
            "Last one: drag the end of the black wire (the black lead) into the glowing hole in the very bottom row, beside the blue line. That row is the bottom − rail, joined to the battery's −.",
            fact_is("conn.at.black", "B-"),
            (-40, 36, 62, 22),
            "B-:2",
            hints=["Drag the tip of the snap connector's black lead to the glowing ring in the very bottom row of the board, beside the blue line."],
        ),
    ],
    goal=goal(
        "Rails powered",
        all_of(BATTERY_CLIPPED, fact_is("conn.at.red", "T+"), fact_is("conn.at.black", "B-")),
    ),
    hints=[],
    solution=[CLIP_BATTERY, pin("conn", "red", "T+:2"), pin("conn", "black", "B-:2")],
)

lab(
    "p1",
    2,
    "How the holes connect",
    "identify",
    "Inside the board, each little column of five holes is joined together by one hidden metal strip. The centre gap separates the top and bottom groups, so power cannot cross it by itself.",
    preplaced=[BATTERY, CONN],
    tray=[jumper("j1", "yellow")],
    showNetsOnDone=False,
    steps=[
        do(
            "jumper",
            "Connect the yellow jumper",
            f"Each hole has a name, like a square on a map: its row letter (A to J, printed at the sides) and its column number (printed along the top). Drag the yellow jumper wire (a short wire with a pin at each end) {FROM_TRAY}: one end into {TOP_RAIL}, the other into hole A7 (row A, column 7).",
            joined("T+:2", "A:7"),
            (4, 0, 30, 28),
            "A:7",
            hints=[run_from_tray("yellow jumper", TOP_RAIL, ring("A:7"))],
        ),
        predict(
            "guess",
            "Guess first, don't tap anything yet: the jumper brings + to the glowing hole A7. Which of these holes is now connected to + too?",
            ["B7", "A8", "F7", "None of them"],
            0,
            "B7 is in the same column of five as A7, so it shares the same hidden metal strip.",
            hints=["Holes A7, B7, C7, D7 and E7 (column 7, rows A to E) share one hidden metal strip. Which choice is one of them?"],
            point_at="A:7",
        ),
        # The only probe step: the learner taps holes and the board says which ones are live.
        {
            "id": "test",
            "kind": "probe",
            "label": "Test",
            "say": "Now test your guess by tapping holes. B7, C7 and D7 share A7's hidden strip, so they should all be connected to +. Tap those three, then tap G7, in column 7 below the centre gap.",
            "need": {"live": 3, "dead": 1},
            "filter": "7",
            "checks": ["B7", "C7", "D7", "G7"],
            "hints": [
                "Tap holes B7, C7 and D7, above the centre gap.",
                "Then tap G7, just below the centre gap. It is on a different strip.",
            ],
            "focus": {"x": 6, "y": 9, "w": 26, "h": 38},
        },
    ],
    goal=goal("Column 7 tested"),
    hints=[],
    solution=[
        pin("j1", "a", "T+:8"),
        pin("j1", "b", "A:7"),
        answer(0),
        tap("B:7"),
        tap("C:7"),
        tap("D:7"),
        tap("G:7"),
    ],
)

lab(
    "p1",
    3,
    "Which way round",
    "build",
    "An LED (a little light) only lights up one way round: its longer leg goes towards +.",
    preplaced=[BATTERY, CONN, FEED, R1, RET],
    tray=[led()],
    instrument=AMMETER,
    steps=[
        predict(
            "guess",
            "Guess first: an LED (the little light) has a long leg and a short leg. Which one goes towards the + side?",
            ["The long leg", "The short leg", "It does not matter"],
            0,
            "The long leg goes towards +. If an LED is in the wrong way round, it just stays dark.",
        ),
        do(
            "led",
            "LED",
            f"Drag the LED {FROM_TRAY} so its long leg goes in hole C12 (row C, column 12) and its short leg in C13. To turn it round, tap it {IN_TRAY} first.",
            all_of(placed("led1", ["C:12", "C:13"]), led_good()),
            (22, 9, 22, 20),
            "C:12",
            hints=[
                drag_from_tray("LED", led_in("C:12", "C:13")),
                f"If it stays dark, {TURN_ROUND}.",
            ],
        ),
        say(
            "measure",
            "It's glowing! That means electricity is flowing all the way round the loop. The readings panel above the bench shows how much is flowing, in milliamps (mA), the unit for small currents.",
        ),
    ],
    goal=goal("LED lit", all_of(led_good())),
    whatIf="Put the LED in the other way round and see what happens.",
    hints=[],
    solution=[answer(0), place("led1", "C:12"), NEXT],
)

lab(
    "p1",
    4,
    "Choose the right resistor",
    "choose",
    "A resistor holds back current. Too little resistance lets too much current through and destroys parts.",
    preplaced=[BATTERY, CONN, FEED, LED1, RET],
    tray=[resistor(100), resistor(470), resistor(2200), resistor(10000)],
    instrument=AMMETER,
    steps=[
        predict(
            "guess",
            "Guess first: a resistor (the small striped part) holds back the flow of electricity. Which one lets just enough through to light the LED safely, between 10 and 20 mA (milliamps)?",
            ["100 Ω", "470 Ω", "2.2 kΩ", "10 kΩ"],
            1,
            "470 Ω gives about 15 mA: nice and bright, and safe. 100 Ω lets far too much through and burns the LED out. The bigger ones are safe but make it dimmer.",
            hints=[
                "Resistance is measured in ohms (Ω). The more ohms, the less electricity gets through. k means a thousand, so 2.2 kΩ is 2,200 Ω.",
                "Quick maths: (9 V − 2 V) ÷ ohms gives the current. You want it between 10 and 20 mA.",
            ],
        ),
        do(
            "place",
            "Resistor",
            f"Now drag the resistor you chose {FROM_TRAY} so its legs go in holes D7 (row D, column 7) and D12. That joins the yellow jumper's column to the LED's.",
            placed("resistor"),
            (10, 9, 36, 20),
            "D:7",
            hints=[drag_from_tray("470 Ω resistor", legs_in(["D:7", "D:12"]))],
        ),
    ],
    goal=goal("10–20 mA", all_of(led_good())),
    recover=[NEW_LED],
    whatIf="You found the safe one. Now try the 100 Ω and watch the readings panel.",
    hints=[],
    solution=[answer(1), place("r470", "D:7")],
)

lab(
    "p1",
    5,
    "Add a switch",
    "build",
    "A switch is a gap you can close. Open the loop anywhere and the current stops everywhere.",
    preplaced=[BATTERY, CONN, R1, LED1, RET],
    tray=[part("sw", "switch"), jumper("j1", "yellow")],
    instrument=AMMETER,
    steps=[
        do(
            "switch",
            "Switch",
            f"Drag the switch {FROM_TRAY} so its three legs go in holes C5, C6 and C7 (row C, columns 5 to 7).",
            placed("sw", SWITCH_HOLES),
            (4, 9, 30, 20),
            "C:5",
            hints=[drag_from_tray("switch", legs_in(SWITCH_HOLES))],
        ),
        do(
            "feed",
            "Power in",
            f"Give the switch power: plug one end of the yellow jumper wire into {TOP_RAIL} and the other into hole A6 (row A, column 6). Column 6 holds the switch's middle leg.",
            joined("T+:2", "A:6"),
            (4, 0, 30, 28),
            "A:6",
            hints=[
                "The switch's middle leg is in column 6, so power has to reach column 6.",
                run_from_tray("yellow jumper", TOP_RAIL, ring("A:6")),
            ],
        ),
        do(
            "slide",
            "Slide",
            "Tap the switch to slide it: on, then off, then on again. Watch the LED each time.",
            sequence(led_good(), led_off(), led_good()),
            (4, 9, 44, 20),
            hints=[
                "Tap the switch on the board to slide it to the other side. Each tap slides it once: on, off, then on again."
            ],
        ),
    ],
    goal=goal("On, off, on", sequence(led_good(), led_off(), led_good())),
    hints=[],
    solution=[
        place("sw", "C:5"),
        pin("j1", "a", "T+:6"),
        pin("j1", "b", "A:6"),
        toggle("sw"),
        toggle("sw"),
        toggle("sw"),
    ],
)

lab(
    "p1",
    6,
    "Build it yourself",
    "free",
    "You can build a working circuit from an empty board.",
    preplaced=[BATTERY],
    tray=[
        part("conn", "connector"),
        part("sw", "switch"),
        jumper("j1", "yellow"),
        jumper("j2", "black"),
        resistor(100),
        resistor(470),
        resistor(2200),
        resistor(10000),
        led(),
    ],
    instrument=AMMETER,
    steps=[
        say(
            "intro",
            "No steps this time. Build Lab 5's circuit from an empty board: one loop from the battery's + through the switch, the safe 470 Ω resistor and the LED, and back to −. Tap me if you get stuck.",
        )
    ],
    goal=goal(
        "Lit through the switch",
        sequence(led_good(), all_of(led_off(), fact_is("sw.placed", True)), led_good()),
    ),
    goalSay="Build the loop, then switch it off and on.",
    recover=[NEW_LED],
    **hinted(
        (
            f"Start with power: drag the {SNAP} {FROM_TRAY}, plug its red lead into {TOP_RAIL} and its black lead into {BOTTOM_RAIL}. Leave its clip off the battery until the loop is finished.",
            all_of(fact_is("conn.at.red", "T+"), fact_is("conn.at.black", "B-")),
        ),
        (
            "Put the switch's legs in holes C5, C6 and C7 (row C, columns 5 to 7). Then plug the yellow jumper into the top + rail and hole A6, in column 6 with the switch's middle leg.",
            all_of(placed("sw", SWITCH_HOLES), joined("T+:2", "A:6")),
        ),
        (
            "Next, put the 470 Ω resistor's legs in holes D7 and D12, then the LED with its long leg in C12 and its short leg in C13.",
            all_of(placed("r470", ["D:7", "D:12"]), placed("led1", ["C:12", "C:13"])),
        ),
        (
            "Close the loop: plug the black jumper into hole B13, in column 13 with the LED's short leg, and into the bottom − rail. Then clip the battery on and tap the switch off and on.",
            None,
        ),
    ),
    solution=[
        NEXT,
        CLIP_BATTERY,
        pin("conn", "red", "T+:2"),
        pin("conn", "black", "B-:2"),
        place("sw", "C:5"),
        pin("j1", "a", "T+:6"),
        pin("j1", "b", "A:6"),
        place("r470", "D:7"),
        place("led1", "C:12"),
        pin("j2", "a", "B:13"),
        pin("j2", "b", "B-:14"),
        toggle("sw"),
        toggle("sw"),
        toggle("sw"),
    ],
)

# ---------------------------------------------------------------- Project 2: Read and control
lab(
    "p2",
    7,
    "Read the colour bands",
    "identify",
    "Resistor bands read as two digits and a number of zeros.",
    preplaced=[BATTERY, CONN, FEED, LED1, RET],
    tray=[
        resistor(1000, "r1k"),
        resistor(100),
        resistor(10000, "r10k"),
        resistor(470),
        resistor(4700, "r4k7"),
        resistor(220),
    ],
    hideValues=True,
    instrument=AMMETER,
    card={"type": "colorcode"},
    steps=[
        say(
            "intro",
            "Resistors are too small to print numbers on, so they wear coloured stripes instead. The first two stripes are digits, and the third tells you how many zeros to add.",
        ),
        pick_step(
            "find",
            "Find",
            f"Tap each resistor {IN_TRAY} when you find it.",
            [
                pick_round(
                    f"Tap the 470 Ω resistor {IN_TRAY}. Yellow is 4, violet is 7, brown adds one zero.",
                    ["r470"],
                ),
                pick_round("Now tap the 10 kΩ resistor (10,000 Ω): brown 1, black 0, then orange adds three zeros.", ["r10k"]),
                pick_round("Last one: tap the 220 Ω resistor. Work out its stripes from the colour card.", ["r220"]),
            ],
            hints=[
                f"Tap the resistor {IN_TRAY} whose stripes match. Black 0, brown 1, red 2, orange 3, yellow 4, green 5, blue 6, violet 7, grey 8, white 9.",
            ],
        ),
        do(
            "fit",
            "Fit",
            f"Now drag the resistor that lights the LED safely {FROM_TRAY} so its legs go in holes D7 (row D, column 7) and D12.",
            placed("resistor"),
            (10, 9, 36, 20),
            "D:7",
            hints=[
                "You already know which value is safe for this LED: 470 Ω.",
                drag_from_tray("yellow, violet, brown resistor (470 Ω)", legs_in(["D:7", "D:12"])),
            ],
        ),
    ],
    goal=goal("10–20 mA", all_of(led_good())),
    recover=[NEW_LED],
    hints=[],
    solution=[NEXT, pick("r470"), pick("r10k"), pick("r220"), place("r470", "D:7")],
)

lab(
    "p2",
    8,
    "Push button",
    "build",
    "A push button closes the loop only while you hold it.",
    preplaced=[BATTERY, CONN, R1, LED1, RET],
    tray=[part("btn", "button"), jumper("j1", "yellow")],
    instrument=AMMETER,
    steps=[
        do(
            "button",
            "Button",
            f"Drag the push button {FROM_TRAY} so it sits across the gap down the middle of the board, with its four legs in holes E5, E7, F5 and F7 (rows E and F, columns 5 and 7).",
            placed("btn", ["E:5", "F:5", "E:7", "F:7"]),
            (4, 14, 30, 24),
            "E:5",
            hints=[
                drag_from_tray(
                    "push button",
                    f"so it straddles the centre gap, its top-left leg in {ring('E:5')}. Its legs land in E5, E7, F5 and F7",
                )
            ],
        ),
        do(
            "feed",
            "Power in",
            f"Give the button power: plug one end of the yellow jumper wire into {TOP_RAIL} and the other into hole A5 (row A, column 5).",
            joined("T+:2", "A:5"),
            (4, 0, 30, 28),
            "A:5",
            hints=[
                "Power has to reach the button's left legs, in column 5.",
                run_from_tray("yellow jumper", TOP_RAIL, ring("A:5")),
            ],
        ),
        do(
            "press",
            "Press",
            "Hold the button down and watch the LED, then let go. Do it twice.",
            sequence(led_good(), led_off(), led_good(), led_off()),
            (4, 9, 44, 30),
            hints=[
                "Press and hold the push button on the board: the LED lights only while you hold it. Let go, then press and let go once more."
            ],
        ),
    ],
    goal=goal("Press twice", sequence(led_good(), led_off(), led_good(), led_off())),
    hints=[],
    solution=[
        place("btn", "E:5"),
        pin("j1", "a", "T+:5"),
        pin("j1", "b", "A:5"),
        press("btn", down=1),
        press("btn", down=0),
        press("btn", down=1),
        press("btn", down=0),
    ],
)

lab(
    "p2",
    9,
    "Dimmer",
    "tune",
    "A potentiometer is a resistor you can change, and a fixed resistor still protects the LED.",
    preplaced=[
        BATTERY,
        CONN,
        FEED,
        resistor(470, "r1", "D:10"),
        led(at="C:15"),
        jumper("ret", "black", "B:16", "B-:16"),
    ],
    tray=[part("pot", "pot", ohms=5000, p=0), jumper("j1", "green")],
    instrument=AMMETER,
    steps=[
        do(
            "pot",
            "Trimmer",
            f"This is a trimmer potentiometer: a resistor you change by turning the white rotor on top. Drag it {FROM_TRAY} so its three legs go in holes E7, E8 and E9 (row E, columns 7 to 9).",
            placed("pot", POT_HOLES),
            (8, 9, 30, 20),
            "E:7",
            hints=[drag_from_tray(TRIMMER, legs_in(POT_HOLES))],
        ),
        do(
            "link",
            "Join",
            "Join the trimmer's middle leg to the resistor: plug the green jumper wire into holes A8 and A10 (row A, columns 8 and 10).",
            joined("A:8", "A:10"),
            (8, 9, 30, 20),
            "A:8",
            hints=[
                "The middle leg is in column 8. Any hole above it in that column is joined to it.",
                run_from_tray("green jumper", ring("A:8"), hole("A:10")),
            ],
        ),
        predict(
            "guess",
            "Guess first, don't turn it yet: turning the trimmer's white rotor up adds resistance. What happens to the LED?",
            ["It gets brighter", "It gets dimmer", "Nothing"],
            1,
            "More resistance means less current, so less light.",
        ),
        do(
            "tune",
            "Tune",
            "Turn the trimmer's rotor until the readings panel shows about 5 mA, and leave it there.",
            hold(fact("led1.mA", min=4.2, max=5.8), 1500),
            (8, 9, 44, 20),
            hints=[
                "Turn the white rotor a little at a time and watch the readings panel after each turn.",
                "5 mA is about a fifth of the way round from where the rotor starts. Stop as soon as the reading is near 5 mA.",
            ],
        ),
    ],
    goal=goal("5 mA", all_of(fact("led1.mA", min=4.2, max=5.8))),
    reactions={status_reaction("led1", DIM): "", status_reaction("led1", GOOD): ""},
    recover=[NEW_LED],
    whatIf="The 470 Ω resistor is the LED's bodyguard. Swap it for a plain wire and turn the trimmer's rotor right down.",
    hints=[],
    solution=[
        place("pot", "E:7"),
        pin("j1", "a", "A:8"),
        pin("j1", "b", "A:10"),
        answer(1),
        turn("pot", 0.186),
        wait(1700),
    ],
)

lab(
    "p2",
    10,
    "Two LEDs in a row",
    "predict",
    "Parts in one line share the battery's voltage, and the same current flows through all of them.",
    preplaced=[BATTERY, CONN, FEED, R1, LED1, RET],
    tray=[led("led2")],
    instrument=AMMETER,
    steps=[
        predict(
            "guess",
            "Guess first: if you add a second LED in the same loop, one after the other, what happens?",
            ["Both are as bright as before", "Both are dimmer", "The second one stays dark"],
            1,
            "Each LED uses 2 V (volts measure how hard the battery pushes), so less is left to push current through both.",
        ),
        do(
            "move",
            "Make room",
            "Make room: drag the black jumper wire's end out of hole B13 (row B, column 13) and drop it in hole A14.",
            fact_is("ret.at.a", "U14"),
            (26, 9, 20, 20),
            "A:14",
            hints=[f"Drag the black jumper's end out of B13 and drop it in {ring('A:14')}."],
        ),
        do(
            "led",
            "LED",
            f"Drag the new LED {FROM_TRAY} so its long leg goes in hole D13 and its short leg in D14, right after the first LED.",
            placed("led2", ["D:13", "D:14"]),
            (26, 9, 20, 20),
            "D:13",
            hints=[
                "The first LED's short leg is in column 13, so the new LED's long leg goes in column 13 too.",
                drag_from_tray("new LED", led_in("D:13", "D:14")),
            ],
        ),
    ],
    goal=goal("Both lit", all_of(led_good("led1"), led_good("led2"))),
    reactions={
        status_reaction(
            "led2", GOOD
        ): "Each LED uses 2 V, so less is left to push current: (9 V − 2 V − 2 V) ÷ 470 Ω = 10.6 mA.",
        status_reaction("led1", GOOD): "",
    },
    hints=[],
    solution=[answer(1), pin("ret", "a", "A:14"), place("led2", "D:13")],
)

lab(
    "p2",
    11,
    "Two LEDs side by side",
    "build",
    "Side-by-side paths each get the full voltage, and their currents add up.",
    # The first loop's return slants right to the rail, clear of where the second path is built.
    preplaced=[BATTERY, CONN, FEED, R1, LED1, jumper("ret", "black", "B:13", "B-:18")],
    tray=[jumper("j1", "yellow"), resistor(470, "r2"), led("led2"), jumper("j2", "black")],
    instrument=readout("ammeter", "battery.mA", "Estimated battery current"),
    steps=[
        say("intro", "This time give the second LED its own path, with its own resistor."),
        do(
            "cross",
            "Cross the gap",
            "The gap down the middle splits the board in two. Plug the yellow jumper wire into holes E7 and F7 (rows E and F, column 7), one each side of the gap, to carry power across.",
            joined("A:7", "F:7"),
            (8, 9, 26, 38),
            "F:7",
            hints=[
                "The lower half of the board is not joined to the upper half until a wire crosses the centre gap.",
                run_from_tray("yellow jumper", hole("E:7"), ring("F:7")),
            ],
        ),
        do(
            "branch",
            "Second path",
            "Build the same thing again below the gap: the resistor's legs in holes H7 and H12, then the LED with its long leg in G12 and its short leg in G13.",
            all_of(placed("r2", ["H:7", "H:12"]), placed("led2", ["G:12", "G:13"])),
            (10, 26, 36, 22),
            "H:7",
            hints=[
                drag_from_tray("470 Ω resistor", legs_in(["H:7", "H:12"])),
                f"Then drag the LED {FROM_TRAY} so its long leg lands in G12 and its short leg in G13.",
            ],
        ),
        do(
            "return",
            "Way back",
            f"Finish the loop: plug the black jumper wire into hole J13 and into {BOTTOM_RAIL}.",
            joined("J:13", "B-:2"),
            (20, 28, 30, 28),
            "J:13",
            hints=[
                "The second LED needs its own way back to the bottom − rail.",
                run_from_tray("black jumper", ring("J:13"), BOTTOM_RAIL),
            ],
        ),
    ],
    goal=goal(
        "Both at full brightness",
        all_of(led_good("led1"), led_good("led2"), fact("battery.mA", min=29)),
    ),
    reactions={
        status_reaction(
            "led2", GOOD
        ): "Both are at full brightness, and the battery now supplies both currents added together.",
        status_reaction("led1", GOOD): "",
    },
    whatIf="Move the second LED so both share one resistor, and watch them dim.",
    hints=[],
    solution=[
        NEXT,
        pin("j1", "a", "E:7"),
        pin("j1", "b", "F:7"),
        place("r2", "H:7"),
        place("led2", "G:12"),
        pin("j2", "a", "J:13"),
        pin("j2", "b", "B-:15"),
    ],
)

# ---------------------------------------------------------------- Project 3: Measure and fix
lab(
    "p3",
    12,
    "Measure voltage",
    "measure",
    "The voltages around a loop add up to the battery's voltage.",
    preplaced=[BATTERY, CONN, FEED, R1, LED1, RET, METER],
    tray=[],
    instrument=MULTI,
    overview=METER_OVERVIEW,
    steps=[
        do(
            "dial",
            "Dial",
            "This is a multimeter, a tool that measures electricity. Turn its round dial to the 20 printed under V⎓, the 20-volt range. Volts (V) tell you how hard the battery is pushing.",
            meter_mode("V"),
            hints=[
                dial_to(DIAL_V20),
                "Pick the 20, not the 2 next to it: the 2 setting only goes up to 2 V, too little for a 9 V battery.",
            ],
        ),
        do(
            "battery",
            "Battery",
            f"The probes are the meter's two pointed leads, one red and one black. Drag the red probe's tip to the glowing hole in {TOP_RAIL}, and the black probe's tip to the glowing hole in the bottom − rail, the very bottom row. That measures the whole battery.",
            meter_reads(8.95, 9.05),
            (0, -2, 84, 58),
            "T+:3",
            hints=[probes_in(f"the glowing ring in {TOP_RAIL}", BOTTOM_RAIL)],
            point_next="B-:3",
        ),
        do(
            "resistor",
            "Resistor",
            "Now measure across the resistor (the small striped part): red probe in hole A7 (row A, column 7), black probe in hole A12. Its two legs sit in columns 7 and 12.",
            meter_reads(6.95, 7.05),
            (10, 9, 36, 20),
            "A:7",
            hints=[
                "The red probe goes on the side nearer +, column 7.",
                probes_in(ring("A:7"), "any hole in column 12, such as A12"),
            ],
            point_next="A:12",
        ),
        predict(
            "guess",
            "Guess first, don't move the probes yet: the battery gives 9 V and the resistor uses 7 V. How many volts are across the LED, between the two glowing holes A12 and A13?",
            ["9 V", "7 V", "2 V", "0 V"],
            2,
            "The voltages around a loop add up to the battery's: 7 V + 2 V = 9 V.",
            point_at="A:12",
            point_next="A:13",
        ),
        do(
            "led",
            "LED",
            "Check your guess: red probe in hole A12, black probe in hole A13. The LED's legs sit in columns 12 and 13.",
            meter_reads(1.95, 2.05),
            (22, 9, 22, 20),
            "A:12",
            hints=[probes_in(ring("A:12"), "any hole in column 13, such as A13")],
            point_next="A:13",
        ),
    ],
    goal=goal("Three readings"),
    hints=[],
    solution=[
        turn_dial("V"),
        pin("meter", "red", "T+:3"),
        pin("meter", "black", "B-:3"),
        pin("meter", "red", "A:7"),
        pin("meter", "black", "A:12"),
        answer(2),
        pin("meter", "red", "E:12"),
        pin("meter", "black", "E:13"),
    ],
)

lab(
    "p3",
    13,
    "Measure current",
    "measure",
    "To measure current, you open the loop and let the electricity flow through the meter itself.",
    # Setting the jack makes the learner move the red lead by hand; without it, it follows the dial.
    preplaced=[BATTERY, CONN_OFF, FEED, R1, LED1, RET, part("meter", "meter", mode="V", jack="VΩ")],
    tray=[],
    instrument=MULTI,
    overview=METER_OVERVIEW,
    steps=[
        say(
            "intro",
            "To measure how much electricity flows, it has to flow through the meter. So we'll open a gap in the loop and let the meter fill it. The battery is unclipped while you set up, to keep things safe.",
        ),
        do(
            "dial",
            "Dial",
            "Turn the multimeter's round dial to mA, on its lower left. mA means milliamps, the unit for how much electricity is flowing.",
            meter_mode("mA"),
            hints=[dial_to(DIAL_MA)],
        ),
        do(
            "lead",
            "Red lead",
            "Now tap the socket marked mA, second from the left along the bottom of the meter, to move the red lead's plug into it. The dial picks what the meter shows, but current can only flow through the meter by the mA socket. On a real meter you pull the red plug out and push it into mA.",
            meter_jack("mA"),
            hints=[tap_jack("mA", "second from the left")],
        ),
        do(
            "open",
            "Make a gap",
            f"Pull the yellow jumper wire out: drag it off the board, from hole A7 (row A, column 7), and drop it {IN_TRAY}. Now there's a gap in the loop.",
            removed("feed"),
            (4, 0, 30, 28),
            hints=[f"Drag the yellow jumper off the board, from A7, and drop it {IN_TRAY}."],
        ),
        do(
            "bridge",
            "Fill the gap",
            f"Fill the gap with the meter. Drag the red probe (the meter's red pointed lead) to the glowing hole in {TOP_RAIL}, and the black probe to hole A7, where the jumper was.",
            all_of(
                fact_is("conn.at.cap", ""),
                fact_is("meter.at.red", "T+"),
                fact_is("meter.at.black", "U7"),
            ),
            (4, 0, 30, 28),
            "T+:8",
            hints=[
                "The current has to flow in through one probe and out through the other, so the meter takes the jumper's place.",
                probes_in(f"the glowing hole in {TOP_RAIL}", f"{ring('A:7')}, where the jumper's end was"),
            ],
            point_next="A:7",
        ),
        do(
            "measure",
            "Measure",
            f"Clip the battery back on: drag the snap connector's clip onto {BATTERY_RING}. Then read the meter's screen.",
            all_of(meter_mode("mA"), meter_reads(14.7, 15.1)),
            point_at="BAT",
            hints=[
                f"Drag the snap connector's clip back onto {BATTERY_RING}, then read the multimeter's screen."
            ],
        ),
        do(
            "back",
            "Lead back",
            "That's 14.9 mA. Now unclip the battery, then tap the VΩ socket, on the right along the bottom of the meter, to move the red lead back. Left in mA, the meter acts like a bare wire, so measuring volts next time would make a short circuit: + joined straight to − through the meter.",
            all_of(fact_is("conn.at.cap", ""), meter_jack("VΩ")),
            hints=[
                "Drag the snap connector's clip off the battery first.",
                tap_jack("VΩ", "the one on the right"),
            ],
        ),
    ],
    goal=goal("14.9 mA"),
    recover=[NEW_FUSE],
    hints=[],
    solution=[
        NEXT,
        turn_dial("mA"),
        plug_red_lead("mA"),
        remove("feed"),
        pin("meter", "red", "T+:3"),
        pin("meter", "black", "A:7"),
        CLIP_BATTERY,
        {"pin": ["conn", "cap"]},
        plug_red_lead("VΩ"),
    ],
)

BEEP = ["Beep", "No beep"]
BEEP_HINTS = ["It only beeps if a wire or one of the board's hidden metal strips joins the two places."]
lab(
    "p3",
    14,
    "Check the connections",
    "measure",
    "A continuity test, the meter's beep test, shows whether two points are joined, with the power off.",
    preplaced=[BATTERY, CONN_OFF, FEED, R1, LED1, RET, METER],
    tray=[],
    instrument=MULTI,
    overview=METER_OVERVIEW,
    steps=[
        do(
            "dial",
            "Dial",
            "Turn the multimeter's round dial to the beep mark •))), just below the dial. This setting is called continuity: the meter beeps when its probes (the red and black pointed leads) touch two points that are joined.",
            meter_mode("CONT"),
            hints=[dial_to(DIAL_BEEP)],
        ),
        say(
            "intro",
            "The battery is unclipped, because the beep test only works with the power off. A beep means the two points are joined. OL on the screen means they are not joined.",
        ),
        predict(
            "g1",
            f"Guess first, don't move anything yet: if the red probe touched {TOP_RAIL} and the black probe touched hole A7 (row A, column 7), would the meter beep? The two glowing spots show where.",
            BEEP,
            0,
            "The yellow jumper wire joins the top + rail to column 7, so the two spots are connected.",
            hints=BEEP_HINTS,
            point_at="T+:2",
            point_next="A:7",
        ),
        do(
            "c1",
            "Check 1",
            "Now try it: drag the red probe's tip to the glowing spot on the top + rail and the black probe's tip to the glowing A7.",
            probes_on("T+:2", "A:7"),
            (4, 0, 30, 28),
            "T+:2",
            point_next="A:7",
            hints=[
                f"Drag one probe's tip into {TOP_RAIL} and the other probe's tip to {ring('A:7')}."
            ],
        ),
        predict(
            "g2",
            "Guess again before moving anything: if the probes touched holes A7 and E7, the top and bottom of column 7's five holes, would the meter beep?",
            BEEP,
            0,
            "Both holes sit on the same hidden metal strip.",
            hints=BEEP_HINTS,
            point_at="A:7",
            point_next="E:7",
        ),
        do(
            "c2",
            "Check 2",
            "Now try it: leave the probe in A7 where it is, and move the other probe to the glowing hole E7.",
            probes_on("A:7", "E:7"),
            (8, 9, 26, 20),
            "E:7",
            hints=[f"Leave one probe in A7 and drag the other probe's tip to {ring('E:7')}."],
        ),
        predict(
            "g3",
            "Last guess, before moving anything: holes E7 and F7 sit either side of the gap down the middle of the board. If the probes touched them, would the meter beep?",
            BEEP,
            1,
            "The centre gap separates the two halves of the board, so they are not joined.",
            hints=BEEP_HINTS,
            point_at="E:7",
            point_next="F:7",
        ),
        do(
            "c3",
            "Check 3",
            "Now try it: leave the probe in E7 where it is, and move the other probe to the glowing hole F7, just below the centre gap.",
            probes_on("E:7", "F:7"),
            (8, 14, 26, 24),
            "F:7",
            hints=[
                f"Leave one probe in E7 and drag the other probe's tip to {ring('F:7')}, just below the centre gap."
            ],
        ),
    ],
    goal=goal("Three checks"),
    hints=[],
    solution=[
        turn_dial("CONT"),
        NEXT,
        answer(0),
        pin("meter", "red", "T+:3"),
        pin("meter", "black", "A:7"),
        answer(0),
        pin("meter", "red", "E:7"),
        answer(1),
        pin("meter", "black", "F:7"),
    ],
)

lab(
    "p3",
    15,
    "Find the fault",
    "fix",
    "Most faults are a part or wire one hole away from where it should be.",
    preplaced=[BATTERY, CONN, FEED, R1, LED1, jumper("ret", "black", "B:14", "B-:14"), METER],
    tray=[],
    instrument=MULTI,
    overview=METER_OVERVIEW,
    steps=[
        say(
            "intro",
            "Oh no, the LED is dark! Something on the way back to the battery isn't right. Can you spot it?",
        ),
        do(
            "unclip", "Unclip",
            "Unclip the battery: drag the snap connector's clip off it. The beep test only works with the power off.",
            fact_is("conn.at.cap", ""),
            hints=["Drag the snap connector's clip off the battery."],
        ),
        do(
            "dial", "Dial",
            "Turn the multimeter's round dial to the beep mark •))), just below the dial. This setting, called continuity, beeps when the meter's probes (its red and black pointed leads) touch two points that are joined.",
            meter_mode("CONT"),
            hints=[dial_to(DIAL_BEEP)],
        ),
        predict(
            "before", f"Guess first, don't move anything yet: the LED's short leg is in column 13. If one probe touched hole A13 (row A, column 13) and the other touched {BOTTOM_RAIL}, would the meter beep?",
            BEEP, 1, "The black jumper misses column 13, so the path is broken.", hints=BEEP_HINTS,
            point_at="A:13", point_next="B-:15",
        ),
        do(
            "check-before", "Check",
            "Now try it: red probe in the glowing hole A13, black probe on the glowing spot in the bottom − rail. OL on the screen means not joined, and there is no beep.",
            all_of(probes_on("A:13", "B-:15"), fact_is("meter.at.red", "U13")), (20, 9, 32, 45), "A:13",
            hints=[probes_in(ring("A:13"), BOTTOM_RAIL)],
            point_next="B-:15",
        ),
        do(
            "fix", "Fix",
            "Drag the red probe off the board. Then drag the black jumper wire's end from hole B14 to B13, into column 13 with the LED's short leg.",
            all_of(fact_is("meter.at.red", ""), fact_is("ret.at.a", "U13")),
            (20, 9, 32, 30), "B:13",
            hints=["Drag the red probe off the board, then drag the black jumper's end from B14 to the glowing B13 ring."],
        ),
        predict(
            "after", "Guess again before testing: with the jumper now in B13, would probes on hole A13 and the bottom − rail beep?",
            BEEP, 0, "The black jumper now joins column 13 to the bottom − rail.", hints=BEEP_HINTS,
            point_at="A:13", point_next="B-:15",
        ),
        do(
            "check-after", "Check again",
            "Now try it: put the red probe back in hole A13. The meter beeps if the path is joined.",
            probes_on("A:13", "B-:15"), (20, 9, 32, 45), "A:13",
            hints=[f"Leave the black probe on {BOTTOM_RAIL} and drag the red probe's tip to {ring('A:13')}."],
        ),
        do(
            "off", "Meter off",
            "Turn the meter's dial to OFF, at the top, before you clip the battery back on.", meter_mode("OFF"),
            hints=[dial_to(DIAL_OFF)],
        ),
        do(
            "test", "Test",
            "Clip the battery back on. Does the LED light?", led_good(), point_at="BAT",
            hints=[f"Drag the snap connector's clip onto {BATTERY_RING}."],
        ),
    ],
    goal=goal("LED lit", all_of(led_good())),
    goalSay="Follow the path from + round to − and fix what is wrong.",
    hints=[
        f"Follow the loop from {TOP_RAIL}: {LOOP}. Each part must share a column with the next.",
        "The LED's short leg is in C13. Is anything else in column 13?",
        "The black jumper has missed column 13 by one hole. Drag its end from B14 to B13.",
    ],
    solution=[
        NEXT, {"pin": ["conn", "cap"]}, turn_dial("CONT"), answer(1),
        pin("meter", "red", "A:13"), pin("meter", "black", "B-:15"),
        {"pin": ["meter", "red"]}, pin("ret", "a", "B:13"), answer(0),
        pin("meter", "red", "A:13"), turn_dial("OFF"), CLIP_BATTERY,
    ],
)

lab(
    "p3",
    16,
    "Mystery fault",
    "fix",
    "Check a circuit before powering it, then test one thing at a time.",
    preplaced=[BATTERY, CONN_OFF, FEED, R1, LED1, RET, METER],
    tray=[resistor(470, "spare")],
    instrument=MULTI,
    overview=METER_OVERVIEW,
    variants=[
        variant("LED reversed", [led(at="C:12", flipped=True)]),
        variant("Wrong resistor", [resistor(10000, "r1", "D:7")]),
        variant("Feed on the wrong rail", [jumper("feed", "yellow", "T-:8", "A:7")]),
        variant("Return one hole off", [jumper("ret", "black", "B:14", "B-:14")]),
        variant(
            "Resistor replaced by a wire", [jumper("wire", "white", "D:7", "D:12")], remove=["r1"]
        ),
    ],
    steps=[
        say(
            "intro",
            "Something's wrong with this circuit. Look it over carefully before you clip the battery on. The multimeter's beep test can help you check connections.",
        )
    ],
    goal=goal("LED lit safely", all_of(BATTERY_CLIPPED, led_good())),
    goalSay="Find the fault, fix it, then clip the battery on.",
    recover=[NEW_LED],
    hints=[
        f"Before you clip the battery on, follow the loop from {TOP_RAIL}: {LOOP}.",
        f"Read the resistor's bands: yellow, violet, brown is 470 Ω. A spare 470 Ω waits {IN_TRAY}.",
        f"The LED's long leg belongs in C12. If it faces the wrong way, {TURN_ROUND}.",
        "Check both ends of each jumper wire: yellow from the top + rail (the very top row, not the − row just below it) to hole A7, black from hole B13 to the bottom − rail.",
    ],
    solution=[
        variants(
            [NEXT, flip("led1"), CLIP_BATTERY],
            [NEXT, remove("r1"), place("spare", "D:7"), CLIP_BATTERY],
            [NEXT, pin("feed", "a", "T+:8"), CLIP_BATTERY],
            [NEXT, pin("ret", "a", "B:13"), CLIP_BATTERY],
            [NEXT, remove("wire"), place("spare", "D:7"), CLIP_BATTERY],
        )
    ],
)

# ---------------------------------------------------------------- Project 4: Mix colours
SW_ON = part("sw", "switch", at="C:5", pos=1)
FEED6 = jumper("feed", "yellow", "T+:6", "A:6")
lab(
    "p4",
    17,
    "Read a circuit diagram",
    "identify",
    "A diagram shows what is connected to what, not where it sits on the board.",
    preplaced=[BATTERY, CONN, FEED6, SW_ON, R1, LED1, RET],
    tray=[],
    card=CIRCUIT_DIAGRAM | {"names": False},
    steps=[
        pick_step(
            "match",
            "Match",
            "Match each symbol on the diagram card to its part on the bench.",
            [
                pick_round(
                    "Which part on the bench does the highlighted symbol stand for? Tap that part.",
                    ["battery"],
                    highlight="symbol:battery",
                ),
                pick_round("And this one?", ["r1"], highlight="symbol:resistor"),
                pick_round("This one?", ["led1"], highlight="symbol:led"),
                pick_round("One more.", ["sw"], highlight="symbol:switch"),
                pick_round(
                    "Now the other way: tap the symbol on the card for the highlighted part.",
                    ["symbol:led"],
                    highlight="led1",
                ),
                pick_round("And this part?", ["symbol:switch"], highlight="sw"),
            ],
        )
    ],
    goal=goal("Six matches"),
    hints=[
        "The long and short plates are the battery, with + on the long one. The zigzag is the resistor. The triangle with arrows is the LED. The line lifting off a gap is the switch.",
        "When a symbol is highlighted, tap that part on the bench. When a part on the bench is highlighted, tap its symbol on the card.",
    ],
    solution=[
        pick("battery"),
        pick("r1"),
        pick("led1"),
        pick("sw"),
        pick("symbol:led"),
        pick("symbol:switch"),
    ],
)

RGB = part("rgb1", "rgb", at="C:12")
RGB_HOLES = ["C:12", "C:13", "C:14", "C:15"]
"""The RGB LED's legs, left to right: red, the shared −, green, blue."""
NEW_RGB = [
    replacement(f"rgb1.{channel}.burned", "Fit a new RGB LED", "rgb1") for channel in RGB_CHANNELS
]
RGB_METER = readout("rgb", "rgb1", "Channel currents")


def channel_good(channel: str) -> dict:
    return status_is(f"rgb1.{channel}", GOOD)


lab(
    "p4",
    18,
    "Light one colour",
    "build",
    "An RGB LED is three LEDs in one case with a shared leg.",
    preplaced=[BATTERY, CONN],
    tray=[part("rgb1", "rgb"), resistor(470, "rr"), jumper("j1", "black"), jumper("j2", "yellow")],
    instrument=RGB_METER,
    steps=[
        say(
            "intro",
            "This LED is three in one: red, green and blue, sharing one − leg. The longest leg is the shared one.",
        ),
        do(
            "rgb",
            "LED",
            f"Drag the RGB LED {FROM_TRAY} so its four legs go in holes C12, C13, C14 and C15 (row C, columns 12 to 15).",
            placed("rgb1", RGB_HOLES),
            (22, 9, 26, 20),
            "C:12",
            hints=[drag_from_tray("RGB LED", legs_in(RGB_HOLES))],
        ),
        do(
            "ground",
            "Shared leg",
            f"Join its longest leg, in column 13, to −: plug the black jumper wire into hole A13 and into {BOTTOM_RAIL}.",
            joined("A:13", "B-:2"),
            (22, 9, 30, 46),
            "A:13",
            hints=[
                "The longest leg is second from the left, in column 13.",
                run_from_tray("black jumper", ring("A:13"), BOTTOM_RAIL),
            ],
        ),
        do(
            "feed",
            "Power in",
            f"Bring + to column 7: plug the yellow jumper wire into {TOP_RAIL} and into hole A7.",
            joined("T+:2", "A:7"),
            (4, 0, 30, 28),
            "A:7",
            hints=[run_from_tray("yellow jumper", TOP_RAIL, ring("A:7"))],
        ),
        do(
            "red",
            "Red",
            f"Now drag the 470 Ω resistor {FROM_TRAY} so its legs go in holes B7 and B12. It carries power to the red leg, in column 12.",
            all_of(placed("rr", ["B:7", "B:12"]), channel_good("red")),
            (10, 9, 36, 20),
            "B:7",
            hints=[
                "Each colour needs its own resistor, just like a single LED.",
                drag_from_tray("470 Ω resistor", legs_in(["B:7", "B:12"])),
            ],
        ),
    ],
    goal=goal("Red lit", all_of(channel_good("red"))),
    recover=NEW_RGB,
    hints=[],
    solution=[
        NEXT,
        place("rgb1", "C:12"),
        pin("j1", "a", "A:13"),
        pin("j1", "b", "B-:14"),
        pin("j2", "a", "T+:8"),
        pin("j2", "b", "A:7"),
        place("rr", "B:7"),
    ],
)

RGB_BASE = [
    BATTERY,
    CONN,
    RGB,
    jumper("gnd", "black", "A:13", "B-:14"),
    jumper("feedr", "yellow", "T+:8", "A:7"),
    resistor(470, "rr", "B:7"),
]
"""Lab 18's finished circuit: the RGB LED with its red channel lit."""
lab(
    "p4",
    19,
    "Mix two colours",
    "predict",
    "Coloured lights add together: red and green make yellow, and all three make white.",
    preplaced=RGB_BASE,
    tray=[resistor(470, "rg"), resistor(470, "rb"), jumper("j3", "green"), jumper("j4", "white")],
    instrument=RGB_METER,
    steps=[
        predict(
            "g1",
            "Guess first: red light plus green light makes…?",
            ["Brown", "Yellow", "White"],
            1,
            "Mixing light is not like mixing paint. Red and green light together look yellow.",
        ),
        do(
            "green",
            "Green",
            f"Power the green leg, in column 14: plug the green jumper wire into {TOP_RAIL} and hole A9 (row A, column 9). Then put a 470 Ω resistor's legs in holes D9 and D14.",
            channel_good("green"),
            (14, 0, 34, 28),
            "D:9",
            hints=[
                "The green leg is the third leg, in column 14.",
                f"Run the green jumper from the top + rail to A9. Then drag a 470 Ω resistor {FROM_TRAY} {legs_in(['D:9', 'D:14'])}.",
            ],
        ),
        predict(
            "g2",
            "Guess again: now add blue light too. All three together make…?",
            ["Black", "Purple", "White"],
            2,
            "Red, green and blue light together look white.",
        ),
        do(
            "blue",
            "Blue",
            "Power the blue leg, in column 15: plug the white jumper wire into the top + rail and hole A10. Then put the other 470 Ω resistor's legs in holes E10 and E15.",
            channel_good("blue"),
            (14, 0, 34, 28),
            "E:10",
            hints=[
                "The blue leg is the last leg, in column 15.",
                f"Run the white jumper from the top + rail to A10. Then drag the other 470 Ω resistor {FROM_TRAY} {legs_in(['E:10', 'E:15'])}.",
            ],
        ),
    ],
    goal=goal("White light", all_of(*[channel_good(channel) for channel in RGB_CHANNELS])),
    reactions={status_reaction("*", GOOD): ""},
    recover=NEW_RGB,
    hints=[],
    solution=[
        answer(1),
        pin("j3", "a", "T+:9"),
        pin("j3", "b", "A:9"),
        place("rg", "D:9"),
        answer(2),
        pin("j4", "a", "T+:10"),
        pin("j4", "b", "A:10"),
        place("rb", "E:10"),
    ],
)

# Lab 20's solution turns each dial to the setting that gives the target brightness. These numbers
# mirror the circuit solver (fields/electronics): brightness = (mA / RATED_MA) ^ 0.6.
LED_RATED_MA = 20
BRIGHTNESS_EXPONENT = 0.6
SERIES_OHMS = 470
POT_OHMS = 5000  # DEFAULT_POT_OHMS: the lab's dials don't set their own value.
BATTERY_VOLTS = 9
CHANNEL_DROP_VOLTS = {"red": 2, "green": 3, "blue": 3}
BRIGHTNESS_TOLERANCE = 0.12


def pot_position(brightness: float, channel: str) -> float:
    """Where to turn a channel's dial (0 to 1) for a brightness, by inverting the solver's formula."""
    volts = BATTERY_VOLTS - CHANNEL_DROP_VOLTS[channel]
    ma = LED_RATED_MA * brightness ** (1 / BRIGHTNESS_EXPONENT)
    return round(((volts / (ma / 1000)) - SERIES_OHMS) / POT_OHMS, 4)


COLOUR_TARGETS = [
    ("orange", 0.80, 0.35, 0.18),
    ("purple", 0.60, 0.18, 0.60),
    ("sky blue", 0.25, 0.50, 0.72),
]
"""Colour name and the red, green and blue brightness that mixes it."""


def brightness_near(channel: str, target: float) -> dict:
    return fact(
        f"rgb1.{channel}.brightness",
        min=round(target - BRIGHTNESS_TOLERANCE, 2),
        max=round(target + BRIGHTNESS_TOLERANCE, 2),
    )


def colour_match_step(name: str, red: float, green: float, blue: float) -> dict:
    """A "do" step whose chip shows the colour to match; done once all three channels hold for a second."""
    return {
        "id": "match-" + name.replace(" ", "-"),
        "kind": "do",
        "label": name.capitalize(),
        "chip": f"{red},{green},{blue}",
        "say": f"Turn the three trimmers' white rotors until the LED's colour matches the {name} chip.",
        "doneWhen": hold(
            all_of(
                brightness_near("red", red),
                brightness_near("green", green),
                brightness_near("blue", blue),
            ),
            1000,
        ),
    }


def colour_match_solution(red: float, green: float, blue: float) -> list[dict]:
    return [
        turn("potr", pot_position(red, "red")),
        turn("potg", pot_position(green, "green")),
        turn("potb", pot_position(blue, "blue")),
        wait(1200),
    ]


lab(
    "p4",
    20,
    "Match the colour",
    "tune",
    "Any colour can be mixed by setting how much current each of the three LEDs gets.",
    preplaced=[
        BATTERY,
        CONN,
        part("rgb1", "rgb", at="C:20"),
        jumper("gnd", "black", "E:21", "B-:20"),
        jumper("fr", "red", "T+:3", "A:2"),
        part("potr", "pot", at="E:2", p=0.5),
        resistor(470, "rr", "A:3"),
        jumper("wr", "red", "B:8", "A:20"),
        jumper("fg", "green", "T+:4", "F:2"),
        part("potg", "pot", at="J:2", p=0.5),
        resistor(470, "rg", "F:3"),
        jumper("wg", "green", "J:8", "E:22"),
        jumper("fb", "white", "T+:10", "A:10"),
        part("potb", "pot", at="E:10", p=0.5),
        resistor(470, "rb", "A:11"),
        jumper("wb", "white", "B:16", "A:23"),
    ],
    tray=[],
    instrument=RGB_METER,
    steps=[
        say(
            "intro",
            "Each trimmer (the small square part with a white rotor) sets how much current one colour gets. The top-left trimmer is red, the one below it green, and the one to its right blue.",
        )
    ]
    + [colour_match_step(*target) for target in COLOUR_TARGETS],
    goal=goal("Three colours matched"),
    reactions={
        status_reaction("*", GOOD): "",
        status_reaction("*", DIM): "",
        status_reaction("*", FAINT): "",
    },
    hints=[
        "Turn a trimmer's white rotor a little at a time. The top-left trimmer sets red, the one below it green, and the one to its right blue.",
        "Turning a rotor up adds resistance and dims that colour; turning it down brightens it. Set the chip's strongest colour first, then the other two.",
    ],
    solution=[NEXT]
    + [
        action
        for _, red, green, blue in COLOUR_TARGETS
        for action in colour_match_solution(red, green, blue)
    ],
)

# ---------------------------------------------------------------- catalog and part texts
PROJECTS = [
    ("p1", "Light an LED", "Build your first working circuit, one connection at a time."),
    (
        "p2",
        "Read and control",
        "Read resistor values, then control light with a button and a trimmer you turn.",
    ),
    ("p3", "Measure and fix", "Use a multimeter to measure a circuit and track down faults."),
    ("p4", "Mix colours", "Read circuit diagrams and mix any colour with an RGB LED."),
]

PARTS = {
    "battery": (
        "9 V battery",
        "The energy source. It pushes current out of its + terminal, around the circuit and back in at −.",
        "A battery stores energy as chemicals and releases it as electricity when there is a complete path between its two terminals. The 9 on the label is its voltage: how hard it pushes. Current leaves the + terminal, travels through everything in the circuit, and returns to the − terminal. If the path is broken anywhere, nothing flows. On a 9 V battery the small round terminal is + and the larger six-sided one is −. Never join the two terminals directly with a wire. With nothing to limit it, a large current flows, the battery heats up, and it can be damaged.",
    ),
    "connector": (
        "Snap connector",
        "Clips onto the battery so its power can reach the board through two leads.",
        "A 9 V battery has two studs on top that are awkward to wire to. The snap connector presses onto both at once and brings them out as two flexible leads: red for + and black for −. It only fits one way, because one stud is round and the other is six-sided. Unclipping it is the quickest way to switch everything off, which is what you should do before changing a circuit you are unsure about.",
    ),
    "breadboard": (
        "Breadboard",
        "A board for building circuits without solder. Holes are joined underneath in rows and columns.",
        "A breadboard lets you build and change a circuit by pushing parts into holes. Under the plastic are metal strips that grip whatever you insert and join certain holes together. Along the top and bottom, each long rail is one strip running the length of the board; these usually carry + (red line) and − (blue line) so power is available everywhere. In the middle, each short column of five holes is one strip. The groove down the centre separates the upper five from the lower five, so they are not joined. Two legs pushed into the same strip are connected, exactly as if you had twisted them together.",
    ),
    "jumper": (
        "Jumper wire",
        "Joins two holes so current can pass between them.",
        "A jumper is a short wire with a stiff metal pin at each end. It carries current from one strip of the breadboard to another. The plastic coating is insulation: it stops the wire touching anything by accident. Its colour makes no electrical difference. People use red for + and black for − by habit, because it makes mistakes easier to spot when a circuit grows. A jumper has almost no resistance, so it does nothing to limit current. That is why joining + straight to − with one is a short circuit.",
    ),
    "resistor": (
        "Resistor",
        "Limits current. More ohms means less current. The colour bands show its value.",
        "A resistor makes it harder for current to flow, a bit like a narrow section in a pipe. Its resistance is measured in ohms, written Ω. With the same battery, doubling the resistance halves the current. That relationship is Ohm's law: current equals voltage divided by resistance. Resistors are too small to print numbers on, so the value is shown by coloured bands. The first two bands are digits, the third says how many zeros to add, and the last, usually gold, is the tolerance. Yellow, violet, brown means 4, 7 and one zero: 470 Ω. A resistor works the same either way round.",
    ),
    "led": (
        "LED",
        "Lights when current passes through it one way only. The longer leg is +.",
        "LED stands for light-emitting diode. Inside the clear case is a tiny chip that glows when current passes through it. A diode lets current through in one direction only, so an LED has a + leg and a − leg. The longer leg is +. Put in backwards, it simply stays dark. Once it is on, an LED does almost nothing to limit current itself, so it will take as much as the circuit allows. This red one is made for about 20 mA. Much more than that overheats the chip and destroys it in a fraction of a second, which is why it always needs a resistor in the same loop.",
    ),
    "switch": (
        "Slide switch",
        "Opens or closes the path. Open means a gap, so no current flows.",
        "A switch is a gap you can close on purpose. Inside, a small metal contact slides between positions. In one position it bridges the middle pin and one outer pin, completing the path. In the other it bridges the middle pin and the opposite outer pin. If your circuit uses the middle pin and only one outer pin, the switch is on in one position and off in the other. Because a circuit is a single loop, opening it anywhere stops the current everywhere at once. That is why one switch can turn off a whole circuit.",
    ),
    "button": (
        "Push button",
        "Closes the path only while you hold it down.",
        "A push button is a switch with a spring. Pressing it pushes a metal dome onto two contacts and joins them; letting go lets the spring open the gap again. This small square type has four legs, but they are really two pairs: the legs within each pair are always joined inside the case. Pressing the button joins one pair to the other. On a breadboard it sits across the centre groove so that each leg lands on its own strip. Doorbells, keyboards and game controllers all use buttons like this.",
    ),
    "pot": (
        "Trimmer potentiometer",
        "A resistor you can change by turning its rotor.",
        "Inside a potentiometer is a curved track of resistive material with a pin at each end, and a sliding contact, the wiper, joined to the middle pin. Turning the rotor moves the wiper along the track. The resistance between the middle pin and one end rises as the wiper moves away from that end, and the resistance to the other end falls by the same amount. Use the middle pin and one end, and you have a resistor you can adjust from almost nothing up to its full value, 5 kΩ for this one. This kind is a trimmer: a small square one for circuit boards, set with a fingertip or a small screwdriver in its slot. You will also meet rotary potentiometers, with a round shaft that takes a knob, used for volume controls, and slide potentiometers, with a straight track and a sliding knob, as on a mixing desk. All three work the same way inside.",
    ),
    "meter": (
        "Multimeter",
        "Measures voltage, current and whether two points are connected.",
        "A multimeter is several measuring tools in one, and the dial picks which. On V it measures volts: touch the probes, the pointed ends of its red and black leads, to two points to see how hard the electricity is pushing between them. The 20 range reads up to 20 V; the 2 range reads small voltages more finely, up to 2 V. On mA it measures how much electricity flows, but the flow has to pass through the meter, so you open the loop, move the red lead to the socket marked mA, and put the meter in the gap. With the red lead in mA, never put the probes straight across a battery: that's a short circuit and it blows the meter's fuse. Move it back to VΩ when you're done. On the beep setting it beeps when two points are connected, with the power off. The black lead always goes in the socket marked COM.",
    ),
    "rgb": (
        "RGB LED",
        "Three LEDs in one case: red, green and blue, sharing one leg.",
        "An RGB LED holds three tiny chips, one red, one green and one blue, close together under a single lens. Because they are so close, your eye blends their light into one colour. This kind is called common cathode: the three chips share one − leg, the longest of the four, and each has its own + leg. Each colour needs its own resistor, because each chip is a separate LED that can burn out. Light the red and green together and you see yellow. Add blue and you get white. Every pixel on a phone screen is three tiny lights like these.",
    ),
}
"""Each Electronics part's name, short explanation and long explanation, by part type."""
CUTAWAYS = {
    "breadboard": "cutaways/breadboard.png",
    "resistor": "cutaways/resistor.png",
    "led": "cutaways/led.png",
    "switch": "cutaways/switch.png",
    "button": "cutaways/button.png",
    "pot": "cutaways/potentiometer.png",
    "rgb": "cutaways/rgb_led.png",
}
"""The cutaway picture of each part that has one, shown with its long explanation."""

REACTIONS = {
    status_reaction("*", GOOD): "Lit and safe. The LED's limit is 20 mA.",
    status_reaction("*", DIM): "Safe but dim. Fewer ohms would let more current through.",
    status_reaction("*", FAINT): "Barely glowing. This resistance is far too large.",
    status_reaction(
        "*", "OVER"
    ): "It works, but that is above the LED's 20 mA limit. Use more ohms.",
    status_reaction("*", "BURNING"): "Far too much current!",
    "event:*.burned": "{peakmA} mA is {peakTimes} times the LED's 20 mA limit, so it overheated. Fit a new one and use more ohms.",
    status_reaction(
        "*", "REVERSED"
    ): f"The LED is in backwards, so no current flows. Its longer leg must face the + side: unclip the battery, then {TURN_ROUND}.",
    status_reaction(
        "*", "BRIDGED"
    ): "Something joins both legs of the LED, so the current goes round it and it stays dark. With the battery unclipped, move the wire that bridges it.",
    status_reaction(
        "*", "BYPASSED"
    ): "Something joins both legs of the resistor, so the current goes round it instead of through it. With the battery unclipped, move the wire that bridges it.",
    status_reaction(
        "circuit", "SHORT"
    ): "Short circuit! That joins + straight to −, so the battery heats up. Unclip the battery, then move that wire.",
    "event:fuse.blown": "The meter's fuse just blew. With the red lead in mA, the meter is almost a bare wire, so across a battery it's a short circuit through the meter, whatever the dial says. Measure volts with the red lead in VΩ.",
    status_reaction(
        "meter", "LEAD"
    ): "The meter reads 0 because the red lead isn't in the mA socket. With the battery unclipped, tap the socket marked mA to move it there.",
    status_reaction(
        "meter", "NEG"
    ): "The minus sign means your probes are the other way round. Nothing is harmed.",
    status_reaction("meter", "BEEP"): "Beep. Those two points are joined.",
}
"""What Puff-Puff says, in every Electronics lab, when the bench shows each of these."""


def main() -> None:
    stage_pack_versions()
    add_safety_curriculum(ELECTRONICS, [BATTERY, CONN, FEED, R1, LED1, RET])
    ELECTRONICS.write_labs()
    print(f"wrote {len(ELECTRONICS.labs)} labs")

    # This script starts the catalog afresh; make_hardware_labs.py then appends PC Hardware.
    catalog_entry = ELECTRONICS.catalog_entry(
        "Electronics", "Build, measure and fix real circuits on a breadboard.", PROJECTS
    )
    write_json(CORE_DIR / "catalog.json", {"fields": [catalog_entry]})

    part_texts = {
        part_type: {
            "name": name,
            "short": short,
            "long": long_text,
            "cutaway": CUTAWAYS.get(part_type, ""),
        }
        for part_type, (name, short, long_text) in PARTS.items()
    }
    write_json(ELECTRONICS.parts_dir() / "parts.json", part_texts)
    write_json(ELECTRONICS.parts_dir() / "reactions.json", REACTIONS)
    print(f"wrote catalog and {len(part_texts)} part texts")


if __name__ == "__main__":
    main()
