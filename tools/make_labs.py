#!/usr/bin/env python3
"""Writes the Electronics lab files, the catalog and the Electronics part texts.

Edit the lab definitions here, then rebuild every pack:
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
)

OVERVIEW = {"x": -42, "y": -4, "w": 128, "h": 64}
METER_OVERVIEW = {"x": -42, "y": -44, "w": 206, "h": 146}
"""Zoomed out far enough to show the multimeter beside the board."""

ELECTRONICS = LabBook("electronics", workspace={"type": "breadboard-half"}, overview=OVERVIEW)
lab = ELECTRONICS.add

# ---------------------------------------------------------------- parts

GOOD, OFF, DIM, FAINT = "GOOD", "OFF", "DIM", "FAINT"
"""LED statuses the circuit solver reports. GOOD means lit at a safe current."""

RGB_CHANNELS = ("red", "green", "blue")
METER_MODES = ["OFF", "V", "mA", "CONT"]
"""The multimeter dial's positions, in order (ElectronicsField.METER_MODES)."""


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

# ---------------------------------------------------------------- Project 1: Light an LED
lab(
    "p1",
    1,
    "Power the board",
    "build",
    "Electricity only flows around a complete loop, out of the battery's + and back into its −. The long rows along the edges, called rails, spread that power along the board.",
    preplaced=[BATTERY],
    tray=[part("conn", "connector")],
    steps=[
        do(
            "snap",
            "Connect the battery",
            "Start here: drag the battery clip from Parts onto the two bumps at the top of the battery. The clip only fits one way.",
            BATTERY_CLIPPED,
            (-40, -3, 34, 20),
            "BAT",
        ),
        do(
            "red",
            "Red lead",
            "Now plug the red wire into the top row of holes, next to the red line. That whole row is now connected to +.",
            fact_is("conn.at.red", "T+"),
            (-40, -3, 62, 20),
            "T+:2",
        ),
        do(
            "black",
            "Black lead",
            "Last one: the black wire goes in the bottom row, next to the blue line. That row is connected to −.",
            fact_is("conn.at.black", "B-"),
            (-40, 36, 62, 22),
            "B-:2",
        ),
    ],
    goal=goal(
        "Rails powered",
        all_of(BATTERY_CLIPPED, fact_is("conn.at.red", "T+"), fact_is("conn.at.black", "B-")),
    ),
    hints=[
        "The clip only fits one way round: one bump is round and the other has six sides.",
        "Red goes beside the red line at the top. Black goes beside the blue line at the bottom.",
    ],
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
            "Connect the yellow jumper from the top rail to A7. The red battery lead already powers the rail. Letters and numbers name each hole, like squares on a map.",
            joined("T+:2", "A:7"),
            (4, 0, 30, 28),
            "A:7",
            hints=["Start at the yellow jumper in Parts, then use the glowing A7 ring."],
        ),
        predict(
            "guess",
            "Which of these holes is now connected to +?",
            ["B7", "A8", "F7", "None of them"],
            0,
            "B7 is in the same column of five as A7, so it shares the same metal strip.",
            hints=["Picture a narrow metal strip running behind A7 through E7."],
        ),
        # The only probe step: the learner taps holes and the board says which ones are live.
        {
            "id": "test",
            "kind": "probe",
            "label": "Test",
            "say": "Now test your guess. B7, C7 and D7 share the same hidden strip as A7, so they are all connected to +. Check those three, then try G7 below the middle gap.",
            "need": {"live": 3, "dead": 1},
            "filter": "7",
            "checks": ["B7", "C7", "D7", "G7"],
            "hints": [
                "Check B7, C7 and D7 above the centre gap first.",
                "Then try G7 below the gap: it is not on the same strip.",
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
    "An LED only lights up one way round: the longer leg goes towards +.",
    preplaced=[BATTERY, CONN, FEED, R1, RET],
    tray=[led()],
    instrument=AMMETER,
    steps=[
        predict(
            "guess",
            "An LED has a long leg and a short leg. Which one goes toward +?",
            ["The long leg", "The short leg", "It does not matter"],
            0,
            "The long leg goes towards +. If an LED is in the wrong way round, it just stays dark.",
        ),
        do(
            "led",
            "LED",
            "Put the LED in holes C12 and C13. Tap it first if you need to turn it round.",
            led_good(),
            (22, 9, 22, 20),
            "C:12",
        ),
        say(
            "measure",
            "It's glowing! That means electricity is flowing all the way round the loop. The number at the top shows how much is flowing, in milliamps (mA).",
        ),
    ],
    goal=goal("LED lit", all_of(led_good())),
    whatIf="Flip it and see what happens.",
    hints=[
        "The long leg belongs in column 12, where the resistor ends.",
        "If it is dark, lift it out, tap it to turn it round, and put it back.",
    ],
    solution=[answer(0), place("led1", "C:12"), NEXT],
)

lab(
    "p1",
    4,
    "Choose the right resistor",
    "choose",
    "Too little resistance lets too much current through and destroys parts.",
    preplaced=[BATTERY, CONN, FEED, LED1, RET],
    tray=[resistor(100), resistor(470), resistor(2200), resistor(10000)],
    instrument=AMMETER,
    steps=[
        predict(
            "guess",
            "A resistor holds back the flow of electricity. Which one lets just enough through to light the LED safely, between 10 and 20 mA?",
            ["100 Ω", "470 Ω", "2.2 kΩ", "10 kΩ"],
            1,
            "470 Ω gives about 15 mA: nice and bright, and safe. 100 Ω lets far too much through and burns the LED out. The bigger ones are safe but make it dimmer.",
        ),
        do(
            "place",
            "Resistor",
            "Now put a resistor across the gap, from column 7 to column 12.",
            placed("resistor"),
            (10, 9, 36, 20),
            "D:7",
        ),
    ],
    goal=goal("10–20 mA", all_of(led_good())),
    recover=[NEW_LED],
    whatIf="You found the safe one. Now try the 100 Ω and watch the meter.",
    hints=[
        "The more ohms, the less electricity gets through.",
        "Quick maths: (9 V − 2 V) ÷ ohms gives the current. You want it between 10 and 20 mA.",
    ],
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
            "Push the switch into C5, C6 and C7.",
            placed("sw", ["C:5", "C:6", "C:7"]),
            (4, 9, 30, 20),
            "C:5",
        ),
        do(
            "feed",
            "Feed",
            "Give the switch power: connect a jumper from the top rail to A6. That's the column with the switch's middle leg.",
            joined("T+:2", "A:6"),
            (4, 0, 30, 28),
            "A:6",
        ),
        do("slide", "Slide", "Slide the switch and watch the LED.", led_good(), (4, 9, 44, 20)),
    ],
    goal=goal("On, off, on", sequence(led_good(), led_off(), led_good())),
    goalSay="Slide it off and on again.",
    hints=[
        "The switch's middle leg is the one that's always connected.",
        "The jumper must end in column 6.",
    ],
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
    card=CIRCUIT_DIAGRAM,
    steps=[
        say("intro", "No steps this time. Build the circuit on the card. Tap me if you get stuck.")
    ],
    goal=goal(
        "Lit through the switch",
        sequence(led_good(), all_of(led_off(), fact_is("sw.placed", True)), led_good()),
    ),
    goalSay="Build the loop on the card, then switch it off and on.",
    recover=[NEW_LED],
    hints=[
        "Start with power: connector on the battery, red lead to the top rail, black lead to the bottom rail.",
        "Feed a column from the top rail. The switch's middle pin goes in that column.",
        "After the switch come the resistor and the LED, one after the other. Long leg toward +.",
        "Finish the loop: a jumper from the LED's short leg back to the bottom rail.",
    ],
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
            "Find the resistors.",
            [
                pick_round(
                    "Find the 470 Ω resistor. Yellow is 4, violet is 7, brown adds one zero.",
                    ["r470"],
                ),
                pick_round("Now find the 10 kΩ. That is 1, 0 and three zeros.", ["r10k"]),
                pick_round("Last one: the 220 Ω.", ["r220"]),
            ],
        ),
        do(
            "fit",
            "Fit",
            "Now fit the one that lights the LED safely.",
            placed("resistor"),
            (10, 9, 36, 20),
            "D:7",
        ),
    ],
    goal=goal("10–20 mA", all_of(led_good())),
    recover=[NEW_LED],
    hints=[
        "Black 0, brown 1, red 2, orange 3, yellow 4, green 5, blue 6, violet 7, grey 8, white 9.",
        "You already know which value is safe for this LED.",
    ],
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
            "The button sits across the gap in the middle of the board. Put it in columns 5 and 7.",
            placed("btn", ["E:5", "F:5", "E:7", "F:7"]),
            (4, 14, 30, 24),
            "E:5",
        ),
        do(
            "feed",
            "Feed",
            "Connect a jumper from the top rail to column 5, so the button gets power.",
            joined("T+:2", "A:5"),
            (4, 0, 30, 28),
            "A:5",
        ),
        do("hold", "Hold", "Now hold the button down.", led_good(), (4, 9, 44, 30)),
    ],
    goal=goal("Press twice", sequence(led_good(), led_off(), led_good(), led_off())),
    goalSay="Let go, then press it once more.",
    hints=[
        "The button's four legs need two columns on each side of the groove.",
        "Power has to reach the button's left side, column 5.",
    ],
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
            "Dial",
            "The dial goes in C7, C8 and C9.",
            placed("pot", ["C:7", "C:8", "C:9"]),
            (8, 9, 30, 20),
            "C:7",
        ),
        do(
            "link",
            "Link",
            "Connect the dial's middle leg to the resistor with a jumper from E8 to E10.",
            joined("E:8", "E:10"),
            (8, 9, 30, 20),
            "E:8",
        ),
        predict(
            "guess",
            "Turning the dial up adds resistance. What happens to the LED?",
            ["It gets brighter", "It gets dimmer", "Nothing"],
            1,
            "More resistance means less current, so less light.",
        ),
        do(
            "tune",
            "Tune",
            "Turn the dial until the meter reads 5 mA.",
            hold(fact("led1.mA", min=4.5, max=5.5), 1000),
            (8, 9, 44, 20),
        ),
    ],
    goal=goal("5 mA", all_of(fact("led1.mA", min=4.5, max=5.5))),
    reactions={status_reaction("led1", DIM): "", status_reaction("led1", GOOD): ""},
    recover=[NEW_LED],
    whatIf="The 470 Ω is the LED's bodyguard. Swap it for a plain wire and turn the dial right down.",
    hints=[
        "Turn slowly and watch the meter.",
        "5 mA is a little under a quarter of the way round.",
    ],
    solution=[
        place("pot", "C:7"),
        pin("j1", "a", "E:8"),
        pin("j1", "b", "E:10"),
        answer(1),
        turn("pot", 0.186),
        wait(1200),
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
            "Add a second LED in the same loop. What happens?",
            ["Both are as bright as before", "Both are dimmer", "The second one stays dark"],
            1,
            "Each LED uses 2 V, so less voltage is left to push current through both.",
        ),
        do(
            "move",
            "Move",
            "Make room: lift the black jumper out of B13 and put that end in A14.",
            fact_is("ret.at.a", "U14"),
            (26, 9, 20, 20),
            "A:14",
        ),
        do(
            "led",
            "LED",
            "Put the new LED in D13 and D14, right after the first.",
            placed("led2", ["D:13", "D:14"]),
            (26, 9, 20, 20),
            "D:13",
        ),
    ],
    goal=goal("Both lit", all_of(led_good("led1"), led_good("led2"))),
    reactions={
        status_reaction(
            "led2", GOOD
        ): "Each LED uses 2 V, so less is left to push current: (9 V − 2 V − 2 V) ÷ 470 Ω = 10.6 mA.",
        status_reaction("led1", GOOD): "",
    },
    hints=[
        "The current must leave the first LED's short leg and enter the second LED's long leg.",
        "Both LEDs face the same way: long leg toward +.",
    ],
    solution=[answer(1), pin("ret", "a", "A:14"), place("led2", "D:13")],
)

lab(
    "p2",
    11,
    "Two LEDs side by side",
    "build",
    "Side-by-side paths each get the full voltage, and their currents add up.",
    preplaced=[BATTERY, CONN, FEED, R1, LED1, RET],
    tray=[jumper("j1", "yellow"), resistor(470, "r2"), led("led2"), jumper("j2", "black")],
    instrument=readout("ammeter", "battery.mA", "Estimated battery current"),
    steps=[
        say("intro", "This time give the second LED its own path, with its own resistor."),
        do(
            "cross",
            "Cross",
            "The gap splits the board in two. Use a jumper from E7 to F7 to carry power across it.",
            joined("A:7", "F:7"),
            (8, 9, 26, 38),
            "F:7",
        ),
        do(
            "branch",
            "Branch",
            "Build the same thing again below: a resistor from H7 to H12, then the LED in G12 and G13.",
            all_of(placed("r2", ["H:7", "H:12"]), placed("led2", ["G:12", "G:13"])),
            (10, 26, 36, 22),
            "H:7",
        ),
        do(
            "return",
            "Return",
            "Finish the loop: a jumper from J13 to the bottom rail.",
            joined("J:13", "B-:2"),
            (20, 28, 30, 28),
            "J:13",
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
    hints=[
        "The lower half is not connected to the upper half until you bridge the groove.",
        "The second path needs its own way back to the bottom rail.",
    ],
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
            "Turn the meter's dial to V, for volts. Volts tell you how hard the battery is pushing.",
            meter_mode("V"),
        ),
        do(
            "battery",
            "Battery",
            "Touch the red probe to the top rail (+) and the black probe to the bottom rail (−). That measures the whole battery.",
            meter_reads(8.95, 9.05),
            (0, -2, 84, 58),
            "T+:3",
        ),
        do(
            "resistor",
            "Resistor",
            "Now across the resistor: red probe in column 7, black probe in column 12.",
            meter_reads(6.95, 7.05),
            (10, 9, 36, 20),
            "A:7",
        ),
        predict(
            "guess",
            "The battery gives 9 V and the resistor uses 7 V. What is across the LED?",
            ["9 V", "7 V", "2 V", "0 V"],
            2,
            "The voltages around a loop add up to the battery's: 7 V + 2 V = 9 V.",
        ),
        do(
            "led",
            "LED",
            "Check it: red probe in column 12, black probe in column 13.",
            meter_reads(1.95, 2.05),
            (22, 9, 22, 20),
            "A:12",
        ),
    ],
    goal=goal("Three readings"),
    hints=[
        "The red probe goes on the side nearer +.",
        "Any hole in the same column touches the same strip.",
    ],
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
    preplaced=[BATTERY, CONN_OFF, FEED, R1, LED1, RET, part("meter", "meter", mode="V")],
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
            "Turn the dial to mA, for milliamps. That measures how much electricity is flowing.",
            meter_mode("mA"),
        ),
        do(
            "open",
            "Open",
            "Pull out the yellow jumper. Now there's a gap in the loop.",
            removed("feed"),
            (4, 0, 30, 28),
        ),
        do(
            "bridge",
            "Bridge",
            "Fill the gap with the meter: red probe on the top rail, black probe in column 7, right where the jumper was.",
            all_of(
                fact_is("conn.at.cap", ""),
                fact_is("meter.at.red", "T+"),
                fact_is("meter.at.black", "U7"),
            ),
            (4, 0, 30, 28),
            "A:7",
        ),
        do(
            "measure",
            "Measure",
            "Clip the battery back on and read the meter.",
            all_of(meter_mode("mA"), meter_reads(14.7, 15.1)),
            point_at="BAT",
        ),
    ],
    goal=goal("14.9 mA"),
    recover=[NEW_FUSE],
    hints=[
        "The current has to flow in through one probe and out through the other.",
        "Put the probes exactly where the jumper's two ends were.",
    ],
    solution=[
        NEXT,
        turn_dial("mA"),
        remove("feed"),
        pin("meter", "red", "T+:3"),
        pin("meter", "black", "A:7"),
        CLIP_BATTERY,
    ],
)

BEEP = ["Beep", "No beep"]
lab(
    "p3",
    14,
    "Check the connections",
    "measure",
    "A continuity test shows whether two points are joined, with the power off.",
    preplaced=[BATTERY, CONN_OFF, FEED, R1, LED1, RET, METER],
    tray=[],
    instrument=MULTI,
    overview=METER_OVERVIEW,
    steps=[
        do(
            "dial",
            "Dial",
            "Turn the dial to the beep setting, called continuity. The meter beeps when two points are connected.",
            meter_mode("CONT"),
        ),
        say(
            "intro",
            "The battery is unclipped, because the beep test only works with the power off. Beep means the two points are connected. OL on the screen means they aren't.",
        ),
        predict(
            "g1",
            "Probes on the top rail and on A7. Beep or no beep?",
            BEEP,
            0,
            "The yellow jumper joins the rail to column 7.",
        ),
        do(
            "c1",
            "Check 1",
            "Try it: one probe on the top rail, the other in A7.",
            probes_on("T+:2", "A:7"),
            (4, 0, 30, 28),
            "A:7",
        ),
        predict(
            "g2",
            "Now A7 and E7, the two ends of one column. Beep or no beep?",
            BEEP,
            0,
            "Both holes sit on the same metal strip.",
        ),
        do(
            "c2",
            "Check 2",
            "Try it: probes in A7 and E7.",
            probes_on("A:7", "E:7"),
            (8, 9, 26, 20),
            "E:7",
        ),
        predict(
            "g3",
            "Last one: E7 and F7, either side of the groove.",
            BEEP,
            1,
            "The groove separates the two halves, so they are not joined.",
        ),
        do(
            "c3",
            "Check 3",
            "Try it: probes in E7 and F7.",
            probes_on("E:7", "F:7"),
            (8, 14, 26, 24),
            "F:7",
        ),
    ],
    goal=goal("Three checks"),
    hints=["It only beeps if a wire or a metal strip joins the two probes."],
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
        )
    ],
    goal=goal("LED lit", all_of(led_good())),
    goalSay="Follow the path from + round to − and fix what is wrong.",
    hints=[
        "Check that each part is where the current needs it.",
        "Is the LED's short leg connected to anything?",
        "Look at column 13. The black jumper has missed it by one hole.",
    ],
    solution=[NEXT, pin("ret", "a", "B:13")],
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
            "Something's wrong with this circuit. Look it over carefully before you clip the battery on.",
        )
    ],
    goal=goal("LED lit safely", all_of(BATTERY_CLIPPED, led_good())),
    goalSay="Find the fault, fix it, then clip the battery on.",
    recover=[NEW_LED],
    hints=[
        "Follow the path from + and name each part as you pass it.",
        "Read the resistor's bands. Check which way the LED faces.",
        "Check both ends of every jumper against the rails and columns.",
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
    card=CIRCUIT_DIAGRAM,
    steps=[
        pick_step(
            "match",
            "Match",
            "Match symbols and parts.",
            [
                pick_round(
                    "Which real part does this symbol stand for?",
                    ["battery"],
                    highlight="symbol:battery",
                ),
                pick_round("And this one?", ["r1"], highlight="symbol:resistor"),
                pick_round("This one?", ["led1"], highlight="symbol:led"),
                pick_round("One more.", ["sw"], highlight="symbol:switch"),
                pick_round(
                    "Now the other way. Which symbol is this part?",
                    ["symbol:led"],
                    highlight="led1",
                ),
                pick_round("And this part?", ["symbol:switch"], highlight="sw"),
            ],
        )
    ],
    goal=goal("Six matches"),
    hints=["The zig-zag is the part that resists.", "The triangle with arrows gives off light."],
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
            "Put the RGB LED in C12 to C15.",
            placed("rgb1", ["C:12", "C:13", "C:14", "C:15"]),
            (22, 9, 26, 20),
            "C:12",
        ),
        do(
            "ground",
            "Shared leg",
            "Join its longest leg to −: a jumper from A13 to the bottom rail.",
            joined("A:13", "B-:2"),
            (22, 9, 30, 46),
            "A:13",
        ),
        do(
            "feed",
            "Feed",
            "Bring + to column 7 with a jumper from the top rail.",
            joined("T+:2", "A:7"),
            (4, 0, 30, 28),
            "A:7",
        ),
        do(
            "red",
            "Red",
            "Now a 470 Ω resistor from B7 to B12. That feeds the red leg.",
            channel_good("red"),
            (10, 9, 36, 20),
            "B:7",
        ),
    ],
    goal=goal("Red lit", all_of(channel_good("red"))),
    recover=NEW_RGB,
    hints=[
        "The longest leg is second from the left, in column 13.",
        "Each colour needs its own resistor, just like a single LED.",
    ],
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
            "Red light plus green light makes…?",
            ["Brown", "Yellow", "White"],
            1,
            "Mixing light is not like mixing paint. Red and green light together look yellow.",
        ),
        do(
            "green",
            "Green",
            "Feed the green leg: a jumper from the top rail to A9, then a 470 Ω from D9 to D14.",
            channel_good("green"),
            (14, 0, 34, 28),
            "D:9",
        ),
        predict(
            "g2",
            "Now add blue. All three together make…?",
            ["Black", "Purple", "White"],
            2,
            "Red, green and blue light together look white.",
        ),
        do(
            "blue",
            "Blue",
            "Feed the blue leg: a jumper from the top rail to A10, then a 470 Ω from E10 to E15.",
            channel_good("blue"),
            (14, 0, 34, 28),
            "E:10",
        ),
    ],
    goal=goal("White light", all_of(*[channel_good(channel) for channel in RGB_CHANNELS])),
    reactions={status_reaction("*", GOOD): ""},
    recover=NEW_RGB,
    hints=["Green is the third leg, in column 14.", "Blue is the last leg, in column 15."],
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
        "say": f"Turn the three dials until the LED matches the {name} chip.",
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
        part("potr", "pot", at="C:2", p=0.5),
        resistor(470, "rr", "B:3"),
        jumper("wr", "red", "A:8", "A:20"),
        jumper("fg", "green", "T+:4", "F:2"),
        part("potg", "pot", at="H:2", p=0.5),
        resistor(470, "rg", "G:3"),
        jumper("wg", "green", "J:8", "E:22"),
        jumper("fb", "white", "T+:10", "A:10"),
        part("potb", "pot", at="C:10", p=0.5),
        resistor(470, "rb", "B:11"),
        jumper("wb", "white", "A:16", "A:23"),
    ],
    tray=[],
    instrument=RGB_METER,
    steps=[
        say(
            "intro",
            "Each dial sets how much current one colour gets. Left dial red, lower dial green, right dial blue.",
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
        "Turning a dial up adds resistance, so that colour gets dimmer.",
        "Get the brightest colour right first, then bring the others down.",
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
        "Read resistor values, then control light with a button and a dial.",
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
        "Potentiometer",
        "A resistor you can change by turning its dial.",
        "Inside a potentiometer is a curved track of resistive material with a pin at each end, and a sliding contact, the wiper, joined to the middle pin. Turning the dial moves the wiper along the track. The resistance between the middle pin and one end rises as the wiper moves away from that end, and the resistance to the other end falls by the same amount. Use the middle pin and one end, and you have a resistor you can adjust from almost nothing up to its full value, 5 kΩ for this one. Volume knobs and light dimmers work this way.",
    ),
    "meter": (
        "Multimeter",
        "Measures voltage, current and whether two points are connected.",
        "A multimeter is several measuring tools in one, and the dial picks which. On V it measures volts: touch the probes to two points to see how hard the electricity is pushing between them. On mA it measures how much electricity flows, but the flow has to pass through the meter, so you open the loop and put the meter in the gap. Never put it on mA straight across a battery: that's a short circuit and it blows the meter's fuse. On the beep setting it beeps when two points are connected, with the power off. The black lead always goes in the socket marked COM.",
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


def main() -> None:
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
    print(f"wrote catalog and {len(part_texts)} part texts")


if __name__ == "__main__":
    main()
