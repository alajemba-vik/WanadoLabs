#!/usr/bin/env python3
"""Draws the PC Hardware workshop cover (1024×1024) in the flat style of covers/electronics.png.

Usage:  python3 tools/make_hardware_cover.py OUT.png
The result goes to assets/covers/hardware.png and firebase/public/packs/core/1/covers/hardware.png.
"""

import argparse
import math

from art_kit import AQUA, CORAL, GREEN, MARIGOLD, PINK, TEAL, Canvas, hex_rgb, opaque

SIZE = 1024
SCALE = 2

SHROUD = hex_rgb("2B302C")
"""The graphics card's dark plastic body."""
DARK = hex_rgb("151816")
METAL = hex_rgb("C9CED6")
FAN_BLADE = hex_rgb("59615E")
RAM_CHIP = hex_rgb("AA4E40")
GOLD_CONTACT = hex_rgb("B77A17")
PLUG = hex_rgb("23262A")
GLOW_BLUR = 30
SHADOW = (0, 40, 38, 110)
"""A deep teal, half transparent, so shadows read as the background in shade."""


def drop_shadow(canvas: Canvas, x0, y0, x1, y1, radius) -> None:
    """A soft shadow below and to the right of a rounded shape."""
    canvas.soft_rounded_rect(x0 + 14, y0 + 22, x1 + 14, y1 + 22, radius, SHADOW, blur=10)


def fan(canvas: Canvas, x, y, radius) -> None:
    """A round fan seen from the front: shroud, dark well, seven blades and a hub."""
    canvas.circle(x, y, radius, opaque(SHROUD))
    canvas.circle(x, y, radius * 0.88, opaque(DARK))
    for blade in range(7):
        angle = math.radians(blade * 360 / 7 + 10)
        blade_x = x + math.cos(angle) * radius * 0.5
        blade_y = y + math.sin(angle) * radius * 0.5
        canvas.circle(blade_x, blade_y, radius * 0.3, opaque(FAN_BLADE))
    canvas.circle(x, y, radius * 0.26, opaque(SHROUD))
    canvas.circle(x, y, radius * 0.11, opaque(AQUA))


def ram_sticks(canvas: Canvas) -> None:
    """Three memory sticks behind the card, each lit by a different colour."""
    for index, light in enumerate((AQUA, GREEN, MARIGOLD)):
        x = 650 + index * 70
        canvas.glow(x + 20, 300, 60, light, 90, GLOW_BLUR)
        drop_shadow(canvas, x, 180, x + 44, 470, 10)
        canvas.rounded_rect(x, 180, x + 44, 470, 10, opaque(CORAL))
        canvas.rounded_rect(x + 24, 180, x + 44, 470, 10, opaque(PINK))
        canvas.rounded_rect(x, 168, x + 44, 192, 8, opaque(light))
        for chip in range(4):
            top = 220 + chip * 60
            canvas.rounded_rect(x + 10, top, x + 34, top + 35, 4, opaque(RAM_CHIP))


def graphics_card(canvas: Canvas) -> None:
    canvas.glow(512, 600, 220, AQUA, 70, GLOW_BLUR)
    drop_shadow(canvas, 150, 470, 874, 730, 36)
    canvas.rounded_rect(150, 470, 874, 730, 36, opaque(SHROUD))
    canvas.rounded_rect(170, 486, 854, 506, 10, opaque(AQUA))
    for fan_x in (300, 512, 724):
        fan(canvas, fan_x, 620, 92)
    # The metal bracket with two display ports.
    canvas.rounded_rect(110, 440, 150, 760, 10, opaque(METAL))
    canvas.rounded_rect(118, 600, 142, 640, 6, opaque(DARK))
    canvas.rounded_rect(118, 660, 142, 700, 6, opaque(DARK))
    # The gold edge connector that goes into the slot.
    canvas.rounded_rect(250, 730, 780, 760, 6, opaque(MARIGOLD))
    for contact in range(22):
        left = 262 + contact * 23
        canvas.rounded_rect(left, 734, left + 12, 756, 3, opaque(GOLD_CONTACT))


def power_cable(canvas: Canvas) -> None:
    """The power cable curving into the card's top edge."""
    canvas.line([(800, 470), (820, 380), (900, 330), (960, 320)], opaque(DARK), 26, joint="curve")
    canvas.rounded_rect(770, 440, 830, 478, 8, opaque(PLUG))


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("out", help="where to save the PNG")
    out = parser.parse_args().out
    canvas = Canvas(SIZE, SIZE, SCALE, opaque(TEAL))
    ram_sticks(canvas)
    graphics_card(canvas)
    power_cable(canvas)
    canvas.save(out)
    print("saved", out)


if __name__ == "__main__":
    main()
