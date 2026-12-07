"""Building blocks shared by make_labs.py, make_hardware_labs.py and build_packs.py.

Every builder returns the plain dict the app's lab loader reads. Keys are written in a fixed order,
so rebuilding the packs gives byte-for-byte the same JSON unless a lab really changed.
"""

import json
import shutil
from pathlib import Path

REPO_DIR = Path(__file__).resolve().parent.parent
PACKS_DIR = REPO_DIR / "firebase" / "public" / "packs"
"""Packs served by Firebase Hosting. build_packs.py also bundles them into the app."""

PACK_VERSION = 2
"""The version folder a generated pack is written to, unless its workshop has its own below."""

FIELD_PACK_VERSIONS = {"hardware": 3}
"""Workshops whose content changed since PACK_VERSION. A published version is immutable: a
challenge pins the version its labs were played at, so changed labs go in a new folder and the old
one stays served. Hardware 3: the monitor on the desk, the open case's rear ports and the side
panel."""

CORE_VERSION = 3
"""The core pack's version: it changes whenever any workshop's part texts or reactions change."""

CORE_DIR = PACKS_DIR / "core" / str(CORE_VERSION)
"""The core pack: the catalog and each workshop's part texts."""


def pack_version(pack_id: str) -> int:
    """The version folder pack `pack_id` (`core` or `<field>-<project>`) is written to."""
    if pack_id == "core":
        return CORE_VERSION
    return FIELD_PACK_VERSIONS.get(pack_id.split("-")[0], PACK_VERSION)


def stage_pack_versions() -> None:
    """Copy existing media and metadata into the new immutable pack version."""
    for pack in PACKS_DIR.iterdir():
        if not pack.is_dir():
            continue
        version = pack_version(pack.name)
        target = pack / str(version)
        if target.exists():
            continue
        previous = [
            child for child in pack.iterdir()
            if child.is_dir() and child.name.isdigit() and int(child.name) < version
        ]
        if previous:
            shutil.copytree(max(previous, key=lambda child: int(child.name)), target)


def write_json(path: Path, data) -> None:
    """Writes pack JSON the way the app expects it: UTF-8, one-space indent, no escaped accents.
    Creates the folder if needed."""
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=1, ensure_ascii=False), encoding="utf-8")


def read_json(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


# ---------------------------------------------------------------- parts on the bench


def part(part_id: str, part_type: str, **props) -> dict:
    """One part. `props` keep the order they are passed in, which is their order in the JSON."""
    return {"id": part_id, "type": part_type, **props}


def in_tray(spec: dict) -> dict:
    """The same part, loose in the tray: without the socket (`at`) or cable ends (`a`, `b`)."""
    return {key: value for key, value in spec.items() if key not in ("at", "a", "b")}


# ---------------------------------------------------------------- facts the simulator reports


def fact(name: str, **bounds) -> dict:
    """A fact within bounds, e.g. fact("led1.mA", min=10, max=20)."""
    return {"fact": name, **bounds}


def fact_is(name: str, value) -> dict:
    """A fact with an exact value. `is` is a Python keyword, so it can't be a keyword argument."""
    return {"fact": name, "is": value}


def status_is(subject: str, status: str) -> dict:
    """The `<subject>.status` fact, e.g. status_is("led1", "GOOD")."""
    return fact_is(f"{subject}.status", status)


def reaction(fact_name: str, value: str) -> str:
    """A key of a `reactions` map: what Puff-Puff says when the fact takes this value."""
    return f"{fact_name}={value}"


def status_reaction(subject: str, status: str) -> str:
    """The reaction key for `<subject>.status`; `subject` may be "*" for any part."""
    return reaction(f"{subject}.status", status)


# ---------------------------------------------------------------- conditions
# The keywords match core/lab/Condition.kt, which reads them.


def all_of(*conditions: dict) -> dict:
    return {"all": list(conditions)}


def sequence(*conditions: dict) -> dict:
    """True once the conditions have been true one after another, in this order."""
    return {"seq": list(conditions)}


def hold(condition: dict, ms: int) -> dict:
    """True once `condition` has stayed true for `ms` milliseconds."""
    return {"hold": condition, "ms": ms}


def joined(socket_a: str, socket_b: str) -> dict:
    """True when the two sockets are electrically connected."""
    return {"joined": [socket_a, socket_b]}


def placed(part_id_or_type: str, at: list[str] | None = None) -> dict:
    """True when the part is on the bench (in the sockets `at`, if given). Condition.kt accepts a
    part id ("r470") or a part type ("resistor", meaning any resistor)."""
    condition = {"placed": part_id_or_type}
    if at:
        condition["at"] = at
    return condition


def removed(part_id: str) -> dict:
    return {"removed": part_id}


def probes_on(socket_a: str, socket_b: str) -> dict:
    """True when the meter's two probes touch these sockets."""
    return {"probesOn": [socket_a, socket_b]}


# ---------------------------------------------------------------- lab fields


def goal(label: str, condition: dict | None = None) -> dict:
    """The lab's goal. Without a condition the lab is done when its last step is."""
    return {"label": label, **(condition or {})}


def readout(kind: str, fact_name: str, label: str) -> dict:
    """The instrument shown above the bench, reading one fact."""
    return {"type": kind, "fact": fact_name, "label": label}


def replacement(after: str, button: str, part_id: str) -> dict:
    """A `recover` entry: once fact `after` is true, a button offers a fresh copy of the part."""
    return {"after": after, "button": button, "replace": part_id}


def variant(name: str, parts: list[dict], remove: list[str] | None = None) -> dict:
    """One version of a lab's setup: `remove` takes preplaced parts away, `parts` adds or
    replaces parts."""
    spec = {"name": name}
    if remove is not None:
        spec["remove"] = remove
    spec["parts"] = parts
    return spec


# ---------------------------------------------------------------- steps


def focus_rect(rect: tuple) -> dict:
    """A focus rectangle given as (x, y, w, h) in bench millimetres."""
    return dict(zip("xywh", rect))


def do(step_id, label, say, done_when, focus=None, point_at=None, hints=None,
       point_next=None) -> dict:
    """A step the learner finishes by making `done_when` true on the bench. `point_next` is a
    second target that glows once a meter probe reaches `point_at`'s strip (the other probe's)."""
    step = {"id": step_id, "kind": "do", "label": label, "say": say, "doneWhen": done_when}
    if focus:
        step["focus"] = focus_rect(focus)
    if point_at:
        step["pointAt"] = point_at
    if point_next:
        step["pointNext"] = point_next
    if hints:
        step["hints"] = hints
    return step


def say(step_id, text, **extra) -> dict:
    """A step where Puff-Puff only talks; the learner taps on."""
    return {"id": step_id, "kind": "say", "label": "", "say": text, **extra}


def predict(step_id, ask, options, answer, why, hints=None, point_at=None,
            point_next=None) -> dict:
    """A multiple-choice guess; `answer` is the index of the right option. `point_at` and
    `point_next` light the places the question is about, so the learner sees them on the bench."""
    step = {
        "id": step_id,
        "kind": "predict",
        "label": "Guess",
        "ask": ask,
        "options": options,
        "answer": answer,
        "why": why,
    }
    if point_at:
        step["pointAt"] = point_at
    if point_next:
        step["pointNext"] = point_next
    if hints:
        step["hints"] = hints
    return step


def hinted(*hints: tuple[str, dict | None]) -> dict:
    """A lab's hints, each with the condition that means its advice is already followed (or None),
    as the lab's `hints` and `hintsDone`. A free build's hints then skip what is already built."""
    return {"hints": [text for text, _ in hints], "hintsDone": [done for _, done in hints]}


def pick_step(step_id, label, say, rounds, hints=None) -> dict:
    """Rounds of "tap the right thing"; each round names the ids that count as correct."""
    step = {"id": step_id, "kind": "pick", "label": label, "say": say, "rounds": rounds}
    if hints:
        step["hints"] = hints
    return step


def pick_round(say: str, correct: list[str], highlight: str | None = None) -> dict:
    """One round of a pick step; `highlight` marks the thing the round asks about."""
    spec = {"say": say}
    if highlight:
        spec["highlight"] = highlight
    spec["correct"] = correct
    return spec


# ---------------------------------------------------------------- words in steps and hints
# A hint is one instruction a beginner can follow: which part, where it is, what to do with it and
# the exact place it goes, as the bench shows it.

PARTS_TRAY = "the parts tray"
"""Where parts wait until they go on the bench. The app's code calls it the tray."""
FROM_TRAY = f"from {PARTS_TRAY}"
IN_TRAY = f"in {PARTS_TRAY}"
TURN_ROUND = f"drag it back to {PARTS_TRAY}, tap it there to turn it round, and put it in again"
"""How the learner turns a part that only fits one way: a tap turns it only in the tray."""


def drag_from_tray(part_name: str, where: str) -> str:
    """A hint that takes one part from the parts tray to `where` on the bench."""
    return f"Drag the {part_name} {FROM_TRAY} {where}."


def run_from_tray(part_name: str, first: str, second: str) -> str:
    """A hint for a jumper or cable from the parts tray: the two places its ends go."""
    return (
        f"Pick up the {part_name} {FROM_TRAY}, plug one end into {first} "
        f"and the other into {second}."
    )


# ---------------------------------------------------------------- solution actions
# The test suite replays a lab's "solution" list of these actions to prove it can be finished.

NEXT = {"next": 1}
"""Taps on past a "say" step."""


def answer(option: int) -> dict:
    return {"answer": option}


def pin(part_id: str, pin_name: str, socket: str) -> dict:
    """Drops one end of a part (a lead, a probe, a cable end) into a socket."""
    return {"pin": [part_id, pin_name, socket]}


def place(part_id: str, at: str) -> dict:
    return {"place": part_id, "at": at}


def remove(part_id: str) -> dict:
    return {"remove": part_id}


def pick(target: str) -> dict:
    return {"pick": target}


def tap(socket: str) -> dict:
    return {"tap": socket}


def flip(part_id: str) -> dict:
    return {"flip": part_id}


def toggle(part_id: str) -> dict:
    return {"toggle": part_id}


def turn(part_id: str, to: float) -> dict:
    return {"turn": part_id, "to": to}


def press(part_id: str, down: int | None = None) -> dict:
    """Presses a button; `down` 1 or 0 holds or releases it instead of a single click."""
    action = {"press": part_id}
    if down is not None:
        action["down"] = down
    return action


def wait(ms: int) -> dict:
    return {"wait": ms}


def variants(*solutions: list) -> dict:
    """One solution per variant of a lab, in the order of the lab's `variants` list."""
    return {"variants": list(solutions)}


# ---------------------------------------------------------------- labs, packs and the catalog


def lab_file(order: int) -> str:
    """A lab's file inside its pack."""
    return f"labs/{order:02d}.json"


class LabBook:
    """The labs of one workshop: collects them, writes them into their packs and lists them in the
    catalog.

    Each project of the workshop is its own pack, named `<field>-<project>`.
    """

    def __init__(self, field: str, workspace: dict, overview: dict):
        self.field = field
        self.workspace = workspace
        self.overview = overview
        self.labs: list[dict] = []

    def add(self, project, order, title, activity, learned, **extra) -> None:
        """Adds one lab. `extra` holds the rest (steps, goal, hints, solution, …) in JSON order."""
        lab = {
            "id": f"{self.field}/{project}/{order:02d}",
            "field": self.field,
            "project": project,
            "order": order,
            "title": title,
            "activity": activity,
            "learned": learned,
            "workspace": self.workspace,
            "overview": self.overview,
        }
        lab.update(extra)
        self.labs.append(lab)

    def pack_id(self, project: str) -> str:
        return f"{self.field}-{project}"

    def write_labs(self) -> None:
        for lab in self.labs:
            pack_id = self.pack_id(lab["project"])
            pack_dir = PACKS_DIR / pack_id / str(pack_version(pack_id))
            write_json(pack_dir / lab_file(lab["order"]), lab)

    def catalog_entry(self, title: str, blurb: str, projects: list[tuple[str, str, str]]) -> dict:
        """The workshop's catalog entry. `projects` holds (id, title, blurb) in display order."""
        entry = {
            "id": self.field,
            "title": title,
            "blurb": blurb,
            "active": True,
            "cover": f"covers/{self.field}.png",
            "projects": [
                {
                    "id": project_id,
                    "title": project_title,
                    "blurb": project_blurb,
                    "pack": self.pack_id(project_id),
                    "labs": [
                        {
                            "id": lab["id"],
                            "order": lab["order"],
                            "title": lab["title"],
                            "activity": lab["activity"],
                            "file": lab_file(lab["order"]),
                        }
                        for lab in self.labs
                        if lab["project"] == project_id
                    ],
                }
                for project_id, project_title, project_blurb in projects
            ],
        }

        induction = next((lab for lab in self.labs if lab["project"] == "p0"), None)
        if induction:
            entry["safety"] = {
                "id": "p0",
                "title": "Before you build",
                "blurb": "Learn the safe way to prepare, build and test your workbench.",
                "pack": self.pack_id("p0"),
                "labs": [{
                    "id": induction["id"],
                    "order": induction["order"],
                    "title": induction["title"],
                    "activity": induction["activity"],
                    "file": lab_file(induction["order"]),
                }],
            }
        return entry

    def parts_dir(self) -> Path:
        """Where the workshop's part texts (and reactions) live in the core pack."""
        return CORE_DIR / "fields" / self.field
