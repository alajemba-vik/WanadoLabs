"""Checks that no Electronics lab plugs a part into a hole hidden under another part's body.

A trimmer potentiometer's square body sits over the three rows above its legs and one column either
side of its middle leg. On a real board those holes can't be reached, and on the bench a part
plugged there lies under the trimmer and steals its drags. build_packs.py runs this on every lab,
from its starting layout through each move of its solution, and refuses to build if one breaks it.
"""

ROWS = ["A", "B", "C", "D", "E", "F", "G", "H", "I", "J"]
"""The terminal-strip rows, top to bottom; the centre gap lies between E and F."""

POT_ROWS_ABOVE = 3
"""How many rows above its legs a trimmer's body covers (Breadboard.ROW_Y and drawPot's body)."""

LEG_SPANS = {"resistor": [0, 5], "led": [0, 1], "rgb": [0, 1, 2, 3], "switch": [0, 1, 2],
             "pot": [0, 1, 2], "button": [0, 2]}
"""Each one-piece part's legs, as column offsets from the hole it is placed at."""


def _split(socket: str) -> tuple[str, int] | None:
    row, _, col = socket.partition(":")
    return (row, int(col)) if row in ROWS and col.isdigit() else None


def _legs(spec: dict, anchor: str) -> list[str]:
    """The holes a one-piece part's legs go in when it is placed at `anchor`."""
    split = _split(anchor)
    if split is None:
        return [anchor]
    row, col = split
    legs = [f"{row}:{col + offset}" for offset in LEG_SPANS.get(spec["type"], [0])]
    if spec["type"] == "button":
        below = ROWS[ROWS.index(row) + 1]
        legs += [f"{below}:{col}", f"{below}:{col + 2}"]
    return legs


def _covered(pot_anchor: str) -> set[str]:
    """The holes under a trimmer's body, not counting its own legs."""
    row, col = _split(pot_anchor)
    first = ROWS.index(row)
    half = ROWS[:5] if first < 5 else ROWS[5:]
    rows = [r for r in half if first - POT_ROWS_ABOVE <= ROWS.index(r) < first]
    return {f"{r}:{c}" for r in rows for c in (col, col + 1, col + 2)}


class _Bench:
    def __init__(self, parts: list[dict]):
        self.specs = {spec["id"]: spec for spec in parts}
        self.holes: dict[str, dict[str, str]] = {}
        for spec in parts:
            if "at" in spec:
                self.place(spec["id"], spec["at"])
            for pin in ("a", "b", "red", "black"):
                if pin in spec:
                    self.holes.setdefault(spec["id"], {})[pin] = spec[pin]

    def place(self, part_id: str, anchor: str) -> None:
        legs = _legs(self.specs.get(part_id, {"type": ""}), anchor)
        self.holes[part_id] = {str(i): hole for i, hole in enumerate(legs)}

    def apply(self, op: dict) -> None:
        if "place" in op:
            self.place(op["place"], op["at"])
        elif "pin" in op:
            part_id, pin, *socket = op["pin"]
            if socket:
                self.holes.setdefault(part_id, {})[pin] = socket[0]
            else:
                self.holes.get(part_id, {}).pop(pin, None)
        elif "remove" in op:
            self.holes.pop(op["remove"], None)

    def problems(self) -> list[str]:
        found = []
        for pot_id, legs in self.holes.items():
            if self.specs.get(pot_id, {}).get("type") != "pot" or "0" not in legs:
                continue
            hidden = _covered(legs["0"])
            for part_id, holes in self.holes.items():
                for hole in holes.values():
                    if part_id != pot_id and hole in hidden:
                        found.append(f"{part_id} in {hole.replace(':', '')} is under {pot_id}")
        return found


def check(lab: dict) -> list[str]:
    """Every hole under a trimmer that the lab's layout or solution plugs something into."""
    if lab.get("field") != "electronics":
        return []
    bench = _Bench(lab.get("preplaced", []) + lab.get("tray", []))
    found = bench.problems()
    solution = lab.get("solution", [])
    if solution and "variants" in solution[0]:
        solution = solution[0]["variants"][0]
    for op in solution:
        bench.apply(op)
        found += bench.problems()
    return sorted(set(found))
