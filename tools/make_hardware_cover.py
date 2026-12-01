#!/usr/bin/env python3
"""Draws the PC Hardware field cover (1024x1024), in the flat style of covers/electronics.png.
Usage:  python3 tools/make_hardware_cover.py OUT.png"""
import sys
from PIL import Image, ImageDraw, ImageFilter

N, S = 1024, 2
def hx(h): return tuple(int(h.lstrip('#')[i:i + 2], 16) for i in (0, 2, 4))
TEAL, AQUA, CORAL, MARI, PAPER, COCOA = hx('117773'), hx('35BDB9'), hx('F27E68'), hx('F6C94C'), hx('FFF8DF'), hx('40372E')
SHROUD, DARK, METAL = hx('2B302C'), hx('151816'), hx('C9CED6')
img = Image.new('RGBA', (N * S, N * S), (*TEAL, 255))
d = ImageDraw.Draw(img)
def B(x0, y0, x1, y1): return [x0 * S, y0 * S, x1 * S, y1 * S]
def rr(x0, y0, x1, y1, r, c): d.rounded_rectangle(B(x0, y0, x1, y1), radius=r * S, fill=(*c, 255))
def ci(x, y, r, c, a=255): d.ellipse(B(x - r, y - r, x + r, y + r), fill=(*c, a))
def shadow(x0, y0, x1, y1, r):
    global img, d
    layer = Image.new('RGBA', img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).rounded_rectangle(B(x0 + 14, y0 + 22, x1 + 14, y1 + 22), radius=r * S, fill=(0, 40, 38, 110))
    img = Image.alpha_composite(img, layer.filter(ImageFilter.GaussianBlur(10 * S))); d = ImageDraw.Draw(img)
def glow(x, y, r, c, a):
    global img, d
    layer = Image.new('RGBA', img.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).ellipse(B(x - r, y - r, x + r, y + r), fill=(*c, a))
    img = Image.alpha_composite(img, layer.filter(ImageFilter.GaussianBlur(30 * S))); d = ImageDraw.Draw(img)
def fan(x, y, r):
    ci(x, y, r, SHROUD); ci(x, y, r * 0.88, DARK)
    import math
    for k in range(7):
        a = math.radians(k * 360 / 7 + 10)
        ci(x + math.cos(a) * r * 0.5, y + math.sin(a) * r * 0.5, r * 0.3, hx('59615E'))
    ci(x, y, r * 0.26, SHROUD); ci(x, y, r * 0.11, AQUA)

# RAM sticks behind, glowing.
for i, light in enumerate((AQUA, hx('78C79B'), MARI)):
    x = 650 + i * 70
    glow(x + 20, 300, 60, light, 90)
    shadow(x, 180, x + 44, 470, 10)
    rr(x, 180, x + 44, 470, 10, CORAL); rr(x + 24, 180, x + 44, 470, 10, hx('F47D9C'))
    rr(x, 168, x + 44, 192, 8, light)
    for k in range(4): rr(x + 10, 220 + k * 60, x + 34, 255 + k * 60, 4, hx('AA4E40'))
# The graphics card.
glow(512, 600, 220, AQUA, 70)
shadow(150, 470, 874, 730, 36)
rr(150, 470, 874, 730, 36, SHROUD)
rr(170, 486, 854, 506, 10, AQUA)
for fx in (300, 512, 724): fan(fx, 620, 92)
rr(110, 440, 150, 760, 10, METAL); rr(118, 600, 142, 640, 6, DARK); rr(118, 660, 142, 700, 6, DARK)
rr(250, 730, 780, 760, 6, MARI)
for k in range(22): rr(262 + k * 23, 734, 274 + k * 23, 756, 3, hx('B77A17'))
# Power cable into the card's top edge.
d.line([(800 * S, 470 * S), (820 * S, 380 * S), (900 * S, 330 * S), (960 * S, 320 * S)], fill=(*DARK, 255), width=26 * S, joint='curve')
rr(770, 440, 830, 478, 8, hx('23262A'))
img.convert('RGB').resize((N, N), Image.LANCZOS).save(sys.argv[1], optimize=True)
print('saved', sys.argv[1])
