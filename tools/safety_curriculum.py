"""Power-isolated variants of the official solutions and two Chapter 0 inductions.

The transformations are explicit by lab and step, so the authored scientific tasks remain
the source of truth. The Kotlin checker must replay every generated variant before release.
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
PC_ISOLATE = "Shut down the PC, then use Unplug power. The PSU rocker alone is not isolation."
PC_RECONNECT = "Inspect the connections, then use Reconnect power."


def _insert(lab, anchor, new_step, after=False):
    index = next(i for i, step in enumerate(lab["steps"]) if step["id"] == anchor)
    lab["steps"].insert(index + int(after), new_step)


def _step(lab, step_id):
    return next(step for step in lab["steps"] if step["id"] == step_id)


def _isolation_step(index, message):
    return do(f"safety-isolate-{index}", "Isolate power", message, ISOLATED, hints=[message])


def _reconnect_step(index, message, condition):
    return do(f"safety-reconnect-{index}", "Reconnect power", message, condition, hints=[message])


def _wrap(ops, ranges, before, after):
    """Wrap half-open ranges of the original recorded solution, preserving all other actions."""
    result = []
    position = 0
    for start, end in ranges:
        result.extend(ops[position:start])
        result.extend(deepcopy(before))
        result.extend(ops[start:end])
        result.extend(deepcopy(after))
        position = end
    result.extend(ops[position:])
    return result


def _goal_hint(lab, text):
    lab["goal"]["say"] = " ".join(
        item for item in (lab["goal"].get("say", ""), text) if item
    )


def electronics(book, working_parts):
    """Revise every live-edit exercise; preserve voltage measurement and operating controls."""
    labs = {lab["order"]: lab for lab in book.labs}
    first = labs[1]
    snap, red, black = first["steps"]
    red["say"] = "Lay the snap connector on the bench, not the battery. Then connect the red lead to the top + rail."
    black["say"] = "Connect the black lead to the bottom − rail, keeping the battery disconnected."
    snap["say"] = "Inspect both leads. Now clip the connector onto the battery to power the rails."
    first["steps"] = [red, black, snap]
    first["solution"] = [first["solution"][1], first["solution"][2], first["solution"][0]]

    # Each entry defines the real edits in the old solution and the affected authored steps.
    # A powered-condition step must itself explain reconnecting; otherwise a separate DO
    # step requires reconnecting before the next scientific task.
    groups = {
        2: [(0, 2, "jumper", "jumper", False)],
        3: [(1, 2, "led", "led", True)],
        4: [(1, 2, "place", "place", False)],
        5: [(0, 3, "switch", "feed", False)],
        7: [(4, 5, "fit", "fit", False)],
        8: [(0, 3, "button", "feed", False)],
        9: [(0, 3, "pot", "link", False)],
        10: [(1, 3, "move", "led", False)],
        11: [(1, 7, "cross", "return", False)],
        15: [(1, 2, None, None, True)],
        18: [(1, 7, "rgb", "red", True)],
        19: [(1, 4, "green", "green", True), (5, 8, "blue", "blue", True)],
    }
    for number, edits in groups.items():
        lab = labs[number]
        lab["solution"] = _wrap(
            lab["solution"], [(start, end) for start, end, *_ in edits], [LIFT], [CLIP]
        )
        for index, (_, _, start_step, end_step, powered_condition) in enumerate(edits):
            if start_step is None:
                _goal_hint(lab, f"{ELECTRONICS_LIFT} {ELECTRONICS_CLIP}")
                _step(lab, "intro")["say"] += f" {ELECTRONICS_LIFT}"
                continue
            _insert(lab, start_step, _isolation_step(index, ELECTRONICS_LIFT))
            if powered_condition:
                _step(lab, end_step)["say"] += f" {ELECTRONICS_CLIP}"
                _step(lab, end_step).setdefault("hints", []).append(ELECTRONICS_CLIP)
            else:
                _insert(
                    lab, end_step,
                    _reconnect_step(index, ELECTRONICS_CLIP, CONNECTED),
                    after=True,
                )
        _goal_hint(lab, "Reconnect the battery only after checking the completed wiring.")

    free = labs[6]
    free["solution"].remove(CLIP)
    first_operating = next(i for i, op in enumerate(free["solution"]) if "toggle" in op)
    free["solution"].insert(first_operating, deepcopy(CLIP))
    _step(free, "intro")["say"] += (
        " Keep the battery disconnected until every component and wire is in place."
    )
    _goal_hint(free, "Finish the circuit with the battery off. Check the wiring, then clip it on.")
    _goal_hint(labs[13], "Keep the battery disconnected while connecting the current meter.")
    _goal_hint(labs[14], "Leave the battery disconnected during all continuity measurements.")
    _goal_hint(labs[16], "Make repairs with the battery disconnected; reconnect only to test.")

    book.add(
        "p0", 0, "Your first safe circuit", "build",
        "Disconnect the battery before changing a circuit. Inspect it before applying power.",
        preplaced=deepcopy(working_parts),
        tray=[part("safe470", "resistor", ohms=470)],
        steps=[
            say("workspace", "Use a dry, clear bench. Real circuits need supervision and suitable "
                "eye protection when there is an eye hazard. Never experiment with mains power."),
            predict("goggles", "Do ordinary gloves protect you from electric shock?",
                ["Yes, always", "No, use appropriate equipment and safe procedures"], 1,
                "Ordinary gloves are not electrical protection. Use the right equipment "
                "for the task, and disconnect the supply before changing a circuit."),
            _isolation_step(0, ELECTRONICS_LIFT),
            do("remove", "Remove resistor", "With the battery off, return the old resistor "
                "to the parts tray.", removed("r1"), point_at="D:7",
                hints=["Drag the old resistor from D7 back to its drawer."]),
            do("replace", "Fit resistor", "Fit the new 470 Ω resistor across the same holes.",
                placed("safe470", ["D:7", "D:12"]), point_at="D:7",
                hints=["Drag the new 470 Ω resistor from the parts tray to D7."]),
            do("test", "Inspect and test", ELECTRONICS_CLIP, status_is("led1", "GOOD"),
                point_at="BAT", hints=[ELECTRONICS_CLIP]),
            _isolation_step(1, "The LED works. Lift the battery clip again before leaving the bench."),
        ],
        goal=goal("Bench-ready", all_of(ISOLATED, placed("safe470"))),
        solution=[NEXT, answer(1), LIFT, remove("r1"), place("safe470", "D:7"), CLIP, LIFT],
    )

    book.labs[-1]["steps"][1]["illustration"] = "safety-goggles"


def hardware(book, working_parts):
    """Require the case to be shut down and mains isolated before internal modifications."""
    labs = {lab["order"]: lab for lab in book.labs}

    # Original solution slice, affected DO step(s), and whether the experiment must boot again.
    groups = {
        2: (2, 4, "seat", "seat", False),
        3: (3, 7, "paste", "fan", True),
        4: (2, 4, "place", "place", True),
        6: (3, 5, "fp", "fp", True),
        7: (1, 2, "ssd", "ssd", True),
        9: (2, 3, "seat", "seat", False),
        10: (1, 3, "cable", "cable", True),
        11: (2, 3, None, None, True),
        13: (2, 6, None, None, True),
        16: (2, 3, "fit", "fit", True),
    }
    for number, (start, end, start_step, end_step, boot) in groups.items():
        lab = labs[number]
        following = lab["solution"][end:]
        extra = ([RECONNECT] + ([] if following and "press" in following[0] else [BOOT])) if boot else []
        lab["solution"] = _wrap(lab["solution"], [(start, end)], [SHUTDOWN, UNPLUG], extra)
        if start_step:
            _insert(lab, start_step, _isolation_step(0, PC_ISOLATE))
            if boot:
                _insert(lab, end_step, _reconnect_step(0, PC_RECONNECT, CONNECTED),
                        after=True)
        else:
            _goal_hint(lab, PC_ISOLATE)
        if boot:
            _goal_hint(lab, f"{PC_RECONNECT} Press the case power button to test your work.")

    # A deliberate simulated thermal fault is never a real-world experiment to repeat.
    _step(labs[3], "intro")["say"] += (
        " This is a simulated failure demonstration. Never power a real CPU without cooling."
    )
    # Start with no supply installed: the new scene starts with its mains disconnected.
    for number, anchor in [(5, "switch"), (12, "on")]:
        lab = labs[number]
        # Power may be reconnected only after fitting the supply and all cables.
        position = next(i for i, op in enumerate(lab["solution"])
                        if "toggle" in op or "press" in op)
        lab["solution"].insert(position, deepcopy(RECONNECT))
        _insert(lab, anchor, _reconnect_step(0, PC_RECONNECT, CONNECTED))

    full = labs[14]
    first_press = next(i for i, op in enumerate(full["solution"]) if "press" in op)
    full["solution"].insert(first_press, deepcopy(RECONNECT))
    _step(full, "intro")["say"] += " Build with mains disconnected."
    _goal_hint(full, f"{PC_RECONNECT} Press the case power button when assembly is complete.")

    for number in (8, 15):
        lab = labs[number]
        variants = lab["solution"][0]["variants"]
        for index, ops in enumerate(variants):
            # The PSU-off variant only needs operating controls, not component changes.
            if number == 15 and lab["variants"][index]["name"] == "psu-off":
                continue
            variants[index] = _wrap(ops, [(1, len(ops))], [SHUTDOWN, UNPLUG],
                                    [RECONNECT, BOOT])
        _goal_hint(lab, f"{PC_ISOLATE} Make the repair, then {PC_RECONNECT.lower()} "
                         "Press the case power button to check it.")

    book.add(
        "p0", 0, "Prepare your PC bench", "build",
        "A switched-off PC can still have mains connected. Shut down and unplug before servicing.",
        preplaced=deepcopy(working_parts),
        tray=[],
        steps=[
            say("workspace", "Work on a dry, clear surface. For real PC servicing, follow the "
                "manufacturer's anti-static and residual-power instructions. Use an appropriate "
                "ESD strap when specified. Never open a power supply enclosure."),
            predict("standby", "Is a PC safe to service just because its screen is dark?",
                ["Yes", "No, shut it down and disconnect mains first"], 1,
                "The board can still receive standby power. Shut down and unplug the equipment. "
                "Follow its instructions for residual charge before handling internal parts."),
            do("shutdown", "Shut down", "Use Shut down in the power strip above the bench.",
                CONNECTED, hints=["Tap Shut down."]),
            _isolation_step(0, PC_ISOLATE),
            do("remove", "Remove memory", "With power disconnected, lift the second RAM stick out of its slot "
                "and set it on the bench.", removed("ram2"), point_at="DIMM_B2",
                hints=["Lift the RAM from DIMM B2 and set it on the bench."]),
            do("replace", "Fit memory", "Hold memory by its edges in real life. Refit the stick "
                "in the highlighted slot.", placed("ram2", ["DIMM_B2"]), point_at="DIMM_B2",
                hints=["Refit the same RAM stick in DIMM B2."]),
            _reconnect_step(0, PC_RECONNECT, CONNECTED),
            do("boot", "Test the PC", "Press the case power button to check your work.",
                status_is("pc", "BOOTS"), hints=["Tap the POWER button on the case."]),
            _isolation_step(1, "The PC boots. Shut down and unplug it again before leaving."),
        ],
        goal=goal("Bench-ready", all_of(ISOLATED, placed("ram2", ["DIMM_B2"]))),
        solution=[NEXT, answer(1), SHUTDOWN, UNPLUG, remove("ram2"), place("ram2", "DIMM_B2"),
                  RECONNECT, BOOT, SHUTDOWN, UNPLUG],
    )
    book.labs[-1]["steps"][0]["illustration"] = "safety-wrist-strap"
