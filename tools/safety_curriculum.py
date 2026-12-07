"""Power-isolated versions of the official labs, and the two Chapter 0 inductions.

Every change to a circuit or a PC's insides happens with the power off. For each lab that changes
something, this names the steps that change it; the steps that isolate the power go in before
them, by step id, and the recorded solution is wrapped the same way around each run of changes it
makes (found by what each action does, never by its position). The Kotlin checker replays every
generated lab and variant before release.
"""

from copy import deepcopy

from labkit import (
    NEXT, all_of, answer, do, fact_is, goal, part, pin, place, placed, predict,
    press, remove, removed, say, status_is,
)

ISOLATED = fact_is("safety.isolated", True)
CONNECTED = fact_is("safety.power", "CONNECTED")
LIFT = {"pin": ["conn", "cap"]}
CLIP = pin("conn", "cap", "BAT")
SHUTDOWN = {"power": "shutdown"}
UNPLUG = {"power": "disconnect"}
RECONNECT = {"power": "connect"}
BOOT = press("pwr")

ELECTRONICS_LIFT = "Unclip the battery first: drag the snap connector's clip off the top of the battery."
ELECTRONICS_CLIP = "Check every wire is in the right hole, then clip the battery back on to test."
ELECTRONICS_LIFT_HINT = ("The snap connector is the clip on the battery's two studs, with a red and a "
                         "black lead. Drag the clip off the battery and drop it on the bench.")
ELECTRONICS_CLIP_HINT = "Drag the snap connector's clip back onto the two studs at the top of the battery."
PC_ISOLATE = ("Before working inside the PC, tap Unplug power at the top of the bench. If the PC "
              "is running, tap Shut down there first.")
PC_RECONNECT = "Check your connections, then tap Reconnect power at the top of the bench."
PC_ISOLATE_HINT = ("Look at the button at the top of the bench. If it says Shut down, tap it; it then "
                   "turns into Unplug power, so tap that too. The POWER button on the case doesn't "
                   "unplug the PC.")
PC_RECONNECT_HINT = "Reconnect power is the button at the top of the bench, where Unplug power was."
HINTS = {PC_ISOLATE: PC_ISOLATE_HINT, PC_RECONNECT: PC_RECONNECT_HINT,
         ELECTRONICS_LIFT: ELECTRONICS_LIFT_HINT, ELECTRONICS_CLIP: ELECTRONICS_CLIP_HINT}
"""The hint for each standard power step: it adds where and why, never just repeats the step."""

EDITS = ("place", "remove", "flip", "pin")
"""The solution actions that change what is on the bench."""
INSTRUMENT_PINS = {("conn", "cap"), ("meter", "red"), ("meter", "black")}
"""Pins whose moves are not changes to the circuit: the battery clip and the meter's probes."""


def _is_edit(op: dict) -> bool:
    if not any(key in op for key in EDITS):
        return False
    if "pin" in op:
        part_id, pin_name = op["pin"][:2]
        return (part_id, pin_name) not in INSTRUMENT_PINS and part_id != "meter"
    return True


def _edit_runs(ops: list[dict]) -> list[tuple[int, int]]:
    """Each run of consecutive changes in a solution, as half-open (start, end) ranges."""
    runs, start = [], None
    for index, op in enumerate(ops + [NEXT]):
        if _is_edit(op) and start is None:
            start = index
        elif not _is_edit(op) and start is not None:
            runs.append((start, index))
            start = None
    return runs


def _wrap(ops, ranges, before, after):
    """Wraps each range of the solution in the `before` and `after` actions."""
    result, position = [], 0
    for start, end in ranges:
        result += ops[position:start] + deepcopy(before) + ops[start:end] + deepcopy(after)
        position = end
    return result + ops[position:]


def _wrap_edits(ops, before, after, expected):
    """Wraps every run of changes in the solution; there must be `expected` runs."""
    runs = _edit_runs(ops)
    assert len(runs) == expected, f"expected {expected} runs of changes, found {runs}"
    return _wrap(ops, runs, before, after)


def _step(lab, step_id):
    return next(step for step in lab["steps"] if step["id"] == step_id)


def _insert(lab, anchor, new_step, after=False):
    index = next(i for i, step in enumerate(lab["steps"]) if step["id"] == anchor)
    lab["steps"].insert(index + int(after), new_step)


def _isolation_step(index, message, hint=None, pc=None):
    # The hint adds where and why, so it never just repeats the step's words.
    hint = hint or HINTS.get(message, message)
    pc = message == PC_ISOLATE if pc is None else pc
    label = "Unplug power" if pc else "Unclip battery"
    return do(f"safety-isolate-{index}", label, message, ISOLATED, hints=[hint])


def _reconnect_step(index, message, condition):
    hint = HINTS.get(message, message)
    label = "Reconnect power" if message == PC_RECONNECT else "Clip battery on"
    return do(f"safety-reconnect-{index}", label, message, condition, hints=[hint])


def _goal_hint(lab, text):
    lab["goal"]["say"] = " ".join(item for item in (lab["goal"].get("say", ""), text) if item)


def _first(ops, kind):
    """The index of the first solution action of `kind` ("toggle", "press", …)."""
    return next(i for i, op in enumerate(ops) if kind in op)


# Electronics: for each lab, each run of changes in its solution, in order, as
# (first step that changes the circuit, last one, whether that last step's own condition needs the
# battery back on). A first step of None means the lab has no step for it: the lab's intro says
# to lift the clip instead. A step whose condition needs power explains reconnecting itself;
# otherwise a separate step asks for it before the next task.
ELECTRONICS_EDITS = {
    2: [("jumper", "jumper", False)],
    3: [("led", "led", True)],
    4: [("place", "place", False)],
    5: [("switch", "feed", False)],
    7: [("fit", "fit", False)],
    8: [("button", "feed", False)],
    9: [("pot", "link", False)],
    10: [("move", "led", False)],
    11: [("cross", "return", False)],
    18: [("rgb", "red", True)],
    19: [("green", "green", True), ("blue", "blue", True)],
}


def _power_board_first(lab):
    """Lab 1 wires the rails before the battery goes on: leads first, then the clip."""
    snap, red, black = (_step(lab, step_id) for step_id in ("snap", "red", "black"))
    red["say"] = ("The snap connector in the parts tray is the clip that goes on the battery, with a "
                  "red and a black lead. Leave the battery alone for now. Drag the red lead's tip "
                  "into the top row of holes, beside the red line: the + rail.")
    black["say"] = ("Now drag the black lead's tip into the bottom row, beside the blue line: the − "
                    "rail. Keep the clip off the battery.")
    snap["say"] = ("Check the leads: red in the top row, black in the bottom row. Now drag the "
                   "connector's clip onto the two studs at the top of the battery to power the rails.")
    lab["steps"] = [red, black, snap]
    clip = [op for op in lab["solution"] if op == CLIP]
    lab["solution"] = [op for op in lab["solution"] if op != CLIP] + clip


def electronics(book, working_parts):
    """Revise every live-edit exercise; keep voltage measurement and operating controls live."""
    labs = {lab["order"]: lab for lab in book.labs}
    _power_board_first(labs[1])

    for number, edits in ELECTRONICS_EDITS.items():
        lab = labs[number]
        lab["solution"] = _wrap_edits(lab["solution"], [LIFT], [CLIP], len(edits))
        for index, (start_step, end_step, powered_condition) in enumerate(edits):
            if start_step is None:
                _goal_hint(lab, f"{ELECTRONICS_LIFT} {ELECTRONICS_CLIP}")
                _step(lab, "intro")["say"] += f" {ELECTRONICS_LIFT}"
                continue
            _insert(lab, start_step, _isolation_step(index, ELECTRONICS_LIFT))
            if powered_condition:
                _step(lab, end_step)["say"] += f" {ELECTRONICS_CLIP}"
                _step(lab, end_step).setdefault("hints", []).append(ELECTRONICS_CLIP_HINT)
            else:
                reconnect = _reconnect_step(index, ELECTRONICS_CLIP, CONNECTED)
                _insert(lab, end_step, reconnect, after=True)
        _goal_hint(lab, "Clip the battery back on only after checking every wire.")

    free = labs[6]
    free["solution"].remove(CLIP)
    free["solution"].insert(_first(free["solution"], "toggle"), deepcopy(CLIP))
    _step(free, "intro")["say"] += (
        " Keep the clip off the battery until every part and wire is in place."
    )
    _goal_hint(free, "Finish the circuit with the battery unclipped. Check every wire, then clip it on.")
    _goal_hint(labs[13], "Keep the battery unclipped while you connect the meter.")
    _goal_hint(labs[14], "Keep the battery unclipped for every beep test.")
    _goal_hint(labs[16], "Unclip the battery before each repair, and clip it back on only to test.")

    gloves = predict(
        "goggles", "Guess: do ordinary gloves protect you from an electric shock?",
        ["Yes, always", "No. Use the right equipment and switch the power off"], 1,
        "Ordinary gloves don't protect you from electricity. Use the right equipment for the job, "
        "and switch off or unclip the power before you change a circuit.",
    )
    book.add(
        "p0", 0, "Your first safe circuit", "build",
        "Unclip the battery before you change a circuit. Check your work before you clip it back on.",
        preplaced=deepcopy(working_parts),
        tray=[part("safe470", "resistor", ohms=470)],
        steps=[
            # The goggles go with the step about eye protection.
            {**say("workspace", "Work on a dry, clear table. With real circuits, have an adult "
                   "nearby, and wear safety glasses if anything could fly into your eyes. Never "
                   "experiment with mains power, the electricity from wall sockets."),
             "illustration": "safety-goggles"},
            gloves,
            _isolation_step(0, ELECTRONICS_LIFT),
            do("remove", "Remove resistor", "With the battery unclipped, drag the old resistor, "
               "the small striped part in holes D7 to D12, back to the parts tray.",
               removed("r1"), point_at="D:7",
               hints=["Drag the old resistor from D7 back to its drawer in the parts tray."]),
            do("replace", "Fit resistor", "Drag the new 470 Ω resistor from the parts tray into "
               "the same holes, D7 to D12.",
               # Any resistor: the old one went back to the tray looking just like the new one,
               # so whichever 470 Ω the learner picks must count.
               placed("resistor", ["D:7", "D:12"]), point_at="D:7",
               hints=["Drop one end of the new resistor on the glowing hole, D7. Its other end "
                      "lands in D12."]),
            do("test", "Inspect and test", ELECTRONICS_CLIP, status_is("led1", "GOOD"),
               point_at="BAT", hints=[ELECTRONICS_CLIP_HINT]),
            _isolation_step(1, "The LED lights. Now unclip the battery again. Every lab starts "
                            "and ends this way, so the circuit is always safe to touch.",
                            hint=ELECTRONICS_LIFT_HINT, pc=False),
        ],
        goal=goal("Bench-ready", all_of(ISOLATED, placed("resistor", ["D:7", "D:12"]))),
        whatIf="You know the routine now: battery off to change a circuit, on only to test it. "
               "Come back here any time for a refresher.",
        solution=[NEXT, answer(1), LIFT, remove("r1"), place("safe470", "D:7"), CLIP, LIFT],
    )


# PC Hardware: for each lab, its one run of changes, as (first step that changes the PC, last one,
# whether the PC must boot again afterwards). A first step of None means the lab has no step for
# it, so its goal explains isolating instead.
HARDWARE_EDITS = {
    2: ("seat", "seat", False),
    3: ("paste", "fan", True),
    4: ("place", "place", True),
    6: ("fp", "fp", True),
    7: ("ssd", "fasten", True),
    9: ("seat", "seat", False),
    10: ("cable", "cable", True),
    11: ("move", "move", True),
    13: (None, None, True),
    16: ("fit", "fit", True),
}


def hardware(book, working_parts):
    """Require the case to be shut down and mains isolated before internal modifications."""
    labs = {lab["order"]: lab for lab in book.labs}

    for number, (start_step, end_step, boot) in HARDWARE_EDITS.items():
        lab = labs[number]
        (start, end), = _edit_runs(lab["solution"])
        # Fastening the SSD is a pick action, but it belongs to the isolated work.
        if number == 7:
            assert lab["solution"][end] == {"pick": "ssd"}
            end += 1
        following = lab["solution"][end:]
        # Questions can sit between the work and the learner's own power step.
        next_action = next((op for op in following if "answer" not in op), None)
        presses_next = next_action is not None and "press" in next_action
        after = ([RECONNECT] + ([] if presses_next else [BOOT])) if boot else []
        lab["solution"] = _wrap(lab["solution"], [(start, end)], [SHUTDOWN, UNPLUG], after)
        if start_step:
            _insert(lab, start_step, _isolation_step(0, PC_ISOLATE))
            if boot:
                _insert(lab, end_step, _reconnect_step(0, PC_RECONNECT, CONNECTED), after=True)
        else:
            _goal_hint(lab, PC_ISOLATE)
        if boot:
            _goal_hint(lab, f"{PC_RECONNECT} Then tap the POWER button on the case to test your work.")

    # A deliberate simulated thermal fault is never a real-world experiment to repeat.
    _step(labs[3], "intro")["say"] += (
        " This is only a simulation. Never switch on a real CPU without its cooler."
    )
    # These labs start with no supply installed, so their mains starts disconnected: power may
    # be reconnected only after fitting the supply and all its cables.
    for number, anchor in [(5, "switch"), (12, "on")]:
        lab = labs[number]
        operating = min(_first(lab["solution"], kind) for kind in ("toggle", "press")
                        if any(kind in op for op in lab["solution"]))
        lab["solution"].insert(operating, deepcopy(RECONNECT))
        _insert(lab, anchor, _reconnect_step(0, PC_RECONNECT, CONNECTED))

    full = labs[14]
    full["solution"].insert(_first(full["solution"], "press"), deepcopy(RECONNECT))
    _step(full, "intro")["say"] += " Build with the power unplugged."
    _goal_hint(full, f"{PC_RECONNECT} Then tap the POWER button on the case when the build is "
                     "finished.")

    for number in (8, 15):
        lab = labs[number]
        solutions = lab["solution"][0]["variants"]
        for index, ops in enumerate(solutions):
            # The PSU-off variant only needs operating controls, not component changes.
            if not _edit_runs(ops):
                continue
            solutions[index] = _wrap_edits(ops, [SHUTDOWN, UNPLUG], [RECONNECT, BOOT], 1)
        _goal_hint(lab, f"{PC_ISOLATE} Make the repair. {PC_RECONNECT} "
                        "Then tap the POWER button on the case to check it.")

    standby = predict(
        "standby", "Guess: the PC's screen is dark. Is it now safe to work inside the PC?",
        ["Yes", "No, shut it down and unplug it first"], 1,
        "While it's plugged in, the board still gets a little standby power, even with the "
        "screen dark. Shut it down and unplug it. On a real PC, also follow the maker's advice "
        "about power left inside the parts.",
    )
    workspace = say(
        "workspace", "Work on a dry, clear table. On a real PC, follow the maker's instructions "
        "about static and power left inside, and wear an anti-static wrist strap if they ask "
        "for one. Never open the power supply's box.",
    )
    workspace["illustration"] = "safety-wrist-strap"
    book.add(
        "p0", 0, "Prepare your PC bench", "build",
        "A PC that is switched off can still get power from the wall. Shut it down and unplug it before you work inside.",
        # The case starts closed: this is the one lab where the learner takes the side panel off.
        # Every other PC lab starts with it already off.
        preplaced=deepcopy(working_parts) + [part("panel", "panel", at="SIDE_PANEL")],
        tray=[],
        steps=[
            workspace,
            standby,
            do("shutdown", "Shut down", "The PC is running. Tap Shut down at the top of the "
               "bench to switch it off properly.",
               CONNECTED, hints=["Shut down is the button at the top of the bench, above the "
                                 "case. Tap it once."]),
            _isolation_step(0, PC_ISOLATE),
            do("panel", "Open the case", "Now it's safe to open the case. In real life, touch "
               "the case's bare metal first, so static from your hands goes into the case, not "
               "the parts. Then drag the side panel, the cover hiding the inside, to the parts "
               "tray.",
               removed("panel"),
               hints=["Drag the side panel off the case and drop it in the parts tray. In real "
                      "life, undo the two thumbscrews at the back, then slide the panel back and "
                      "lift it away."]),
            do("remove", "Remove RAM", "The long thin sticks right of the CPU are RAM, the "
               "computer's short-term memory. Drag the stick in the glowing slot, labelled B2, "
               "to the parts tray.", removed("ram2"),
               point_at="DIMM_B2",
               hints=["Press on the RAM stick in the glowing slot marked B2, drag it out and drop "
                      "it in the parts tray."]),
            do("replace", "Refit RAM", "Now put it back: drag the RAM stick from the parts tray "
               "into the same glowing slot, B2. In real life, hold RAM by its edges.",
               placed("ram2", ["DIMM_B2"]), point_at="DIMM_B2",
               hints=["Drop the RAM stick on the glowing slot marked B2, the one it came from."]),
            _reconnect_step(0, PC_RECONNECT, CONNECTED),
            do("boot", "Test the PC", "Test your work: tap the POWER button on the case.",
               status_is("pc", "BOOTS"),
               hints=["The POWER button is on the front panel, the part of the case on the "
                      "right. Tap it once."]),
            _isolation_step(1, "It works. Now tap Shut down, then Unplug power, at the top of "
                            "the bench. Every lab starts and ends this way, so the case is "
                            "always safe to open.", hint=PC_ISOLATE_HINT, pc=True),
        ],
        goal=goal("Bench-ready", all_of(ISOLATED, placed("ram2", ["DIMM_B2"]))),
        whatIf="You know the routine now: shut down and unplug before you touch the insides, "
               "reconnect only to test. Come back here any time for a refresher.",
        solution=[NEXT, answer(1), SHUTDOWN, UNPLUG, remove("panel"), remove("ram2"), place("ram2", "DIMM_B2"),
                  RECONNECT, BOOT, SHUTDOWN, UNPLUG],
    )
