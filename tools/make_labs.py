#!/usr/bin/env python3
"""Writes the Electronics lab files. Edit the lab definitions here, then run:  python3 tools/make_labs.py
Each lab carries a "solution" block; the test suite replays it to prove the lab can be completed."""
import json, os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "firebase", "public", "packs")
OVERVIEW = {"x": -42, "y": -4, "w": 128, "h": 64}
METER_OVERVIEW = {"x": -42, "y": -44, "w": 206, "h": 146}
BOARD = {"type": "breadboard-half"}
AMMETER = {"type": "ammeter", "fact": "led1.mA", "label": "Estimated LED current"}
MULTI = {"type": "multimeter", "fact": "meter.text", "label": "Multimeter"}

BATTERY = {"id": "battery", "type": "battery"}
CONN = {"id": "conn", "type": "connector", "on": True, "red": "T+:2", "black": "B-:2"}
CONN_OFF = {"id": "conn", "type": "connector", "red": "T+:2", "black": "B-:2"}
FEED = {"id": "feed", "type": "jumper", "color": "yellow", "a": "T+:8", "b": "A:7"}
R1 = {"id": "r1", "type": "resistor", "ohms": 470, "at": "D:7"}
LED1 = {"id": "led1", "type": "led", "color": "red", "at": "C:12"}
RET = {"id": "ret", "type": "jumper", "color": "black", "a": "B:13", "b": "B-:14"}
NEW_LED = {"after": "led1.burned", "button": "Fit a new LED", "replace": "led1"}

def res(ohms, id=None): return {"id": id or f"r{ohms}", "type": "resistor", "ohms": ohms}
def jumper(id, color): return {"id": id, "type": "jumper", "color": color}
def fact(name, **kw): return dict(fact=name, **kw)
def good(id="led1"): return fact(f"{id}.status", **{"is": "GOOD"})
def do(id, label, say, done, focus=None, point=None, hints=None):
    s = {"id": id, "kind": "do", "label": label, "say": say, "doneWhen": done}
    if focus: s["focus"] = dict(zip("xywh", focus))
    if point: s["pointAt"] = point
    if hints: s["hints"] = hints
    return s
def say(id, text, **kw): return dict(id=id, kind="say", label="", say=text, **kw)
def predict(id, ask, options, answer, why, hints=None):
    s = {"id": id, "kind": "predict", "label": "Guess", "ask": ask, "options": options, "answer": answer, "why": why}
    if hints: s["hints"] = hints
    return s
def pin(part, p, socket): return {"pin": [part, p, socket]}
def place(part, at): return {"place": part, "at": at}

LABS = []
def lab(project, order, title, activity, learned, **kw):
    d = {"id": f"electronics/{project}/{order:02d}", "field": "electronics", "project": project, "order": order,
         "title": title, "activity": activity, "learned": learned, "workspace": BOARD, "overview": OVERVIEW}
    d.update(kw); LABS.append(d)

# ---------------------------------------------------------------- Project 1: Light an LED
lab("p1", 1, "Power the board", "build", "Electricity only flows around a complete loop, out of the battery's + and back into its −. The long rows along the edges, called rails, spread that power along the board.",
    preplaced=[BATTERY], tray=[{"id": "conn", "type": "connector"}],
    steps=[
        do("snap", "Connect the battery", "Start here: drag the battery clip from Parts onto the two bumps at the top of the battery. The clip only fits one way.", fact("conn.at.cap", **{"is": "BAT"}), (-40, -3, 34, 20), "BAT"),
        do("red", "Red lead", "Now plug the red wire into the top row of holes, next to the red line. That whole row is now connected to +.", fact("conn.at.red", **{"is": "T+"}), (-40, -3, 62, 20), "T+:2"),
        do("black", "Black lead", "Last one: the black wire goes in the bottom row, next to the blue line. That row is connected to −.", fact("conn.at.black", **{"is": "B-"}), (-40, 36, 62, 22), "B-:2"),
    ],
    goal={"label": "Rails powered", "all": [fact("conn.at.cap", **{"is": "BAT"}), fact("conn.at.red", **{"is": "T+"}), fact("conn.at.black", **{"is": "B-"})]},
    hints=["The clip only fits one way round: one bump is round and the other has six sides.", "Red goes beside the red line at the top. Black goes beside the blue line at the bottom."],
    solution=[pin("conn", "cap", "BAT"), pin("conn", "red", "T+:2"), pin("conn", "black", "B-:2")])

lab("p1", 2, "How the holes connect", "identify", "Inside the board, each little column of five holes is joined together by one hidden metal strip. The centre gap separates the top and bottom groups, so power cannot cross it by itself.",
    preplaced=[BATTERY, CONN], tray=[jumper("j1", "yellow")], showNetsOnDone=False,
    steps=[
        do("jumper", "Connect the yellow jumper", "Connect the yellow jumper from the top rail to A7. The red battery lead already powers the rail. Letters and numbers name each hole, like squares on a map.", {"joined": ["T+:2", "A:7"]}, (4, 0, 30, 28), "A:7", hints=["Start at the yellow jumper in Parts, then use the glowing A7 ring."]),
        predict("guess", "Which of these holes is now connected to +?", ["B7", "A8", "F7", "None of them"], 0,
                "B7 is in the same column of five as A7, so it shares the same metal strip.", hints=["Picture a narrow metal strip running behind A7 through E7."]),
        {"id": "test", "kind": "probe", "label": "Test", "say": "Now test your guess. B7, C7 and D7 share the same hidden strip as A7, so they are all connected to +. Check those three, then try G7 below the middle gap.",
         "need": {"live": 3, "dead": 1}, "filter": "7", "checks": ["B7", "C7", "D7", "G7"], "hints": ["Check B7, C7 and D7 above the centre gap first.", "Then try G7 below the gap: it is not on the same strip."], "focus": {"x": 6, "y": 9, "w": 26, "h": 38}},
    ],
    goal={"label": "Column 7 tested"},
    hints=[],
    solution=[pin("j1", "a", "T+:8"), pin("j1", "b", "A:7"), {"answer": 0}, {"tap": "B:7"}, {"tap": "C:7"}, {"tap": "D:7"}, {"tap": "G:7"}])

lab("p1", 3, "Which way round", "build", "An LED only lights up one way round: the longer leg goes towards +.",
    preplaced=[BATTERY, CONN, FEED, R1, RET], tray=[{"id": "led1", "type": "led", "color": "red"}], instrument=AMMETER,
    steps=[
        predict("guess", "An LED has a long leg and a short leg. Which one goes toward +?", ["The long leg", "The short leg", "It does not matter"], 0,
                "The long leg goes towards +. If an LED is in the wrong way round, it just stays dark."),
        do("led", "LED", "Put the LED in holes C12 and C13. Tap it first if you need to turn it round.", good(), (22, 9, 22, 20), "C:12"),
        say("measure", "It's glowing! That means electricity is flowing all the way round the loop. The number at the top shows how much is flowing, in milliamps (mA)."),
    ],
    goal={"label": "LED lit", "all": [good()]},
    whatIf="Flip it and see what happens.",
    hints=["The long leg belongs in column 12, where the resistor ends.", "If it is dark, lift it out, tap it to turn it round, and put it back."],
    solution=[{"answer": 0}, place("led1", "C:12"), {"next": 1}])

lab("p1", 4, "Choose the right resistor", "choose", "Too little resistance lets too much current through and destroys parts.",
    preplaced=[BATTERY, CONN, FEED, LED1, RET], tray=[res(100), res(470), res(2200), res(10000)], instrument=AMMETER,
    steps=[
        predict("guess", "A resistor holds back the flow of electricity. Which one lets just enough through to light the LED safely, between 10 and 20 mA?", ["100 Ω", "470 Ω", "2.2 kΩ", "10 kΩ"], 1,
                "470 Ω gives about 15 mA: nice and bright, and safe. 100 Ω lets far too much through and burns the LED out. The bigger ones are safe but make it dimmer."),
        do("place", "Resistor", "Now put a resistor across the gap, from column 7 to column 12.", {"placed": "resistor"}, (10, 9, 36, 20), "D:7"),
    ],
    goal={"label": "10–20 mA", "all": [good()]},
    recover=[NEW_LED],
    whatIf="You found the safe one. Now try the 100 Ω and watch the meter.",
    hints=["The more ohms, the less electricity gets through.", "Quick maths: (9 V − 2 V) ÷ ohms gives the current. You want it between 10 and 20 mA."],
    solution=[{"answer": 1}, place("r470", "D:7")])

lab("p1", 5, "Add a switch", "build", "A switch is a gap you can close. Open the loop anywhere and the current stops everywhere.",
    preplaced=[BATTERY, CONN, R1, LED1, RET], tray=[{"id": "sw", "type": "switch"}, jumper("j1", "yellow")], instrument=AMMETER,
    steps=[
        do("switch", "Switch", "Push the switch into C5, C6 and C7.", {"placed": "sw", "at": ["C:5", "C:6", "C:7"]}, (4, 9, 30, 20), "C:5"),
        do("feed", "Feed", "Give the switch power: connect a jumper from the top rail to A6. That's the column with the switch's middle leg.", {"joined": ["T+:2", "A:6"]}, (4, 0, 30, 28), "A:6"),
        do("slide", "Slide", "Slide the switch and watch the LED.", good(), (4, 9, 44, 20)),
    ],
    goal={"label": "On, off, on", "seq": [good(), fact("led1.status", **{"is": "OFF"}), good()]},
    goalSay="Slide it off and on again.",
    hints=["The switch's middle leg is the one that's always connected.", "The jumper must end in column 6."],
    solution=[place("sw", "C:5"), pin("j1", "a", "T+:6"), pin("j1", "b", "A:6"), {"toggle": "sw"}, {"toggle": "sw"}, {"toggle": "sw"}])

lab("p1", 6, "Build it yourself", "free", "You can build a working circuit from an empty board.",
    preplaced=[BATTERY],
    tray=[{"id": "conn", "type": "connector"}, {"id": "sw", "type": "switch"}, jumper("j1", "yellow"), jumper("j2", "black"),
          res(100), res(470), res(2200), res(10000), {"id": "led1", "type": "led", "color": "red"}],
    instrument=AMMETER, card={"type": "diagram", "symbols": ["battery", "switch", "resistor", "led"]},
    steps=[say("intro", "No steps this time. Build the circuit on the card. Tap me if you get stuck.")],
    goal={"label": "Lit through the switch", "seq": [good(), {"all": [fact("led1.status", **{"is": "OFF"}), fact("sw.placed", **{"is": True})]}, good()]},
    goalSay="Build the loop on the card, then switch it off and on.",
    recover=[NEW_LED],
    hints=["Start with power: connector on the battery, red lead to the top rail, black lead to the bottom rail.",
           "Feed a column from the top rail. The switch's middle pin goes in that column.",
           "After the switch come the resistor and the LED, one after the other. Long leg toward +.",
           "Finish the loop: a jumper from the LED's short leg back to the bottom rail."],
    solution=[{"next": 1}, pin("conn", "cap", "BAT"), pin("conn", "red", "T+:2"), pin("conn", "black", "B-:2"), place("sw", "C:5"),
              pin("j1", "a", "T+:6"), pin("j1", "b", "A:6"), place("r470", "D:7"), place("led1", "C:12"),
              pin("j2", "a", "B:13"), pin("j2", "b", "B-:14"), {"toggle": "sw"}, {"toggle": "sw"}, {"toggle": "sw"}])

# ---------------------------------------------------------------- Project 2: Read and control
lab("p2", 7, "Read the colour bands", "identify", "Resistor bands read as two digits and a number of zeros.",
    preplaced=[BATTERY, CONN, FEED, LED1, RET],
    tray=[res(1000, "r1k"), res(100), res(10000, "r10k"), res(470), res(4700, "r4k7"), res(220)],
    hideValues=True, instrument=AMMETER, card={"type": "colorcode"},
    steps=[
        say("intro", "Resistors are too small to print numbers on, so they wear coloured stripes instead. The first two stripes are digits, and the third tells you how many zeros to add."),
        {"id": "find", "kind": "pick", "label": "Find", "say": "Find the resistors.", "rounds": [
            {"say": "Find the 470 Ω resistor. Yellow is 4, violet is 7, brown adds one zero.", "correct": ["r470"]},
            {"say": "Now find the 10 kΩ. That is 1, 0 and three zeros.", "correct": ["r10k"]},
            {"say": "Last one: the 220 Ω.", "correct": ["r220"]}]},
        do("fit", "Fit", "Now fit the one that lights the LED safely.", {"placed": "resistor"}, (10, 9, 36, 20), "D:7"),
    ],
    goal={"label": "10–20 mA", "all": [good()]},
    recover=[NEW_LED],
    hints=["Black 0, brown 1, red 2, orange 3, yellow 4, green 5, blue 6, violet 7, grey 8, white 9.", "You already know which value is safe for this LED."],
    solution=[{"next": 1}, {"pick": "r470"}, {"pick": "r10k"}, {"pick": "r220"}, place("r470", "D:7")])

lab("p2", 8, "Push button", "build", "A push button closes the loop only while you hold it.",
    preplaced=[BATTERY, CONN, R1, LED1, RET], tray=[{"id": "btn", "type": "button"}, jumper("j1", "yellow")], instrument=AMMETER,
    steps=[
        do("button", "Button", "The button sits across the gap in the middle of the board. Put it in columns 5 and 7.", {"placed": "btn", "at": ["E:5", "F:5", "E:7", "F:7"]}, (4, 14, 30, 24), "E:5"),
        do("feed", "Feed", "Connect a jumper from the top rail to column 5, so the button gets power.", {"joined": ["T+:2", "A:5"]}, (4, 0, 30, 28), "A:5"),
        do("hold", "Hold", "Now hold the button down.", good(), (4, 9, 44, 30)),
    ],
    goal={"label": "Press twice", "seq": [good(), fact("led1.status", **{"is": "OFF"}), good(), fact("led1.status", **{"is": "OFF"})]},
    goalSay="Let go, then press it once more.",
    hints=["The button's four legs need two columns on each side of the groove.", "Power has to reach the button's left side, column 5."],
    solution=[place("btn", "E:5"), pin("j1", "a", "T+:5"), pin("j1", "b", "A:5"), {"press": "btn", "down": 1}, {"press": "btn", "down": 0},
              {"press": "btn", "down": 1}, {"press": "btn", "down": 0}])

lab("p2", 9, "Dimmer", "tune", "A potentiometer is a resistor you can change, and a fixed resistor still protects the LED.",
    preplaced=[BATTERY, CONN, FEED, {"id": "r1", "type": "resistor", "ohms": 470, "at": "D:10"}, {"id": "led1", "type": "led", "color": "red", "at": "C:15"},
               {"id": "ret", "type": "jumper", "color": "black", "a": "B:16", "b": "B-:16"}],
    tray=[{"id": "pot", "type": "pot", "ohms": 5000, "p": 0}, jumper("j1", "green")], instrument=AMMETER,
    steps=[
        do("pot", "Dial", "The dial goes in C7, C8 and C9.", {"placed": "pot", "at": ["C:7", "C:8", "C:9"]}, (8, 9, 30, 20), "C:7"),
        do("link", "Link", "Connect the dial's middle leg to the resistor with a jumper from E8 to E10.", {"joined": ["E:8", "E:10"]}, (8, 9, 30, 20), "E:8"),
        predict("guess", "Turning the dial up adds resistance. What happens to the LED?", ["It gets brighter", "It gets dimmer", "Nothing"], 1,
                "More resistance means less current, so less light."),
        do("tune", "Tune", "Turn the dial until the meter reads 5 mA.", {"hold": fact("led1.mA", min=4.5, max=5.5), "ms": 1000}, (8, 9, 44, 20)),
    ],
    goal={"label": "5 mA", "all": [fact("led1.mA", min=4.5, max=5.5)]},
    reactions={"led1.status=DIM": "", "led1.status=GOOD": ""}, recover=[NEW_LED],
    whatIf="The 470 Ω is the LED's bodyguard. Swap it for a plain wire and turn the dial right down.",
    hints=["Turn slowly and watch the meter.", "5 mA is a little under a quarter of the way round."],
    solution=[place("pot", "C:7"), pin("j1", "a", "E:8"), pin("j1", "b", "E:10"), {"answer": 1}, {"turn": "pot", "to": 0.186}, {"wait": 1200}])

lab("p2", 10, "Two LEDs in a row", "predict", "Parts in one line share the battery's voltage, and the same current flows through all of them.",
    preplaced=[BATTERY, CONN, FEED, R1, LED1, RET], tray=[{"id": "led2", "type": "led", "color": "red"}], instrument=AMMETER,
    steps=[
        predict("guess", "Add a second LED in the same loop. What happens?", ["Both are as bright as before", "Both are dimmer", "The second one stays dark"], 1,
                "Each LED uses 2 V, so less voltage is left to push current through both."),
        do("move", "Move", "Make room: lift the black jumper out of B13 and put that end in A14.", fact("ret.at.a", **{"is": "U14"}), (26, 9, 20, 20), "A:14"),
        do("led", "LED", "Put the new LED in D13 and D14, right after the first.", {"placed": "led2", "at": ["D:13", "D:14"]}, (26, 9, 20, 20), "D:13"),
    ],
    goal={"label": "Both lit", "all": [good("led1"), good("led2")]},
    reactions={"led2.status=GOOD": "Each LED uses 2 V, so less is left to push current: (9 V − 2 V − 2 V) ÷ 470 Ω = 10.6 mA.", "led1.status=GOOD": ""},
    hints=["The current must leave the first LED's short leg and enter the second LED's long leg.", "Both LEDs face the same way: long leg toward +."],
    solution=[{"answer": 1}, pin("ret", "a", "A:14"), place("led2", "D:13")])

lab("p2", 11, "Two LEDs side by side", "build", "Side-by-side paths each get the full voltage, and their currents add up.",
    preplaced=[BATTERY, CONN, FEED, R1, LED1, RET],
    tray=[jumper("j1", "yellow"), {"id": "r2", "type": "resistor", "ohms": 470}, {"id": "led2", "type": "led", "color": "red"}, jumper("j2", "black")],
    instrument={"type": "ammeter", "fact": "battery.mA", "label": "Estimated battery current"},
    steps=[
        say("intro", "This time give the second LED its own path, with its own resistor."),
        do("cross", "Cross", "The gap splits the board in two. Use a jumper from E7 to F7 to carry power across it.", {"joined": ["A:7", "F:7"]}, (8, 9, 26, 38), "F:7"),
        do("branch", "Branch", "Build the same thing again below: a resistor from H7 to H12, then the LED in G12 and G13.",
           {"all": [{"placed": "r2", "at": ["H:7", "H:12"]}, {"placed": "led2", "at": ["G:12", "G:13"]}]}, (10, 26, 36, 22), "H:7"),
        do("return", "Return", "Finish the loop: a jumper from J13 to the bottom rail.", {"joined": ["J:13", "B-:2"]}, (20, 28, 30, 28), "J:13"),
    ],
    goal={"label": "Both at full brightness", "all": [good("led1"), good("led2"), fact("battery.mA", min=29)]},
    reactions={"led2.status=GOOD": "Both are at full brightness, and the battery now supplies both currents added together.", "led1.status=GOOD": ""},
    whatIf="Move the second LED so both share one resistor, and watch them dim.",
    hints=["The lower half is not connected to the upper half until you bridge the groove.", "The second path needs its own way back to the bottom rail."],
    solution=[{"next": 1}, pin("j1", "a", "E:7"), pin("j1", "b", "F:7"), place("r2", "H:7"), place("led2", "G:12"), pin("j2", "a", "J:13"), pin("j2", "b", "B-:15")])

# ---------------------------------------------------------------- Project 3: Measure and fix
METER = {"id": "meter", "type": "meter", "mode": "OFF"}
NEW_FUSE = {"after": "fuse.blown", "button": "Fit a new fuse", "replace": "meter"}

lab("p3", 12, "Measure voltage", "measure", "The voltages around a loop add up to the battery's voltage.",
    preplaced=[BATTERY, CONN, FEED, R1, LED1, RET, METER], tray=[], instrument=MULTI, overview=METER_OVERVIEW,
    steps=[
        do("dial", "Dial", "Turn the meter's dial to V, for volts. Volts tell you how hard the battery is pushing.", fact("meter.mode", **{"is": "V"})),
        do("battery", "Battery", "Touch the red probe to the top rail (+) and the black probe to the bottom rail (−). That measures the whole battery.",
           fact("meter.value", min=8.95, max=9.05), (0, -2, 84, 58), "T+:3"),
        do("resistor", "Resistor", "Now across the resistor: red probe in column 7, black probe in column 12.", fact("meter.value", min=6.95, max=7.05), (10, 9, 36, 20), "A:7"),
        predict("guess", "The battery gives 9 V and the resistor uses 7 V. What is across the LED?", ["9 V", "7 V", "2 V", "0 V"], 2,
                "The voltages around a loop add up to the battery's: 7 V + 2 V = 9 V."),
        do("led", "LED", "Check it: red probe in column 12, black probe in column 13.", fact("meter.value", min=1.95, max=2.05), (22, 9, 22, 20), "A:12"),
    ],
    goal={"label": "Three readings"},
    hints=["The red probe goes on the side nearer +.", "Any hole in the same column touches the same strip."],
    solution=[{"turn": "meter", "to": 1}, pin("meter", "red", "T+:3"), pin("meter", "black", "B-:3"), pin("meter", "red", "A:7"), pin("meter", "black", "A:12"),
              {"answer": 2}, pin("meter", "red", "E:12"), pin("meter", "black", "E:13")])

lab("p3", 13, "Measure current", "measure", "To measure current, you open the loop and let the electricity flow through the meter itself.",
    preplaced=[BATTERY, CONN_OFF, FEED, R1, LED1, RET, {"id": "meter", "type": "meter", "mode": "V"}], tray=[], instrument=MULTI, overview=METER_OVERVIEW,
    steps=[
        say("intro", "To measure how much electricity flows, it has to flow through the meter. So we'll open a gap in the loop and let the meter fill it. The battery is unclipped while you set up, to keep things safe."),
        do("dial", "Dial", "Turn the dial to mA, for milliamps. That measures how much electricity is flowing.", fact("meter.mode", **{"is": "mA"})),
        do("open", "Open", "Pull out the yellow jumper. Now there's a gap in the loop.", {"removed": "feed"}, (4, 0, 30, 28)),
        do("bridge", "Bridge", "Fill the gap with the meter: red probe on the top rail, black probe in column 7, right where the jumper was.",
           {"all": [fact("conn.at.cap", **{"is": ""}), fact("meter.at.red", **{"is": "T+"}), fact("meter.at.black", **{"is": "U7"})]}, (4, 0, 30, 28), "A:7"),
        do("measure", "Measure", "Clip the battery back on and read the meter.",
           {"all": [fact("meter.mode", **{"is": "mA"}), fact("meter.value", min=14.7, max=15.1)]}, point="BAT"),
    ],
    goal={"label": "14.9 mA"}, recover=[NEW_FUSE],
    hints=["The current has to flow in through one probe and out through the other.", "Put the probes exactly where the jumper's two ends were."],
    solution=[{"next": 1}, {"turn": "meter", "to": 2}, {"remove": "feed"}, pin("meter", "red", "T+:3"), pin("meter", "black", "A:7"), pin("conn", "cap", "BAT")])

BEEP = ["Beep", "No beep"]
lab("p3", 14, "Check the connections", "measure", "A continuity test shows whether two points are joined, with the power off.",
    preplaced=[BATTERY, CONN_OFF, FEED, R1, LED1, RET, METER], tray=[], instrument=MULTI, overview=METER_OVERVIEW,
    steps=[
        do("dial", "Dial", "Turn the dial to the beep setting, called continuity. The meter beeps when two points are connected.", fact("meter.mode", **{"is": "CONT"})),
        say("intro", "The battery is unclipped, because the beep test only works with the power off. Beep means the two points are connected. OL on the screen means they aren't."),
        predict("g1", "Probes on the top rail and on A7. Beep or no beep?", BEEP, 0, "The yellow jumper joins the rail to column 7."),
        do("c1", "Check 1", "Try it: one probe on the top rail, the other in A7.", {"probesOn": ["T+:2", "A:7"]}, (4, 0, 30, 28), "A:7"),
        predict("g2", "Now A7 and E7, the two ends of one column. Beep or no beep?", BEEP, 0, "Both holes sit on the same metal strip."),
        do("c2", "Check 2", "Try it: probes in A7 and E7.", {"probesOn": ["A:7", "E:7"]}, (8, 9, 26, 20), "E:7"),
        predict("g3", "Last one: E7 and F7, either side of the groove.", BEEP, 1, "The groove separates the two halves, so they are not joined."),
        do("c3", "Check 3", "Try it: probes in E7 and F7.", {"probesOn": ["E:7", "F:7"]}, (8, 14, 26, 24), "F:7"),
    ],
    goal={"label": "Three checks"},
    hints=["It only beeps if a wire or a metal strip joins the two probes."],
    solution=[{"turn": "meter", "to": 3}, {"next": 1}, {"answer": 0}, pin("meter", "red", "T+:3"), pin("meter", "black", "A:7"), {"answer": 0},
              pin("meter", "red", "E:7"), {"answer": 1}, pin("meter", "black", "F:7")])

lab("p3", 15, "Find the fault", "fix", "Most faults are a part or wire one hole away from where it should be.",
    preplaced=[BATTERY, CONN, FEED, R1, LED1, {"id": "ret", "type": "jumper", "color": "black", "a": "B:14", "b": "B-:14"}, METER], tray=[],
    instrument=MULTI, overview=METER_OVERVIEW,
    steps=[say("intro", "Oh no, the LED is dark! Something on the way back to the battery isn't right. Can you spot it?")],
    goal={"label": "LED lit", "all": [good()]}, goalSay="Follow the path from + round to − and fix what is wrong.",
    hints=["Check that each part is where the current needs it.", "Is the LED's short leg connected to anything?", "Look at column 13. The black jumper has missed it by one hole."],
    solution=[{"next": 1}, pin("ret", "a", "B:13")])

lab("p3", 16, "Mystery fault", "fix", "Check a circuit before powering it, then test one thing at a time.",
    preplaced=[BATTERY, CONN_OFF, FEED, R1, LED1, RET, METER], tray=[res(470, "spare")], instrument=MULTI, overview=METER_OVERVIEW,
    variants=[
        {"name": "LED reversed", "parts": [{"id": "led1", "type": "led", "color": "red", "at": "C:12", "flip": True}]},
        {"name": "Wrong resistor", "parts": [{"id": "r1", "type": "resistor", "ohms": 10000, "at": "D:7"}]},
        {"name": "Feed on the wrong rail", "parts": [{"id": "feed", "type": "jumper", "color": "yellow", "a": "T-:8", "b": "A:7"}]},
        {"name": "Return one hole off", "parts": [{"id": "ret", "type": "jumper", "color": "black", "a": "B:14", "b": "B-:14"}]},
        {"name": "Resistor replaced by a wire", "remove": ["r1"], "parts": [{"id": "wire", "type": "jumper", "color": "white", "a": "D:7", "b": "D:12"}]},
    ],
    steps=[say("intro", "Something's wrong with this circuit. Look it over carefully before you clip the battery on.")],
    goal={"label": "LED lit safely", "all": [fact("conn.at.cap", **{"is": "BAT"}), good()]}, goalSay="Find the fault, fix it, then clip the battery on.",
    recover=[NEW_LED],
    hints=["Follow the path from + and name each part as you pass it.", "Read the resistor's bands. Check which way the LED faces.", "Check both ends of every jumper against the rails and columns."],
    solution=[{"variants": [
        [{"next": 1}, {"flip": "led1"}, pin("conn", "cap", "BAT")],
        [{"next": 1}, {"remove": "r1"}, place("spare", "D:7"), pin("conn", "cap", "BAT")],
        [{"next": 1}, pin("feed", "a", "T+:8"), pin("conn", "cap", "BAT")],
        [{"next": 1}, pin("ret", "a", "B:13"), pin("conn", "cap", "BAT")],
        [{"next": 1}, {"remove": "wire"}, place("spare", "D:7"), pin("conn", "cap", "BAT")]]}])

# ---------------------------------------------------------------- Project 4: Mix colours
SW_ON = {"id": "sw", "type": "switch", "at": "C:5", "pos": 1}
FEED6 = {"id": "feed", "type": "jumper", "color": "yellow", "a": "T+:6", "b": "A:6"}
lab("p4", 17, "Read a circuit diagram", "identify", "A diagram shows what is connected to what, not where it sits on the board.",
    preplaced=[BATTERY, CONN, FEED6, SW_ON, R1, LED1, RET], tray=[], card={"type": "diagram", "symbols": ["battery", "switch", "resistor", "led"]},
    steps=[{"id": "match", "kind": "pick", "label": "Match", "say": "Match symbols and parts.", "rounds": [
        {"say": "Which real part does this symbol stand for?", "highlight": "symbol:battery", "correct": ["battery"]},
        {"say": "And this one?", "highlight": "symbol:resistor", "correct": ["r1"]},
        {"say": "This one?", "highlight": "symbol:led", "correct": ["led1"]},
        {"say": "One more.", "highlight": "symbol:switch", "correct": ["sw"]},
        {"say": "Now the other way. Which symbol is this part?", "highlight": "led1", "correct": ["symbol:led"]},
        {"say": "And this part?", "highlight": "sw", "correct": ["symbol:switch"]}]}],
    goal={"label": "Six matches"},
    hints=["The zig-zag is the part that resists.", "The triangle with arrows gives off light."],
    solution=[{"pick": "battery"}, {"pick": "r1"}, {"pick": "led1"}, {"pick": "sw"}, {"pick": "symbol:led"}, {"pick": "symbol:switch"}])

RGB = {"id": "rgb1", "type": "rgb", "at": "C:12"}
NEW_RGB = [{"after": f"rgb1.{c}.burned", "button": "Fit a new RGB LED", "replace": "rgb1"} for c in ("red", "green", "blue")]
RGB_METER = {"type": "rgb", "fact": "rgb1", "label": "Channel currents"}
lab("p4", 18, "Light one colour", "build", "An RGB LED is three LEDs in one case with a shared leg.",
    preplaced=[BATTERY, CONN], tray=[{"id": "rgb1", "type": "rgb"}, res(470, "rr"), jumper("j1", "black"), jumper("j2", "yellow")], instrument=RGB_METER,
    steps=[
        say("intro", "This LED is three in one: red, green and blue, sharing one − leg. The longest leg is the shared one."),
        do("rgb", "LED", "Put the RGB LED in C12 to C15.", {"placed": "rgb1", "at": ["C:12", "C:13", "C:14", "C:15"]}, (22, 9, 26, 20), "C:12"),
        do("ground", "Shared leg", "Join its longest leg to −: a jumper from A13 to the bottom rail.", {"joined": ["A:13", "B-:2"]}, (22, 9, 30, 46), "A:13"),
        do("feed", "Feed", "Bring + to column 7 with a jumper from the top rail.", {"joined": ["T+:2", "A:7"]}, (4, 0, 30, 28), "A:7"),
        do("red", "Red", "Now a 470 Ω resistor from B7 to B12. That feeds the red leg.", fact("rgb1.red.status", **{"is": "GOOD"}), (10, 9, 36, 20), "B:7"),
    ],
    goal={"label": "Red lit", "all": [fact("rgb1.red.status", **{"is": "GOOD"})]}, recover=NEW_RGB,
    hints=["The longest leg is second from the left, in column 13.", "Each colour needs its own resistor, just like a single LED."],
    solution=[{"next": 1}, place("rgb1", "C:12"), pin("j1", "a", "A:13"), pin("j1", "b", "B-:14"), pin("j2", "a", "T+:8"), pin("j2", "b", "A:7"), place("rr", "B:7")])

RGB_BASE = [BATTERY, CONN, RGB, {"id": "gnd", "type": "jumper", "color": "black", "a": "A:13", "b": "B-:14"},
            {"id": "feedr", "type": "jumper", "color": "yellow", "a": "T+:8", "b": "A:7"}, {"id": "rr", "type": "resistor", "ohms": 470, "at": "B:7"}]
lab("p4", 19, "Mix two colours", "predict", "Coloured lights add together: red and green make yellow, and all three make white.",
    preplaced=RGB_BASE, tray=[res(470, "rg"), res(470, "rb"), jumper("j3", "green"), jumper("j4", "white")], instrument=RGB_METER,
    steps=[
        predict("g1", "Red light plus green light makes…?", ["Brown", "Yellow", "White"], 1, "Mixing light is not like mixing paint. Red and green light together look yellow."),
        do("green", "Green", "Feed the green leg: a jumper from the top rail to A9, then a 470 Ω from D9 to D14.", fact("rgb1.green.status", **{"is": "GOOD"}), (14, 0, 34, 28), "D:9"),
        predict("g2", "Now add blue. All three together make…?", ["Black", "Purple", "White"], 2, "Red, green and blue light together look white."),
        do("blue", "Blue", "Feed the blue leg: a jumper from the top rail to A10, then a 470 Ω from E10 to E15.", fact("rgb1.blue.status", **{"is": "GOOD"}), (14, 0, 34, 28), "E:10"),
    ],
    goal={"label": "White light", "all": [fact(f"rgb1.{c}.status", **{"is": "GOOD"}) for c in ("red", "green", "blue")]},
    reactions={"*.status=GOOD": ""}, recover=NEW_RGB,
    hints=["Green is the third leg, in column 14.", "Blue is the last leg, in column 15."],
    solution=[{"answer": 1}, pin("j3", "a", "T+:9"), pin("j3", "b", "A:9"), place("rg", "D:9"), {"answer": 2}, pin("j4", "a", "T+:10"), pin("j4", "b", "A:10"), place("rb", "E:10")])

def pot_for(brightness, volts):
    ma = 20 * brightness ** (1 / 0.6)
    return round(((volts / (ma / 1000)) - 470) / 5000, 4)
TARGETS = [("orange", 0.80, 0.35, 0.18), ("purple", 0.60, 0.18, 0.60), ("sky blue", 0.25, 0.50, 0.72)]
def tune(name, r, g, b):
    band = lambda ch, t: fact(f"rgb1.{ch}.brightness", min=round(t - 0.12, 2), max=round(t + 0.12, 2))
    return {"id": "match-" + name.replace(" ", "-"), "kind": "do", "label": name.capitalize(), "chip": f"{r},{g},{b}",
            "say": f"Turn the three dials until the LED matches the {name} chip.",
            "doneWhen": {"hold": {"all": [band("red", r), band("green", g), band("blue", b)]}, "ms": 1000}}
lab("p4", 20, "Match the colour", "tune", "Any colour can be mixed by setting how much current each of the three LEDs gets.",
    preplaced=[BATTERY, CONN, {"id": "rgb1", "type": "rgb", "at": "C:20"}, {"id": "gnd", "type": "jumper", "color": "black", "a": "E:21", "b": "B-:20"},
               {"id": "fr", "type": "jumper", "color": "red", "a": "T+:3", "b": "A:2"}, {"id": "potr", "type": "pot", "at": "C:2", "p": 0.5},
               {"id": "rr", "type": "resistor", "ohms": 470, "at": "B:3"}, {"id": "wr", "type": "jumper", "color": "red", "a": "A:8", "b": "A:20"},
               {"id": "fg", "type": "jumper", "color": "green", "a": "T+:4", "b": "F:2"}, {"id": "potg", "type": "pot", "at": "H:2", "p": 0.5},
               {"id": "rg", "type": "resistor", "ohms": 470, "at": "G:3"}, {"id": "wg", "type": "jumper", "color": "green", "a": "J:8", "b": "E:22"},
               {"id": "fb", "type": "jumper", "color": "white", "a": "T+:10", "b": "A:10"}, {"id": "potb", "type": "pot", "at": "C:10", "p": 0.5},
               {"id": "rb", "type": "resistor", "ohms": 470, "at": "B:11"}, {"id": "wb", "type": "jumper", "color": "white", "a": "A:16", "b": "A:23"}],
    tray=[], instrument=RGB_METER,
    steps=[say("intro", "Each dial sets how much current one colour gets. Left dial red, lower dial green, right dial blue.")] + [tune(*t) for t in TARGETS],
    goal={"label": "Three colours matched"}, reactions={"*.status=GOOD": "", "*.status=DIM": "", "*.status=FAINT": ""},
    hints=["Turning a dial up adds resistance, so that colour gets dimmer.", "Get the brightest colour right first, then bring the others down."],
    solution=[{"next": 1}] + sum(([{"turn": "potr", "to": pot_for(r, 7)}, {"turn": "potg", "to": pot_for(g, 6)}, {"turn": "potb", "to": pot_for(b, 6)}, {"wait": 1200}]
                                  for _, r, g, b in TARGETS), []))

# ---------------------------------------------------------------- write
PACK_VERSION = 1
for d in LABS:
    folder = os.path.join(ROOT, f"electronics-{d['project']}", str(PACK_VERSION), "labs")
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, f"{d['order']:02d}.json"), "w", encoding="utf-8") as f:
        json.dump(d, f, indent=1, ensure_ascii=False)
print(f"wrote {len(LABS)} labs")

# ---------------------------------------------------------------- catalog and part texts
PROJECTS = [("p1", "Light an LED", "Build your first working circuit, one connection at a time."),
            ("p2", "Read and control", "Read resistor values, then control light with a button and a dial."),
            ("p3", "Measure and fix", "Use a multimeter to measure a circuit and track down faults."),
            ("p4", "Mix colours", "Read circuit diagrams and mix any colour with an RGB LED.")]
catalog = {"fields": [
    {"id": "electronics", "title": "Electronics", "blurb": "Build, measure and fix real circuits on a breadboard.", "active": True, "cover": "covers/electronics.png",
     "projects": [{"id": pid, "title": title, "blurb": blurb, "pack": f"electronics-{pid}",
                   "labs": [{"id": d["id"], "order": d["order"], "title": d["title"], "activity": d["activity"], "file": f"labs/{d['order']:02d}.json"}
                            for d in LABS if d["project"] == pid]} for pid, title, blurb in PROJECTS]},
    # The PC Hardware field is appended by tools/make_hardware_labs.py; run it after this script.
]}
core = os.path.join(ROOT, "core", "1")
os.makedirs(os.path.join(core, "fields", "electronics"), exist_ok=True)
json.dump(catalog, open(os.path.join(core, "catalog.json"), "w", encoding="utf-8"), indent=1, ensure_ascii=False)

# Part explanations are written once, in LABS.md, and copied from there.
NAMES = {"9 V battery": "battery", "Snap connector": "connector", "Breadboard": "breadboard", "Jumper wire": "jumper", "Resistor": "resistor", "LED": "led",
         "Slide switch": "switch", "Push button": "button", "Potentiometer": "pot", "Multimeter": "meter", "RGB LED": "rgb"}
CUTAWAYS = {"C-01": "cutaways/breadboard.png", "C-02": "cutaways/resistor.png", "C-03": "cutaways/led.png", "C-04": "cutaways/switch.png",
            "C-05": "cutaways/button.png", "C-06": "cutaways/potentiometer.png", "C-07": "cutaways/rgb_led.png"}
labs_md = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "LABS.md")
if os.path.exists(labs_md):
    text = open(labs_md, encoding="utf-8").read().split("## Part explanations", 1)[1]
    parts, cur = {}, None
    for line in text.splitlines():
        line = line.strip()
        if line.startswith("**") and line.endswith("**") and line.strip("*") in NAMES:
            cur = {"name": line.strip("*"), "short": "", "long": "", "cutaway": ""}; parts[NAMES[line.strip("*")]] = cur
        elif cur and line.startswith("- Short:"): cur["short"] = line[8:].strip()
        elif cur and line.startswith("- Long:"): cur["long"] = line[7:].strip()
        elif cur and line.startswith("- Cutaway:"): cur["cutaway"] = CUTAWAYS.get(line[10:].strip(), "")
    assert len(parts) == len(NAMES), sorted(set(NAMES.values()) - set(parts))
    json.dump(parts, open(os.path.join(core, "fields", "electronics", "parts.json"), "w", encoding="utf-8"), indent=1, ensure_ascii=False)
    print(f"wrote catalog and {len(parts)} part texts")
