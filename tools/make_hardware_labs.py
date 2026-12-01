#!/usr/bin/env python3
"""Writes the PC Hardware lab files, part texts and reactions, and adds the field to the catalog.
Run after tools/make_labs.py (which rewrites the catalog), then tools/build_packs.py:
    python3 tools/make_labs.py && python3 tools/make_hardware_labs.py && python3 tools/build_packs.py
Each lab carries a "solution" block; the test suite replays it to prove the lab can be completed."""
import json, os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "firebase", "public", "packs")
OVERVIEW = {"x": -48, "y": -8, "w": 154, "h": 166}
CASE = {"type": "pc-case"}
TEMP = {"type": "pcmon", "fact": "cpu.temp", "label": "Simulated CPU temperature"}
FPS = {"type": "pcmon", "fact": "pc.fps", "label": "Simulated game benchmark"}
LOAD = {"type": "pcmon", "fact": "psu.load", "label": "Estimated full-load power"}

# ---------------------------------------------------------------- parts
MONITOR = {"id": "monitor", "type": "monitor"}
def pwr(on=False): return {"id": "pwr", "type": "power", "on": on}
def psu(id="psu", watts=650, on=True, placed=True):
    d = {"id": id, "type": "psu", "watts": watts, "on": on}
    if placed: d["at"] = "PSU_BAY"
    return d
def cable(id, kind, a=None, b=None):
    d = {"id": id, "type": "cable", "kind": kind}
    if a: d["a"] = a
    if b: d["b"] = b
    return d
C24 = cable("c24", "atx24", "PSU_24", "MB_24")
C8 = cable("c8", "eps8", "PSU_EPS", "MB_EPS")
FP = cable("fp", "fp", "CASE_FP", "F_PANEL")
HDMI_MB = cable("hdmi", "hdmi", "MON_HDMI", "MB_HDMI")
HDMI_GPU = cable("hdmi", "hdmi", "MON_HDMI", "GPU1_HDMI")
CPCIE = cable("cpcie", "gpu16", "PSU_PCIE", "GPU1_PWR")
CFAN = cable("cfan", "fan", "COOLER_FAN", "CPU_FAN")
CPU = {"id": "cpu", "type": "cpu", "at": "CPU"}
PASTE = {"id": "paste", "type": "paste", "at": "PASTE"}
COOLER = {"id": "cooler", "type": "cooler", "at": "COOLER"}
RAM1 = {"id": "ram1", "type": "ram", "gb": 8, "at": "DIMM_A2"}
RAM2 = {"id": "ram2", "type": "ram", "gb": 8, "at": "DIMM_B2"}
SSD = {"id": "ssd", "type": "ssd", "at": "M2_1"}
GPU = {"id": "gpu", "type": "gpu", "name": "RX-320", "watts": 320, "fps": 160, "at": "PCIE1"}

def tray(spec):
    """The same part, but loose in the tray."""
    return {k: v for k, v in spec.items() if k not in ("at", "a", "b")}

# A working "test bench": power, front panel, screen. Project 1 uses it so the learner can focus on the parts.
def bench(on): return [MONITOR, pwr(on), psu(), C24, C8, FP, HDMI_MB]
BENCH = bench(True)
COOLING = [CPU, PASTE, COOLER, CFAN]
MEMORY = [RAM1, RAM2]
FULL_NO_GPU = BENCH + COOLING + MEMORY + [SSD]
FULL = [MONITOR, pwr(True), psu(), C24, C8, FP, HDMI_GPU, CPCIE] + COOLING + MEMORY + [SSD, GPU]

# ---------------------------------------------------------------- helpers
def fact(name, **kw): return dict(fact=name, **kw)
def is_(name, value): return {"fact": name, "is": value}
def do(id, label, say, done, focus=None, point=None):
    s = {"id": id, "kind": "do", "label": label, "say": say, "doneWhen": done}
    if focus: s["focus"] = dict(zip("xywh", focus))
    if point: s["pointAt"] = point
    return s
def say(id, text, **kw): return dict(id=id, kind="say", label="", say=text, **kw)
def predict(id, ask, options, answer, why): return {"id": id, "kind": "predict", "label": "Guess", "ask": ask, "options": options, "answer": answer, "why": why}
def pin(part, p, socket): return {"pin": [part, p, socket]}
def place(part, at): return {"place": part, "at": at}
PRESS = {"press": "pwr"}
BOOTS = is_("pc.status", "BOOTS")
pressed = lambda n=1: fact("pwr.presses", min=n)

# Focus rectangles (x, y, w, h) in the case's millimetres.
F_CPU = (14, 6, 44, 44)
F_RAM = (56, 2, 34, 58)
F_BOARD_TOP = (-2, -4, 104, 64)
F_GPU = (-2, 56, 104, 60)
F_PSU = (10, 112, 96, 46)
F_FRONT = (-40, 40, 70, 90)
F_SCREEN = (-48, -6, 70, 56)
F_ALL = (OVERVIEW["x"], OVERVIEW["y"], OVERVIEW["w"], OVERVIEW["h"])

LABS = []
def lab(project, order, title, activity, learned, **kw):
    d = {"id": f"hardware/{project}/{order:02d}", "field": "hardware", "project": project, "order": order,
         "title": title, "activity": activity, "learned": learned, "workspace": CASE, "overview": OVERVIEW}
    d.update(kw); LABS.append(d)

# ================================================================ Project 1: The brain and memory
lab("p1", 1, "Meet the parts", "identify", "A PC is a few big parts with clear jobs: the CPU thinks, RAM remembers for now, the SSD keeps files, the GPU draws, the PSU powers it all.",
    preplaced=[MONITOR, pwr()],
    tray=[tray(CPU), tray(RAM1), tray(GPU), tray(SSD), psu(placed=False, on=False)],
    steps=[
        say("intro1", "This is an open PC case. The big board is the motherboard: every part plugs into it.", names=True),
        say("intro2", "Each part has one job. Let's meet them before we build."),
        {"id": "find", "kind": "pick", "label": "Find", "say": "Find the parts.", "rounds": [
            {"say": "Find the CPU, the computer's brain. It runs every instruction.", "correct": ["cpu"]},
            {"say": "Now a stick of RAM: fast short-term memory that forgets when the power goes off.", "correct": ["ram1"]},
            {"say": "Find the SSD. It keeps your files and the operating system, even when the PC is off.", "correct": ["ssd"]},
            {"say": "Find the graphics card, the GPU. Thousands of tiny cores draw every frame on screen.", "correct": ["gpu"]},
            {"say": "Last one: the power supply. It turns wall power into the steady voltages the parts need.", "correct": ["psu"]}]},
    ],
    goal={"label": "Five parts found"},
    hints=["The CPU is the small square with a gold triangle in one corner.", "The graphics card is the long one with fans."],
    solution=[{"next": 1}, {"next": 1}, {"pick": "cpu"}, {"pick": "ram1"}, {"pick": "ssd"}, {"pick": "gpu"}, {"pick": "psu"}])

lab("p1", 2, "Seat the CPU", "build", "A CPU only fits one way: match its gold triangle to the mark on the socket.",
    preplaced=BENCH, tray=[{"id": "cpu", "type": "cpu", "rot": True}], instrument=TEMP,
    reactions={"pc.status=NO_RAM": "The CPU is in. The DRAM light means it is looking for memory next. That is the next lab."},
    steps=[
        say("intro", "Someone has wired the power for you. In project 2 you will do that part yourself."),
        predict("guess", "The CPU has a small gold triangle in one corner. Where should it go?",
                ["Over the gold mark on the socket", "Any corner, it is square", "Toward the memory slots"], 0,
                "Hundreds of tiny contacts must line up exactly, so the triangle must sit over the socket's mark."),
        do("seat", "CPU", "Tap the CPU in the tray to turn it until its triangle is top-left, then drop it into the socket.", is_("cpu.status", "SEATED"), F_CPU, "CPU"),
    ],
    goal={"label": "CPU seated", "all": [is_("cpu.status", "SEATED")]},
    hints=["Look at the socket: its gold triangle is in the top-left corner.", "Drag the CPU back to the tray, tap it once to turn it round, and place it again."],
    solution=[{"next": 1}, {"answer": 0}, {"flip": "cpu"}, place("cpu", "CPU")])

lab("p1", 3, "Keep it cool", "measure", "A CPU turns its power into heat. Paste and a cooler with a running fan carry that heat away.",
    preplaced=bench(False) + [CPU] + MEMORY + [SSD], tray=[tray(PASTE), tray(COOLER), tray(CFAN)], instrument=TEMP,
    reactions={"pc.status=OVERHEAT": "It hit {cpu.temp} °C and switched itself off to save the CPU. It needs a cooler."},
    steps=[
        say("intro", "This PC has no cooler. In a real PC, temperature rises over seconds or minutes; this safe simulation fast-forwards that change so you can watch the reading and learn from it.", names=True),
        do("try", "Power", "Press the power button, then check the simulated CPU temperature at the top of the bench.", pressed(), F_FRONT),
        predict("guess", "What is thermal paste for?",
                ["It fills tiny air gaps so heat flows into the cooler", "It glues the cooler down", "It conducts electricity to the CPU"], 0,
                "Metal surfaces look flat but have tiny bumps. Air in between blocks heat; paste fills those gaps."),
        do("paste", "Paste", "Put a pea-sized dot of paste on the middle of the CPU.", {"placed": "paste"}, F_CPU, "PASTE"),
        do("cooler", "Cooler", "Now set the cooler on top of the CPU.", {"placed": "cooler"}, F_CPU, "COOLER"),
        do("fan", "Fan", "Plug the cooler's fan cable into the CPU_FAN header.", {"joined": ["COOLER_FAN", "CPU_FAN"]}, F_CPU, "CPU_FAN"),
        do("on", "Power", "Press the power button again and watch the temperature.", BOOTS, F_FRONT),
    ],
    goal={"label": "Running cool", "all": [BOOTS, fact("cpu.temp", max=60)]},
    whatIf="Lift the paste off (take the cooler off first), put the cooler back and see how hot it runs.",
    hints=["Paste first, then the cooler, then the fan cable.", "The CPU_FAN header is the small plug just above the memory slots."],
    solution=[{"next": 1}, PRESS, {"answer": 0}, place("paste", "PASTE"), place("cooler", "COOLER"),
              pin("cfan", "a", "COOLER_FAN"), pin("cfan", "b", "CPU_FAN"), PRESS])

lab("p1", 4, "Memory in pairs", "choose", "Two sticks in slots A2 and B2 run in dual channel: two paths to memory at once.",
    preplaced=bench(False) + COOLING + [SSD], tray=[tray(RAM1), tray(RAM2)], instrument=FPS,
    reactions={"pc.status=NO_RAM": "", "pc.status=BOOTS": "It boots. Check the RAM slots for speed."},
    steps=[
        say("intro", "RAM comes in pairs because the CPU has two memory channels, A and B. One stick per channel doubles the paths."),
        predict("guess", "You have two sticks. Which two slots give dual channel the way the board's manual says?",
                ["A1 and A2", "A2 and B2", "B1 and B2"], 1,
                "One stick in each channel. The manual picks A2 and B2 because they are wired best for speed."),
        do("place", "RAM", "Push both sticks into the slots you chose. The light-grey slots are the ones to fill first.",
           {"all": [{"placed": "ram1"}, {"placed": "ram2"}]}, F_RAM, "DIMM_A2"),
        do("on", "Power", "Press the power button.", pressed(), F_FRONT),
    ],
    goal={"label": "Dual channel", "all": [is_("ram.status", "GOOD"), BOOTS]},
    hints=["A and B are the two channels. Each needs one stick.", "Use the light-grey slots: A2 and B2."],
    solution=[{"next": 1}, {"answer": 1}, place("ram1", "DIMM_A2"), place("ram2", "DIMM_B2"), PRESS])

# ================================================================ Project 2: Power and first boot
NO_POWER = [MONITOR, pwr(), FP, HDMI_MB] + COOLING + MEMORY
lab("p2", 5, "Fit the power supply", "build", "The PSU feeds the board through the 24-pin cable and the CPU through its own 8-pin cable.",
    preplaced=NO_POWER, tray=[psu(on=False, placed=False), tray(C24), tray(C8)],
    reactions={"board.power=GOOD": ""},
    steps=[
        say("intro", "Now you wire the power yourself. The PSU sits in the bay at the bottom of the case.", names=True),
        do("bay", "PSU", "Slide the power supply into the bay.", {"placed": "psu"}, F_PSU, "PSU_BAY"),
        do("atx", "24-pin", "Connect the wide 24-pin cable from the PSU to the board's right edge.", {"joined": ["PSU_24", "MB_24"]}, (10, 20, 96, 138), "MB_24"),
        do("eps", "8-pin", "Now the 8-pin CPU cable, up to the top-left corner of the board.", {"joined": ["PSU_EPS", "MB_EPS"]}, (-2, -4, 104, 162), "MB_EPS"),
        do("switch", "Switch", "Tap the PSU to flip its switch to I (on).", fact("psu.on", min=1), F_PSU),
    ],
    goal={"label": "Standby power", "all": [is_("board.power", "GOOD"), fact("psu.on", min=1)]},
    hints=["Each cable only fits its own plug.", "The 8-pin plug is next to the CPU, in the top-left corner."],
    solution=[{"next": 1}, place("psu", "PSU_BAY"), pin("c24", "a", "PSU_24"), pin("c24", "b", "MB_24"),
              pin("c8", "a", "PSU_EPS"), pin("c8", "b", "MB_EPS"), {"toggle": "psu"}])

lab("p2", 6, "First power-on", "predict", "The case button is just a switch on a cable: it only works once the front-panel cable reaches the board.",
    preplaced=[MONITOR, pwr(), psu(), C24, C8, HDMI_MB] + COOLING + MEMORY, tray=[tray(FP)], instrument=TEMP,
    reactions={"pc.status=NO_BOOT": "It started and passed its checks! Now it is looking for a drive to start from."},
    steps=[
        predict("guess", "The front-panel cable is not plugged in yet. What happens if you press the power button?",
                ["Nothing happens", "The PC turns on anyway", "The PSU blows a fuse"], 0,
                "The button is only a switch on a thin cable. If the cable is not on the board, the board never hears it."),
        do("try", "Press", "Try it: press the power button.", pressed(), F_FRONT),
        say("nothing", "Nothing. Now give the button a way to reach the board."),
        do("fp", "Front panel", "Plug the front-panel cable into the F_PANEL header at the bottom-left of the board.", {"joined": ["CASE_FP", "F_PANEL"]}, F_FRONT, "F_PANEL"),
        do("on", "Press", "Press the power button again.", pressed(2), F_FRONT),
    ],
    goal={"label": "It starts", "all": [is_("pc.status", "NO_BOOT")]},
    goalSay="Press the power button to start it.",
    hints=["F_PANEL is the tiny row of gold pins at the bottom-left of the board.", "After plugging it in, press the button once more."],
    solution=[{"answer": 0}, PRESS, {"next": 1}, pin("fp", "b", "F_PANEL"), pin("fp", "a", "CASE_FP"), PRESS])

lab("p2", 7, "Give it storage", "build", "A PC needs a drive with an operating system to start from. A fast M.2 SSD plugs straight into the board.",
    preplaced=BENCH + COOLING + MEMORY, tray=[tray(SSD)], instrument=TEMP,
    steps=[
        say("intro", "It passes its checks, then stops: No boot drive found. There is nothing to start from."),
        do("ssd", "SSD", "Slide the SSD into the M.2 slot just below the CPU.", {"placed": "ssd"}, F_BOARD_TOP, "M2_1"),
    ],
    goal={"label": "Desktop ready", "all": [BOOTS]},
    hints=["The M.2 slot is the short connector below the CPU, marked M.2."],
    solution=[{"next": 1}, place("ssd", "M2_1")])

def remove_to_tray(*parts):
    return {"remove": [p["id"] for p in parts], "parts": [dict(tray(p), tray=True) for p in parts]}
lab("p2", 8, "Read the debug lights", "fix", "When a PC will not start, the debug lights show which check failed: CPU, DRAM, VGA or BOOT.",
    preplaced=FULL_NO_GPU, tray=[], instrument=TEMP,
    variants=[dict(name="no-memory", **remove_to_tray(RAM1, RAM2)),
              dict(name="no-cpu-power", **remove_to_tray(C8)),
              dict(name="no-drive", **remove_to_tray(SSD)),
              dict(name="fan-unplugged", **remove_to_tray(CFAN))],
    steps=[say("intro", "This PC will not start properly. Find the lit debug light beside the 24-pin plug, or read the screen, and fix what it points to.")],
    goal={"label": "Desktop ready", "all": [BOOTS]},
    goalSay="Find the fault and get it to the desktop.",
    hints=["CPU light: the CPU or its 8-pin power. DRAM: memory. VGA: the screen. BOOT: the drive.",
           "If the screen shows a message, it is telling you exactly what is missing.",
           "The part you need is waiting in the tray."],
    solution=[{"variants": [
        [{"next": 1}, place("ram1", "DIMM_A2"), place("ram2", "DIMM_B2")],
        [{"next": 1}, pin("c8", "a", "PSU_EPS"), pin("c8", "b", "MB_EPS")],
        [{"next": 1}, place("ssd", "M2_1")],
        [{"next": 1}, pin("cfan", "a", "COOLER_FAN"), pin("cfan", "b", "CPU_FAN")]]}])

# ================================================================ Project 3: The graphics card
lab("p3", 9, "Seat the graphics card", "build", "The top PCIe slot has 16 lanes straight to the CPU; that is where the graphics card goes.",
    preplaced=FULL_NO_GPU, tray=[tray(GPU)],
    reactions={"pc.status=NO_DISPLAY": "", "gpu.status=NO_POWER": "In its slot. It has no power cable yet; that is the next lab."},
    steps=[
        say("intro", "A GPU has thousands of small cores that all work at once. Games, video and AI all lean on it.", names=True),
        predict("guess", "There are two long slots. Which one gives the card full speed?",
                ["The top one, nearest the CPU", "The bottom one", "Both are the same"], 0,
                "They look alike, but the top slot is wired with 16 lanes to the CPU. The lower one only has 4."),
        do("seat", "GPU", "Push the graphics card into the top PCIe x16 slot.", {"placed": "gpu", "at": ["PCIE1"]}, F_GPU, "PCIE1"),
    ],
    goal={"label": "16 lanes", "all": [fact("gpu.lanes", min=16)]},
    hints=["The slots are labelled on the board: PCIe x16 and PCIe x4."],
    solution=[{"next": 1}, {"answer": 0}, place("gpu", "PCIE1")])

lab("p3", 10, "Feed the GPU", "predict", "A powerful graphics card needs its own PCIe power cable; the slot only gives 75 W.",
    preplaced=[p for p in FULL if p is not CPCIE], tray=[tray(CPCIE)], instrument=FPS,
    steps=[
        predict("guess", "The card is in its slot and the screen is plugged into it. Will it work yet?",
                ["No, it needs its own power cable", "Yes, the slot powers it", "Only at low settings"], 0,
                "The slot only gives 75 W, and this card needs 320 W. The rest comes through its own power cable from the power supply."),
        do("cable", "GPU power", "Plug the power cable into the top edge of the graphics card. Push it all the way in.", {"joined": ["PSU_PCIE", "GPU1_PWR"]}, (-2, 56, 104, 102), "GPU1_PWR"),
    ],
    goal={"label": "Card powered", "all": [is_("gpu.status", "GOOD"), BOOTS]},
    hints=["The PCIe cable starts at the left-hand socket on the PSU.", "The card's power socket is on its top edge, at the right."],
    solution=[{"answer": 0}, pin("cpcie", "a", "PSU_PCIE"), pin("cpcie", "b", "GPU1_PWR")])

lab("p3", 11, "No signal", "fix", "Once a PC has a graphics card, the screen plugs into the card, not the motherboard.",
    preplaced=[p for p in FULL if p is not HDMI_GPU] + [HDMI_MB], tray=[], instrument=FPS,
    steps=[
        say("intro", "Everything spins and the lights are on, but the screen says No signal. The VGA light is lit."),
        predict("guess", "Where should the screen cable go now that there is a graphics card?",
                ["Into the graphics card's port", "The motherboard's port is fine", "Either one works"], 0,
                "Once a graphics card is in, it's the one making the picture, so the screen plugs into the card."),
    ],
    goal={"label": "Picture on screen", "all": [BOOTS]},
    goalSay="Move the screen cable to the right port.",
    hints=["Follow the screen cable to where it ends on the board.", "The card's port is on its metal bracket, at the left edge."],
    solution=[{"next": 1}, {"answer": 0}, pin("hdmi", "b", "GPU1_HDMI")])

lab("p3", 12, "Pick the power supply", "choose", "Add up what the parts draw and pick a PSU with some headroom, but not far more than you need.",
    preplaced=[p for p in FULL if p["id"] != "psu"], tray=[psu("psu450", 450, placed=False), psu("psu650", 650, placed=False), psu("psu850", 850, placed=False)],
    instrument=LOAD,
    steps=[
        say("intro", "Add up the parts: CPU 125 W, graphics card 320 W, everything else about 50 W."),
        predict("guess", "That is about 495 W. Which power supply should you pick?", ["450 W", "650 W", "850 W"], 1,
                "450 W is less than the parts need, so the PC would switch off. 650 W gives them what they need with some room to spare. 850 W works too, but it's more than you need."),
        do("fit", "PSU", "Fit the power supply you chose.", {"placed": "psu"}, F_PSU, "PSU_BAY"),
        do("on", "Power", "Press the power button.", pressed(), F_FRONT),
    ],
    goal={"label": "Right-sized PSU", "all": [is_("psu.status", "GOOD"), BOOTS]},
    goalSay="Swap the power supply until it is the right size, then press the button.",
    hints=["Aim for a power supply that's about two-thirds to most of the way used at full power.", "495 W out of 650 W is about 76%."],
    solution=[{"next": 1}, {"answer": 1}, place("psu650", "PSU_BAY"), PRESS])

SLOW = [MONITOR, pwr(True), psu(), C24, C8, FP, cable("hdmi", "hdmi", "MON_HDMI", "GPU2_HDMI"), cable("cpcie", "gpu16", "PSU_PCIE", "GPU2_PWR")] \
    + COOLING + [dict(RAM1, at="DIMM_A1"), dict(RAM2, at="DIMM_A2"), SSD, dict(GPU, at="PCIE2")]
lab("p3", 13, "Benchmark it", "tune", "Same parts, different slots: 16 lanes for the GPU and dual-channel memory make the same PC much faster.",
    preplaced=SLOW, tray=[], instrument=FPS,
    reactions={"pc.status=NO_DISPLAY": "The card moved, so its cables need to follow it."},
    steps=[
        say("intro", "This PC works, but the game benchmark is slow. Get it to 140 frames per second without buying anything."),
        predict("guess", "What could be slowing it down?", ["The card is in the 4-lane slot", "The memory is in one channel", "Both of those"], 2,
                "Both. The lower slot only has 4 lanes, and both sticks are in channel A."),
    ],
    goal={"label": "140 FPS", "all": [BOOTS, fact("pc.fps", min=140)]},
    goalSay="Rearrange the parts until the benchmark reads 140 FPS or more.",
    hints=["Move the card to the top slot, then move its power and screen cables with it.", "Move one stick so there is one in A2 and one in B2."],
    solution=[{"next": 1}, {"answer": 2}, place("gpu", "PCIE1"), pin("cpcie", "b", "GPU1_PWR"), pin("hdmi", "b", "GPU1_HDMI"), place("ram1", "DIMM_B2")])

# ================================================================ Project 4: Build your own PC
lab("p4", 14, "Build it yourself", "free", "You can build a working PC from a bare board: CPU, cooling, memory, storage, graphics, power, and the screen.",
    preplaced=[MONITOR, pwr()],
    tray=[tray(CPU), tray(PASTE), tray(COOLER), tray(CFAN), tray(RAM1), tray(RAM2), tray(SSD), tray(GPU),
          psu(placed=False), tray(C24), tray(C8), tray(CPCIE), tray(FP), tray(HDMI_GPU)],
    instrument=FPS,
    steps=[say("intro", "No steps this time. Build the whole PC and get it to 140 FPS. Tap me if you get stuck.")],
    goal={"label": "Full build at 140 FPS", "all": [BOOTS, fact("pc.fps", min=140), fact("cpu.temp", max=60)]},
    goalSay="Build the PC, then press the power button.",
    hints=["Start on the board: CPU, paste, cooler and its fan cable.", "Memory in A2 and B2, the SSD below the CPU, the card in the top slot.",
           "Power: PSU in the bay, then the 24-pin, 8-pin and PCIe cables. Turn the PSU on.",
           "Front-panel cable to F_PANEL, screen cable to the card, then press the button."],
    solution=[{"next": 1}, place("cpu", "CPU"), place("paste", "PASTE"), place("cooler", "COOLER"), pin("cfan", "a", "COOLER_FAN"), pin("cfan", "b", "CPU_FAN"),
              place("ram1", "DIMM_A2"), place("ram2", "DIMM_B2"), place("ssd", "M2_1"), place("gpu", "PCIE1"),
              place("psu", "PSU_BAY"), pin("c24", "a", "PSU_24"), pin("c24", "b", "MB_24"), pin("c8", "a", "PSU_EPS"), pin("c8", "b", "MB_EPS"),
              pin("cpcie", "a", "PSU_PCIE"), pin("cpcie", "b", "GPU1_PWR"), pin("fp", "a", "CASE_FP"), pin("fp", "b", "F_PANEL"),
              pin("hdmi", "a", "MON_HDMI"), pin("hdmi", "b", "GPU1_HDMI"), PRESS])

lab("p4", 15, "Mystery no-boot", "fix", "Check a PC in order, the way it checks itself: power, CPU, memory, display, drive.",
    preplaced=FULL, tray=[], instrument=FPS,
    variants=[dict(name="no-cpu-power", **remove_to_tray(C8)),
              {"name": "loose-gpu-cable", "remove": ["cpcie"], "parts": [cable("cpcie", "gpu16", "PSU_PCIE")]},
              {"name": "wrong-screen-port", "remove": ["hdmi"], "parts": [HDMI_MB]},
              {"name": "psu-off", "remove": ["psu", "pwr"], "parts": [psu(on=False), pwr()]},
              dict(name="no-memory", **remove_to_tray(RAM1, RAM2))],
    steps=[say("intro", "A friend built this PC and it will not get to the desktop. One thing is wrong. Find it.")],
    goal={"label": "Desktop ready", "all": [BOOTS]},
    goalSay="Find the fault and get it to the desktop.",
    hints=["Is anything happening at all? If not, start at the power supply.", "Look at the debug lights and the screen.",
           "Follow every cable from end to end. One may be plugged in at only one end."],
    solution=[{"variants": [
        [{"next": 1}, pin("c8", "a", "PSU_EPS"), pin("c8", "b", "MB_EPS")],
        [{"next": 1}, pin("cpcie", "b", "GPU1_PWR")],
        [{"next": 1}, pin("hdmi", "b", "GPU1_HDMI")],
        [{"next": 1}, {"toggle": "psu"}, PRESS],
        [{"next": 1}, place("ram1", "DIMM_A2"), place("ram2", "DIMM_B2")]]}])

def card(id, name, watts, fps): return {"id": id, "type": "gpu", "name": name, "watts": watts, "fps": fps}
lab("p4", 16, "Upgrade the graphics card", "choose", "The best upgrade is the one that meets your goal and still fits your power supply.",
    preplaced=[p for p in FULL if p["id"] != "gpu"],
    tray=[card("gpu160", "RX-160", 160, 90), card("gpu320", "RX-320", 320, 160), card("gpu450", "RX-450", 450, 210)], instrument=FPS,
    reactions={"psu.status=TIGHT": "It runs, but {psu.draw} W is close to the 650 W limit. Under a long game it could shut off."},
    steps=[
        say("intro", "Your PSU is 650 W and you want at least 140 FPS. The CPU and the rest use 175 W."),
        predict("guess", "Which card should you buy?", ["RX-160: 160 W, 90 FPS", "RX-320: 320 W, 160 FPS", "RX-450: 450 W, 210 FPS"], 1,
                "The RX-160 is too slow. The RX-450 would push the PSU to about 96%. The RX-320 hits the goal at about 76%."),
        do("fit", "GPU", "Fit the card you chose in the top slot. Its cables are waiting for it.", {"placed": "gpu"}, F_GPU, "PCIE1"),
    ],
    goal={"label": "140 FPS with headroom", "all": [BOOTS, fact("pc.fps", min=140), is_("psu.status", "GOOD")]},
    goalSay="Try the cards until you hit 140 FPS with the PSU load in the green.",
    hints=["Watch two things: the FPS number and how hard the power supply is working.", "Leave the power supply some breathing room. When you shop for real, check the card's recommended power supply too."],
    solution=[{"next": 1}, {"answer": 1}, place("gpu320", "PCIE1")])

# ---------------------------------------------------------------- write labs
PACK_VERSION = 1
for d in LABS:
    folder = os.path.join(ROOT, f"hardware-{d['project']}", str(PACK_VERSION), "labs")
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, f"{d['order']:02d}.json"), "w", encoding="utf-8") as f:
        json.dump(d, f, indent=1, ensure_ascii=False)
for prev, cur in zip(LABS, LABS[1:]):
    assert prev["activity"] != cur["activity"], f"labs {prev['order']} and {cur['order']} share an activity"
print(f"wrote {len(LABS)} hardware labs")

# ---------------------------------------------------------------- catalog
PROJECTS = [("p1", "The brain and memory", "Meet the parts, seat the CPU, keep it cool and fit memory in pairs."),
            ("p2", "Power and first boot", "Wire the power supply, press the button and read the debug lights."),
            ("p3", "The graphics card", "Fit, power and connect a GPU, size the PSU and benchmark it."),
            ("p4", "Build your own PC", "Build a whole PC yourself, find a mystery fault and pick an upgrade.")]
core = os.path.join(ROOT, "core", "1")
catalog_path = os.path.join(core, "catalog.json")
catalog = json.load(open(catalog_path, encoding="utf-8"))
catalog["fields"] = [f for f in catalog["fields"] if f["id"] != "hardware"] + [
    {"id": "hardware", "title": "PC Hardware", "blurb": "Build a real PC part by part: CPU, memory, power and a graphics card.", "active": True,
     "cover": "covers/hardware.png",
     "projects": [{"id": pid, "title": title, "blurb": blurb, "pack": f"hardware-{pid}",
                   "labs": [{"id": d["id"], "order": d["order"], "title": d["title"], "activity": d["activity"], "file": f"labs/{d['order']:02d}.json"}
                            for d in LABS if d["project"] == pid]} for pid, title, blurb in PROJECTS]}]
json.dump(catalog, open(catalog_path, "w", encoding="utf-8"), indent=1, ensure_ascii=False)

# ---------------------------------------------------------------- part texts and reactions
PARTS = {
    "breadboard": ("Motherboard",
        "The main board. Every part plugs into it, and it carries power and data between them.",
        "The motherboard is a large printed circuit board with copper tracks connecting a socket for the CPU, slots for memory and expansion cards, a slot for an M.2 drive, and headers for power, fans and the case's buttons. It also holds the firmware that runs the power-on checks, called POST, before the operating system starts. This board has four debug lights, CPU, DRAM, VGA and BOOT: if it gets stuck, the light for the check that failed stays on."),
    "cpu": ("CPU",
        "The processor: the computer's brain. It runs every instruction.",
        "The central processing unit carries out the instructions of every program, billions of times a second. Under its metal lid is a silicon chip with billions of transistors. Underneath are hundreds of tiny contacts that must line up with the socket exactly, which is why there is a gold triangle in one corner: it goes over the matching mark on the socket. A CPU turns almost all of the power it uses into heat, so it always needs a cooler."),
    "paste": ("Thermal paste",
        "Fills the tiny air gaps between the CPU and the cooler so heat can flow.",
        "Two metal surfaces that look flat still have tiny gaps between them, and trapped air is bad at moving heat. Thermal paste fills those gaps so heat can flow from the CPU into the cooler. Some coolers come with paste already on, so check the instructions before adding more."),
    "cooler": ("CPU cooler",
        "Carries heat away from the CPU and blows it into the air.",
        "The CPU gets hot fast. The cooler's metal base soaks up that heat, its thin fins spread it out, and the fan blows it away. The fan plugs into CPU_FAN so the motherboard can check it's spinning. Without a cooler, a CPU slows itself down or switches off to protect itself."),
    "ram": ("RAM stick",
        "Fast short-term memory. It holds what the CPU is working on and forgets when the power goes off.",
        "Random-access memory holds the programs and data the CPU is using right now, because reading from it is far faster than reading from a drive. Its contents vanish when the power goes off. The CPU talks to memory over two channels, A and B. One stick in each channel lets it use both at once, which is called dual channel. The board's manual says which slots to fill first, usually A2 and B2, because they are wired for the best signal."),
    "gpu": ("Graphics card",
        "The GPU: thousands of small cores that draw every frame on screen at once.",
        "A graphics card has thousands of small cores working at the same time, perfect for drawing every frame of a game. On this board the top slot has 16 lanes, the fast lanes to the CPU, and the lower one only has 4, even though they look the same. Powerful cards need their own power cable, and the screen plugs into the card."),
    "ssd": ("M.2 SSD",
        "Long-term storage. It keeps the operating system and your files when the power is off.",
        "A solid-state drive stores data on flash memory chips, with no moving parts. The M.2 type is a small card that plugs straight into a slot on the motherboard and is held down by one screw, so it needs no cables. The PC needs a drive with an operating system on it to start: without one, it passes its checks and then stops with a message saying no boot drive was found."),
    "psu": ("Power supply",
        "Turns mains power into the steady low voltages the parts need.",
        "The power supply turns electricity from the wall into the steady, low voltages the parts need. Its watts tell you the most it can give. The PC only takes what it needs, but parts can briefly spike, so pick one with room to spare. Only use the cables that came with your power supply."),
    "cable": ("Cable",
        "Carries power or signal between two connectors. Each kind only fits its own plug.",
        "The wide 24-pin cable powers the motherboard, and the 8-pin cable powers the CPU. Some cables look alike but are wired differently, so read the labels. A plug that's the right one slides in easily, so never force it. Always switch off and unplug the PC before touching the cables inside."),
    "monitor": ("Monitor",
        "Shows the picture. It only gets one if its cable goes to the right port.",
        "The monitor shows whatever arrives through its display cable. If nothing arrives it says No signal, which can mean the PC is off, it failed its checks before the graphics started, or the cable is plugged into the wrong port. Before the operating system loads, the screen also shows messages from the motherboard, such as a missing boot drive or a fan error."),
    "power": ("Power button",
        "A switch on the front of the case. It tells the board to start.",
        "The power button does not carry the PC's power itself. It is a small switch whose thin cable plugs into the F_PANEL header on the motherboard. Pressing it briefly joins two pins, which tells the board to start the power supply and begin its checks. If the front-panel cable is not plugged in, pressing the button does nothing at all."),
}
REACTIONS = {
    "pc.status=NO_CPU_POWER": "The CPU light is on: the CPU has no power. The 8-pin CPU cable goes in the top-left corner.",
    "pc.status=NO_CPU": "The CPU light is on. There is no CPU seated in the socket.",
    "cpu.status=ROTATED": "The gold triangles don't line up, so the contacts can't meet. Take it out, tap it to turn it, and try again.",
    "pc.status=NO_RAM": "The DRAM light is on: no memory found. The CPU needs RAM to work with.",
    "pc.status=OVERHEAT": "It hit {cpu.temp} °C and switched off to protect the CPU. It needs a cooler.",
    "pc.status=FAN_ERROR": "CPU fan error! The cooler's fan cable is not plugged into the CPU_FAN header.",
    "pc.status=NO_DISPLAY": "The PC is running but the screen gets no picture. Check where the screen cable goes, and that the graphics card has power.",
    "gpu.status=NO_POWER": "The graphics card has no power cable. The slot alone cannot feed it.",
    "gpu.status=SLOW": "The card is in the lower slot, which only has 4 lanes. The top slot has 16.",
    "pc.status=SHUTDOWN": "It switched off under load. The parts draw {psu.draw} W, more than this {psu.watts} W supply can give.",
    "pc.status=NO_BOOT": "It started, but found nothing to boot from. It needs a drive with an operating system.",
    "pc.status=BOOTS": "It boots! Desktop ready.",
    "psu.status=OVERSIZED": "That works, but it's much bigger than this PC needs. The 650 W one would do the job.",
    "psu.status=TIGHT": "It runs, but the supply is close to its limit. A little more headroom is safer.",
    "ram.status=SINGLE": "Both sticks are in one channel, so memory only has one path. Put one in A2 and one in B2.",
    "ram.status=DUAL_OK": "That is dual channel, but the manual says A2 and B2 first. They are wired for the best signal.",
}
fields = os.path.join(core, "fields", "hardware")
os.makedirs(fields, exist_ok=True)
json.dump({k: {"name": n, "short": s, "long": l, "cutaway": ""} for k, (n, s, l) in PARTS.items()},
          open(os.path.join(fields, "parts.json"), "w", encoding="utf-8"), indent=1, ensure_ascii=False)
json.dump(REACTIONS, open(os.path.join(fields, "reactions.json"), "w", encoding="utf-8"), indent=1, ensure_ascii=False)
print(f"wrote hardware catalog entry, {len(PARTS)} part texts and {len(REACTIONS)} reactions")
