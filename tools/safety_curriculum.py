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

ELECTRONICS_LIFT = "Lift the snap connector from the battery before changing the circuit."
ELECTRONICS_CLIP = "Inspect the wiring and polarity, then clip the battery back on to test."
PC_ISOLATE = ("Before working inside the PC, tap Unplug power at the top of the bench. If the PC "
              "is running, tap Shut down there first.")
PC_RECONNECT = "Check your connections, then tap Reconnect power at the top of the bench."
PC_ISOLATE_HINT = ("Unplug power sits in the strip above the bench. The case button and the PSU's "
                   "own switch don't cut the mains: a plugged-in PC still has power on its board.")
PC_RECONNECT_HINT = "Reconnect power sits in the strip above the bench, where Unplug power was."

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


def _isolation_step(index, message):
    # The hint adds where and why, so it never just repeats the step's words.
    hint = PC_ISOLATE_HINT if message == PC_ISOLATE else message
    return do(f"safety-isolate-{index}", "Isolate power", message, ISOLATED, hints=[hint])


def _reconnect_step(index, message, condition):
    hint = PC_RECONNECT_HINT if message == PC_RECONNECT else message
    return do(f"safety-reconnect-{index}", "Reconnect power", message, condition, hints=[hint])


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
    red["say"] = ("Lay the snap connector on the bench, not the battery. Then connect the red "
                  "lead to the top + rail.")
    black["say"] = "Connect the black lead to the bottom − rail, keeping the battery disconnected."
    snap["say"] = "Inspect both leads. Now clip the connector onto the battery to power the rails."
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
                _step(lab, end_step).setdefault("hints", []).append(ELECTRONICS_CLIP)
            else:
                reconnect = _reconnect_step(index, ELECTRONICS_CLIP, CONNECTED)
                _insert(lab, end_step, reconnect, after=True)
        _goal_hint(lab, "Reconnect the battery only after checking the completed wiring.")

    free = labs[6]
    free["solution"].remove(CLIP)
    free["solution"].insert(_first(free["solution"], "toggle"), deepcopy(CLIP))
    _step(free, "intro")["say"] += (
        " Keep the battery disconnected until every component and wire is in place."
    )
    _goal_hint(free, "Finish the circuit with the battery off. Check the wiring, then clip it on.")
    _goal_hint(labs[13], "Keep the battery disconnected while connecting the current meter.")
    _goal_hint(labs[14], "Leave the battery disconnected during all continuity measurements.")
    _goal_hint(labs[16], "Make repairs with the battery disconnected; reconnect only to test.")

    gloves = predict(
        "goggles", "Do ordinary gloves protect you from electric shock?",
        ["Yes, always", "No, use appropriate equipment and safe procedures"], 1,
        "Ordinary gloves are not electrical protection. Use the right equipment for the task, "
        "and disconnect the supply before changing a circuit.",
    )
    book.add(
        "p0", 0, "Your first safe circuit", "build",
        "Disconnect the battery before changing a circuit. Inspect it before applying power.",
        preplaced=deepcopy(working_parts),
        tray=[part("safe470", "resistor", ohms=470)],
        steps=[
            # The goggles go with the step about eye protection.
            {**say("workspace", "Use a dry, clear bench. Real circuits need supervision and "
                   "suitable eye protection when there is an eye hazard. Never experiment with "
                   "mains power."), "illustration": "safety-goggles"},
            gloves,
            _isolation_step(0, ELECTRONICS_LIFT),
            do("remove", "Remove resistor", "With the battery off, return the old resistor "
               "to the parts tray.", removed("r1"), point_at="D:7",
               hints=["Drag the old resistor from D7 back to its drawer in the parts tray."]),
            do("replace", "Fit resistor", "Fit the new 470 Ω resistor across the same holes.",
               # Any resistor: the old one went back to the tray looking just like the new one,
               # so whichever 470 Ω the learner picks must count.
               placed("resistor", ["D:7", "D:12"]), point_at="D:7",
               hints=["Drag the new 470 Ω resistor from the parts tray to D7."]),
            do("test", "Inspect and test", ELECTRONICS_CLIP, status_is("led1", "GOOD"),
               point_at="BAT", hints=[ELECTRONICS_CLIP]),
            _isolation_step(1, "The LED works. Lift the battery clip again: that is how every "
                            "lab starts and ends, so the bench is always safe to touch."),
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
            _goal_hint(lab, f"{PC_RECONNECT} Press the case power button to test your work.")

    # A deliberate simulated thermal fault is never a real-world experiment to repeat.
    _step(labs[3], "intro")["say"] += (
        " This is a simulated failure demonstration. Never power a real CPU without cooling."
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
    _step(full, "intro")["say"] += " Build with mains disconnected."
    _goal_hint(full, f"{PC_RECONNECT} Press the case power button when assembly is complete.")

    for number in (8, 15):
        lab = labs[number]
        solutions = lab["solution"][0]["variants"]
        for index, ops in enumerate(solutions):
            # The PSU-off variant only needs operating controls, not component changes.
            if not _edit_runs(ops):
                continue
            solutions[index] = _wrap_edits(ops, [SHUTDOWN, UNPLUG], [RECONNECT, BOOT], 1)
        _goal_hint(lab, f"{PC_ISOLATE} Make the repair. {PC_RECONNECT} "
                        "Press the case power button to check it.")

    standby = predict(
        "standby", "Is a PC safe to service just because its screen is dark?",
        ["Yes", "No, shut it down and disconnect mains first"], 1,
        "The board can still receive standby power. Shut down and unplug the equipment. "
        "Follow its instructions for residual charge before handling internal parts.",
    )
    workspace = say(
        "workspace", "Work on a dry, clear surface. For real PC servicing, follow the "
        "manufacturer's anti-static and residual-power instructions. Use an appropriate "
        "ESD strap when specified. Never open a power supply enclosure.",
    )
    workspace["illustration"] = "safety-wrist-strap"
    book.add(
        "p0", 0, "Prepare your PC bench", "build",
        "A switched-off PC can still have mains connected. Shut down and unplug before servicing.",
        # The case starts closed: this is the one lab where the learner takes the side panel off.
        # Every other PC lab starts with it already off.
        preplaced=deepcopy(working_parts) + [part("panel", "panel", at="SIDE_PANEL")],
        tray=[],
        steps=[
            workspace,
            standby,
            do("shutdown", "Shut down", "Use Shut down in the power strip above the bench.",
               CONNECTED, hints=["Tap Shut down."]),
            _isolation_step(0, PC_ISOLATE),
            do("panel", "Open the case", "Now it is safe to open the case. Touch the bare metal "
               "of the case first: that lets any static in your hands go to the case, not into "
               "the parts. Then take the side panel off and put it in the parts tray.",
               removed("panel"),
               hints=["Drag the side panel off the case and drop it in the parts tray. In real "
                      "life, undo the two thumbscrews at the back, then slide the panel back and "
                      "lift it away."]),
            do("remove", "Remove memory", "With power disconnected, lift the second RAM stick "
               "out of its slot and put it in the parts tray.", removed("ram2"),
               point_at="DIMM_B2",
               hints=["Drag the RAM stick out of DIMM B2 and drop it in the parts tray."]),
            do("replace", "Fit memory", "Hold memory by its edges in real life. Refit the stick "
               "in the highlighted slot.", placed("ram2", ["DIMM_B2"]), point_at="DIMM_B2",
               hints=["Drag the RAM stick from the parts tray back into DIMM B2."]),
            _reconnect_step(0, PC_RECONNECT, CONNECTED),
            do("boot", "Test the PC", "Press the case power button to check your work.",
               status_is("pc", "BOOTS"), hints=["Tap the POWER button on the case."]),
            _isolation_step(1, "The PC boots. Shut it down and unplug it again: that is how "
                            "every lab starts and ends, so the case is always safe to open."),
        ],
        goal=goal("Bench-ready", all_of(ISOLATED, placed("ram2", ["DIMM_B2"]))),
        whatIf="You know the routine now: shut down and unplug before you touch the insides, "
               "reconnect only to test. Come back here any time for a refresher.",
        solution=[NEXT, answer(1), SHUTDOWN, UNPLUG, remove("panel"), remove("ram2"), place("ram2", "DIMM_B2"),
                  RECONNECT, BOOT, SHUTDOWN, UNPLUG],
    )
