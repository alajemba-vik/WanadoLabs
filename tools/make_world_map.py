"""Flat-vector workshop island map, 768x1376, drawn with Pillow at 3x and downsampled."""
import math, sys
from PIL import Image, ImageDraw, ImageFilter

W, H, S = 768, 1376, 3
OUT = sys.argv[1]
THEME = sys.argv[2] if len(sys.argv) > 2 else 'electronics'

def hx(h):
    h = h.lstrip('#'); return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
CREAM, PAPER, SAND = hx('FFF0C8'), hx('FFF8DF'), hx('F6E3B7')
GREEN, DEEP, AQUA, TEAL = hx('78C79B'), hx('347A55'), hx('35BDB9'), hx('117773')
CORAL, MARI, APRI, PINK, COCOA = hx('F27E68'), hx('F6C94C'), hx('FFA85C'), hx('F47D9C'), hx('40372E')

def mix(a, b, t): return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))
def A(c, a=255): return (*c, a)

img = Image.new('RGBA', (W * S, H * S), A(PAPER))
d = ImageDraw.Draw(img)
def p(x, y): return (x * S, y * S)
def box(x0, y0, x1, y1): return [x0 * S, y0 * S, x1 * S, y1 * S]
def circle(cx, cy, r, fill, dr=None):
    (dr or d).ellipse(box(cx - r, cy - r, cx + r, cy + r), fill=fill)
def poly(pts, fill, dr=None): (dr or d).polygon([p(x, y) for x, y in pts], fill=fill)
def rrect(x0, y0, x1, y1, r, fill, dr=None): (dr or d).rounded_rectangle(box(x0, y0, x1, y1), radius=r * S, fill=fill)
def line(pts, fill, w, dr=None):
    dd = dr or d
    dd.line([p(x, y) for x, y in pts], fill=fill, width=int(w * S))
    for x, y in (pts[0], pts[-1]): circle(x, y, w / 2, fill, dd)

def glow(cx, cy, r, color, alpha, blur):
    global img, d
    layer = Image.new('RGBA', img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).ellipse(box(cx - r, cy - r, cx + r, cy + r), fill=A(color, alpha))
    layer = layer.filter(ImageFilter.GaussianBlur(blur * S))
    img = Image.alpha_composite(img, layer); d = ImageDraw.Draw(img)

def shadow(cx, cy, rx, ry, alpha=40):
    global img, d
    layer = Image.new('RGBA', img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).ellipse(box(cx - rx, cy - ry, cx + rx, cy + ry), fill=A(DEEP, alpha))
    layer = layer.filter(ImageFilter.GaussianBlur(3 * S))
    img = Image.alpha_composite(img, layer); d = ImageDraw.Draw(img)

# ---------- sky ----------
for y in range(0, 300):
    t = y / 300
    c = mix(PAPER, mix(CREAM, APRI, 0.18), t)
    d.rectangle(box(0, y, W, y + 1), fill=A(c))
glow(590, 92, 40, MARI, 150, 18)
circle(590, 92, 30, A(mix(MARI, PAPER, 0.35)))
def cloud(cx, cy, s):
    c = A(PAPER)
    circle(cx - 22 * s, cy + 4 * s, 15 * s, c); circle(cx, cy - 6 * s, 20 * s, c); circle(cx + 22 * s, cy + 3 * s, 14 * s, c)
    rrect(cx - 36 * s, cy, cx + 36 * s, cy + 18 * s, 9 * s, c)
cloud(175, 92, 1.0); cloud(450, 58, 0.7)

# ---------- sea + land bands ----------
d.rectangle(box(0, 205, W, H), fill=A(mix(AQUA, PAPER, 0.55)))
d.rectangle(box(0, 212, W, 216), fill=A(mix(AQUA, PAPER, 0.75)))

def band(fn, color):
    pts = [(0, H)] + [(x, fn(x)) for x in range(0, W + 1, 4)] + [(W, H)]
    poly(pts, A(color))
g = lambda x, mu, sg: math.exp(-((x - mu) / sg) ** 2)
band(lambda x: 236 - 104 * g(x, 410, 230) + 4 * math.sin(x / 40), mix(GREEN, PAPER, 0.62))       # far island hill
band(lambda x: 420 + 18 * math.sin(x / 95 + 1) - 40 * g(x, 640, 140), mix(GREEN, PAPER, 0.52))
band(lambda x: 690 + 22 * math.sin(x / 120 + 2.2) - 34 * g(x, 120, 150), mix(GREEN, PAPER, 0.44))
band(lambda x: 975 + 20 * math.sin(x / 110 + 0.4), mix(GREEN, PAPER, 0.37))
band(lambda x: 1235 + 18 * math.sin(x / 90 + 3.0), mix(GREEN, PAPER, 0.30))

# ---------- road ----------
C1, C2, C3, C4 = (384, 1142), (230, 839), (538, 578), (384, 220)
R = 0.06 * W  # clearing radius = 12% of width across
ctrl = [(384, 1420), (384, 1380), (402, 1268), C1, (296, 1000), C2, (300, 712), C3, (468, 450), (420, 330), C4, (384, 160)]
def catmull(pts, n=60):
    out = []
    for i in range(1, len(pts) - 2):
        p0, p1, p2, p3 = pts[i - 1], pts[i], pts[i + 1], pts[i + 2]
        for k in range(n):
            t = k / n; t2, t3 = t * t, t * t * t
            out.append(tuple(0.5 * ((2 * p1[j]) + (-p0[j] + p2[j]) * t + (2 * p0[j] - 5 * p1[j] + 4 * p2[j] - p3[j]) * t2
                                    + (-p0[j] + 3 * p1[j] - 3 * p2[j] + p3[j]) * t3) for j in range(2)))
    return out
road = [q for q in catmull(ctrl, 120) if q[1] >= C4[1] - 1]
EDGE, CORE = mix(SAND, COCOA, 0.10), SAND
roadw = lambda y: 22 + 26 * (y / H)
for x, y in road: circle(x, y, roadw(y) / 2 + 3, A(EDGE))
for x, y in road: circle(x, y, roadw(y) / 2, A(CORE))
for cx, cy in (C1, C2, C3, C4):
    circle(cx, cy, R + 3, A(EDGE))
    circle(cx, cy, R, A(mix(SAND, PAPER, 0.25)))

# ---------- scenery helpers ----------
def tree(cx, by, s, tone=0.0):
    shadow(cx, by, 16 * s, 4 * s, 34)
    rrect(cx - 3 * s, by - 18 * s, cx + 3 * s, by, 2 * s, A(mix(COCOA, SAND, 0.45)))
    c = mix(GREEN, DEEP, 0.35 + tone)
    circle(cx, by - 30 * s, 17 * s, A(c))
    circle(cx - 5 * s, by - 35 * s, 8 * s, A(mix(c, PAPER, 0.18)))
def bush(cx, by, s, tone=0.0):
    c = mix(GREEN, DEEP, 0.2 + tone)
    circle(cx - 9 * s, by - 7 * s, 8 * s, A(c)); circle(cx + 9 * s, by - 7 * s, 8 * s, A(c)); circle(cx, by - 11 * s, 10 * s, A(c))
    rrect(cx - 17 * s, by - 8 * s, cx + 17 * s, by, 4 * s, A(c))

# background trees & bushes (far = small)
for cx, by, s in [(110, 236, .55), (138, 242, .45), (660, 250, .55), (690, 262, .5), (250, 196, .45)]:
    tree(cx, by, s, .1)
for cx, by, s in [(80, 470, .75), (705, 640, .7), (95, 930, .8), (690, 905, .85), (300, 1210, .9),
                  (650, 1280, .95), (95, 1265, .95), (720 - 40, 760, .7)]:
    tree(cx, by, s)
for cx, by, s in [(300, 400, .6), (190, 610, .7), (440, 780, .7), (600, 1000, .8), (150, 1080, .85),
                  (500, 1330, .9), (250, 1330, .8), (640, 820, .7)]:
    bush(cx, by, s)

if THEME == "electronics":
    # ---------- 4. observatory (top centre) ----------
    def observatory(cx, by, s):
        global img, d
        for col, dx in ((CORAL, -18), (GREEN, 0), (AQUA, 18)):
            glow(cx + dx * s, by - 62 * s, 34 * s, col, 70, 14 * s)
        shadow(cx, by, 52 * s, 7 * s)
        wall = mix(CREAM, SAND, 0.2)
        rrect(cx - 44 * s, by - 52 * s, cx + 44 * s, by, 6 * s, A(wall))
        rrect(cx + 18 * s, by - 52 * s, cx + 44 * s, by, 6 * s, A(mix(wall, COCOA, 0.08)))
        rrect(cx - 50 * s, by - 58 * s, cx + 50 * s, by - 48 * s, 4 * s, A(mix(SAND, COCOA, 0.18)))
        rrect(cx - 11 * s, by - 32 * s, cx + 11 * s, by, 10 * s, A(TEAL))
        # dome: three horizontal colour bands through a half-disc mask
        r = 44 * s
        mask = Image.new('L', img.size, 0)
        ImageDraw.Draw(mask).pieslice(box(cx - r, by - 58 * s - r, cx + r, by - 58 * s + r), 180, 360, fill=255)
        dome = Image.new('RGBA', img.size, (0, 0, 0, 0)); dd = ImageDraw.Draw(dome)
        top, base = by - 58 * s - r, by - 58 * s
        h3 = (base - top) / 3
        for i, col in enumerate((mix(AQUA, PAPER, 0.15), mix(GREEN, PAPER, 0.1), mix(CORAL, PAPER, 0.1))):
            dd.rectangle(box(cx - r, top + i * h3, cx + r, top + (i + 1) * h3 + 1), fill=A(col))
        dd.rectangle(box(cx - 5 * s, top, cx + 5 * s, base), fill=A(PAPER, 110))  # slit
        img.paste(dome, (0, 0), mask); d = ImageDraw.Draw(img)
        circle(cx, top - 4 * s, 4 * s, A(MARI))
    observatory(500, 186, 0.78)

    # ---------- 3. repair hut + multimeter sign (upper right) ----------
    def hut(cx, by, s):
        shadow(cx, by, 58 * s, 7 * s)
        wall = mix(PAPER, SAND, 0.4)
        rrect(cx - 46 * s, by - 62 * s, cx + 46 * s, by, 5 * s, A(wall))
        rrect(cx + 16 * s, by - 62 * s, cx + 46 * s, by, 5 * s, A(mix(wall, COCOA, 0.07)))
        poly([(cx - 58 * s, by - 58 * s), (cx, by - 108 * s), (cx + 58 * s, by - 58 * s)], A(AQUA))
        poly([(cx, by - 108 * s), (cx + 58 * s, by - 58 * s), (cx + 30 * s, by - 58 * s)], A(mix(AQUA, TEAL, 0.35)))
        rrect(cx - 30 * s, by - 40 * s, cx - 6 * s, by, 10 * s, A(TEAL))
        circle(cx + 22 * s, by - 34 * s, 10 * s, A(mix(MARI, PAPER, 0.3)))
        # magnifying-glass weathervane
        line([(cx, by - 108 * s), (cx, by - 140 * s)], A(COCOA), 3 * s)
        line([(cx + 9 * s, by - 150 * s), (cx + 24 * s, by - 165 * s)], A(COCOA), 5 * s)
        circle(cx, by - 141 * s, 13 * s, A(COCOA)); circle(cx, by - 141 * s, 9.5 * s, A(mix(AQUA, PAPER, 0.55)))
    def multimeter(cx, by, s):
        shadow(cx, by, 26 * s, 5 * s)
        post = mix(COCOA, SAND, 0.4)
        rrect(cx - 4 * s, by - 40 * s, cx + 4 * s, by, 2 * s, A(post))
        rrect(cx - 34 * s, by - 136 * s, cx + 34 * s, by - 34 * s, 14 * s, A(MARI))
        rrect(cx + 10 * s, by - 136 * s, cx + 34 * s, by - 34 * s, 14 * s, A(mix(MARI, APRI, 0.45)))
        rrect(cx - 24 * s, by - 126 * s, cx + 24 * s, by - 100 * s, 6 * s, A(mix(AQUA, PAPER, 0.6)))
        circle(cx, by - 74 * s, 16 * s, A(PAPER)); circle(cx, by - 74 * s, 6 * s, A(COCOA))
        line([(cx, by - 74 * s), (cx + 9 * s, by - 85 * s)], A(COCOA), 4 * s)
        circle(cx - 14 * s, by - 46 * s, 4 * s, A(COCOA)); circle(cx + 14 * s, by - 46 * s, 4 * s, A(CORAL))
    hut(648, 556, 0.82)
    multimeter(560, 512, 0.62)

    # ---------- 2. workshop shed with dial + push button (lower left) ----------
    def shed(cx, by, s):
        shadow(cx, by, 70 * s, 8 * s)
        wall = mix(APRI, CREAM, 0.35)
        rrect(cx - 62 * s, by - 74 * s, cx + 62 * s, by, 5 * s, A(wall))
        rrect(cx + 30 * s, by - 74 * s, cx + 62 * s, by, 5 * s, A(mix(wall, COCOA, 0.08)))
        poly([(cx - 72 * s, by - 72 * s), (cx - 72 * s, by - 86 * s), (cx + 72 * s, by - 106 * s), (cx + 72 * s, by - 72 * s)], A(TEAL))
        poly([(cx - 72 * s, by - 72 * s), (cx + 72 * s, by - 72 * s), (cx + 72 * s, by - 78 * s), (cx - 72 * s, by - 78 * s)], A(mix(TEAL, COCOA, 0.2)))
        # big round dial on the wall
        dx, dy, r = cx - 22 * s, by - 40 * s, 25 * s
        circle(dx, dy, r + 4 * s, A(TEAL)); circle(dx, dy, r, A(PAPER))
        for k in range(7):
            a = math.radians(210 - k * 40)
            circle(dx + math.cos(a) * r * 0.75, dy - math.sin(a) * r * 0.75, 2 * s, A(mix(COCOA, SAND, 0.3)))
        line([(dx, dy), (dx + 12 * s, dy - 13 * s)], A(CORAL), 4 * s)
        circle(dx, dy, 4 * s, A(COCOA))
        # door + single push button
        rrect(cx + 22 * s, by - 46 * s, cx + 46 * s, by, 4 * s, A(mix(COCOA, APRI, 0.35)))
        rrect(cx + 6 * s, by - 34 * s, cx + 17 * s, by - 23 * s, 3 * s, A(PAPER))
        circle(cx + 11.5 * s, by - 28.5 * s, 3.5 * s, A(CORAL))
    shed(132, 806, 0.9)

    # ---------- 1. cottage + battery water tower (bottom centre) ----------
    def cottage(cx, by, s):
        shadow(cx, by, 66 * s, 8 * s)
        wall = CREAM
        rrect(cx - 54 * s, by - 66 * s, cx + 54 * s, by, 6 * s, A(wall))
        rrect(cx + 24 * s, by - 66 * s, cx + 54 * s, by, 6 * s, A(mix(wall, COCOA, 0.07)))
        rrect(cx + 26 * s, by - 124 * s, cx + 40 * s, by - 90 * s, 3 * s, A(mix(CORAL, COCOA, 0.25)))
        poly([(cx - 66 * s, by - 60 * s), (cx, by - 118 * s), (cx + 66 * s, by - 60 * s)], A(CORAL))
        poly([(cx, by - 118 * s), (cx + 66 * s, by - 60 * s), (cx + 34 * s, by - 60 * s)], A(mix(CORAL, PINK, 0.4)))
        rrect(cx - 40 * s, by - 44 * s, cx - 16 * s, by, 11 * s, A(TEAL))
        glow(cx + 14 * s, by - 36 * s, 17 * s, APRI, 90, 6 * s)
        circle(cx + 14 * s, by - 36 * s, 14 * s, A(mix(SAND, COCOA, 0.15)))
        circle(cx + 14 * s, by - 36 * s, 11 * s, A(MARI))
        circle(cx + 10 * s, by - 40 * s, 4 * s, A(PAPER))
    def battery_tower(cx, by, s):
        shadow(cx, by, 36 * s, 6 * s)
        leg = mix(COCOA, SAND, 0.45)
        line([(cx - 20 * s, by), (cx - 14 * s, by - 46 * s)], A(leg), 5 * s)
        line([(cx + 20 * s, by), (cx + 14 * s, by - 46 * s)], A(leg), 5 * s)
        line([(cx - 17 * s, by - 22 * s), (cx + 17 * s, by - 22 * s)], A(leg), 4 * s)
        rrect(cx - 26 * s, by - 126 * s, cx + 26 * s, by - 42 * s, 10 * s, A(AQUA))
        rrect(cx + 8 * s, by - 126 * s, cx + 26 * s, by - 42 * s, 10 * s, A(mix(AQUA, TEAL, 0.3)))
        rrect(cx - 26 * s, by - 62 * s, cx + 26 * s, by - 42 * s, 8 * s, A(TEAL))
        rrect(cx - 10 * s, by - 138 * s, cx + 10 * s, by - 124 * s, 4 * s, A(MARI))
        rrect(cx - 18 * s, by - 116 * s, cx - 12 * s, by - 72 * s, 3 * s, A(PAPER, 120))
    cottage(506, 1110, 0.95)
    battery_tower(628, 1096, 0.85)

    # foreground accents
    for cx, by, s in [(250, 1150, .7), (300, 860, .6)]:
        bush(cx, by, s, -.05)
else:

    # ================= PC hardware landmarks (same four clearings) =================
    def chip_temple(cx, by, s):
        """Top centre: a CPU-shaped hall with a gold corner mark and a softly glowing core."""
        for col, dx in ((AQUA, -14), (MARI, 14)):
            glow(cx + dx * s, by - 40 * s, 34 * s, col, 55, 14 * s)
        shadow(cx, by, 60 * s, 7 * s)
        leg = mix(SAND, COCOA, 0.25)
        for i in range(6):
            x = cx - 40 * s + i * 16 * s
            rrect(x - 3 * s, by - 8 * s, x + 3 * s, by, 1.5 * s, A(leg))
        rrect(cx - 50 * s, by - 62 * s, cx + 50 * s, by - 6 * s, 8 * s, A(mix(GREEN, DEEP, 0.35)))
        rrect(cx - 40 * s, by - 56 * s, cx + 40 * s, by - 12 * s, 7 * s, A(mix(PAPER, SAND, 0.35)))
        rrect(cx + 10 * s, by - 56 * s, cx + 40 * s, by - 12 * s, 7 * s, A(mix(mix(PAPER, SAND, 0.35), COCOA, 0.07)))
        poly([(cx - 50 * s, by - 62 * s), (cx - 34 * s, by - 62 * s), (cx - 50 * s, by - 46 * s)], A(MARI))
        rrect(cx - 12 * s, by - 34 * s, cx + 12 * s, by - 12 * s, 11 * s, A(TEAL))
    chip_temple(500, 186, 0.9)

    def fan(cx, cy, r, frame, blade):
        circle(cx, cy, r, A(frame))
        circle(cx, cy, r * 0.84, A(mix(frame, COCOA, 0.35)))
        for k in range(5):
            a = math.radians(k * 72 + 20)
            circle(cx + math.cos(a) * r * 0.45, cy + math.sin(a) * r * 0.45, r * 0.3, A(blade))
        circle(cx, cy, r * 0.22, A(frame))
    def gpu_works(cx, by, s):
        """Upper right: a long workshop shaped like a graphics card, three round fans on its face."""
        shadow(cx, by, 70 * s, 8 * s)
        body = mix(COCOA, SAND, 0.35)
        rrect(cx - 66 * s, by - 58 * s, cx + 62 * s, by, 8 * s, A(body))
        rrect(cx + 30 * s, by - 58 * s, cx + 62 * s, by, 8 * s, A(mix(body, COCOA, 0.12)))
        rrect(cx - 62 * s, by - 56 * s, cx + 58 * s, by - 48 * s, 4 * s, A(AQUA))
        for fx in (-40, -6, 28):
            fan(cx + fx * s, by - 22 * s, 15 * s, mix(body, PAPER, 0.2), mix(AQUA, PAPER, 0.35))
        rrect(cx - 74 * s, by - 66 * s, cx - 64 * s, by, 3 * s, A(mix(PAPER, SAND, 0.4)))
        rrect(cx + 44 * s, by - 76 * s, cx + 54 * s, by - 56 * s, 3 * s, A(mix(SAND, COCOA, 0.25)))
    def fan_tower(cx, by, s):
        shadow(cx, by, 20 * s, 4 * s)
        rrect(cx - 4 * s, by - 60 * s, cx + 4 * s, by, 2 * s, A(mix(COCOA, SAND, 0.4)))
        fan(cx, by - 70 * s, 22 * s, MARI, mix(MARI, PAPER, 0.55))
    gpu_works(648, 556, 0.92)
    fan_tower(556, 512, 0.62)

    def ram_stick(cx, by, h, s, light):
        shadow(cx, by, 14 * s, 4 * s)
        rrect(cx - 12 * s, by - h * s, cx + 12 * s, by, 4 * s, A(CORAL))
        rrect(cx + 2 * s, by - h * s, cx + 12 * s, by, 4 * s, A(mix(CORAL, PINK, 0.45)))
        rrect(cx - 12 * s, by - h * s - 6 * s, cx + 12 * s, by - h * s + 2 * s, 3 * s, A(light))
        for k in range(3):
            y = by - h * s + 14 * s + k * 18 * s
            if y < by - 8 * s: rrect(cx - 7 * s, y, cx + 7 * s, y + 10 * s, 2 * s, A(mix(COCOA, CORAL, 0.35)))
        rrect(cx - 12 * s, by - 6 * s, cx + 12 * s, by, 2 * s, A(MARI))
    def memory_row(cx, by, s):
        """Lower left: a little row of memory-stick towers with coloured light strips on top."""
        for i, (h, light) in enumerate([(70, AQUA), (86, GREEN), (78, MARI)]):
            ram_stick(cx - 34 * s + i * 34 * s, by, h, s, light)
    memory_row(130, 806, 0.95)

    def psu_station(cx, by, s):
        """Bottom centre: a power-supply-shaped station with a big grille fan and a lit rocker switch."""
        shadow(cx, by, 66 * s, 8 * s)
        body = mix(COCOA, SAND, 0.42)
        rrect(cx - 58 * s, by - 76 * s, cx + 58 * s, by, 7 * s, A(body))
        rrect(cx + 26 * s, by - 76 * s, cx + 58 * s, by, 7 * s, A(mix(body, COCOA, 0.12)))
        fan(cx - 18 * s, by - 38 * s, 26 * s, mix(body, PAPER, 0.25), mix(SAND, PAPER, 0.3))
        rrect(cx + 26 * s, by - 52 * s, cx + 44 * s, by - 24 * s, 4 * s, A(mix(COCOA, body, 0.3)))
        glow(cx + 35 * s, by - 44 * s, 10 * s, GREEN, 120, 5 * s)
        rrect(cx + 29 * s, by - 50 * s, cx + 41 * s, by - 38 * s, 3 * s, A(GREEN))
        for k in range(3):
            rrect(cx - 50 * s + k * 18 * s, by - 86 * s, cx - 38 * s + k * 18 * s, by - 76 * s, 2 * s, A(mix(COCOA, body, 0.2)))
    def plug_tower(cx, by, s):
        shadow(cx, by, 30 * s, 5 * s)
        rrect(cx - 5 * s, by - 60 * s, cx + 5 * s, by, 2 * s, A(mix(COCOA, SAND, 0.45)))
        rrect(cx - 24 * s, by - 112 * s, cx + 24 * s, by - 58 * s, 12 * s, A(MARI))
        rrect(cx + 6 * s, by - 112 * s, cx + 24 * s, by - 58 * s, 12 * s, A(mix(MARI, APRI, 0.5)))
        for dx in (-10, 10):
            rrect(cx + dx * s - 3 * s, by - 132 * s, cx + dx * s + 3 * s, by - 110 * s, 2 * s, A(mix(PAPER, SAND, 0.3)))
        circle(cx, by - 84 * s, 8 * s, A(mix(MARI, COCOA, 0.25)))
    psu_station(510, 1110, 0.92)
    plug_tower(630, 1096, 0.82)


img.convert('RGB').resize((W, H), Image.LANCZOS).save(OUT, optimize=True)
print('saved', OUT)
