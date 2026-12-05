"""The Electronics map's landmarks: a cottage, a shed, a repair hut and an observatory.

Called by make_world_map.py; coordinates are map pixels.
"""

import math

from PIL import Image, ImageDraw

from art_kit import (
    APRICOT,
    AQUA,
    COCOA,
    CORAL,
    CREAM,
    GREEN,
    MARIGOLD,
    PAPER,
    PINK,
    SAND,
    TEAL,
    Canvas,
    mix,
    opaque,
)
from map_scenery import ground_shadow, bush


def observatory(canvas: Canvas, cx, base_y, size) -> None:
    """Project 4 (top centre): an observatory whose dome has the three colours of an RGB LED."""
    for colour, offset in ((CORAL, -18), (GREEN, 0), (AQUA, 18)):
        canvas.glow(cx + offset * size, base_y - 62 * size, 34 * size, colour, 70, 14 * size)
    ground_shadow(canvas, cx, base_y, 52 * size, 7 * size)
    wall = mix(CREAM, SAND, 0.2)
    canvas.rounded_rect(
        cx - 44 * size, base_y - 52 * size, cx + 44 * size, base_y, 6 * size, opaque(wall)
    )
    canvas.rounded_rect(
        cx + 18 * size,
        base_y - 52 * size,
        cx + 44 * size,
        base_y,
        6 * size,
        opaque(mix(wall, COCOA, 0.08)),
    )
    canvas.rounded_rect(
        cx - 50 * size,
        base_y - 58 * size,
        cx + 50 * size,
        base_y - 48 * size,
        4 * size,
        opaque(mix(SAND, COCOA, 0.18)),
    )
    canvas.rounded_rect(
        cx - 11 * size, base_y - 32 * size, cx + 11 * size, base_y, 10 * size, opaque(TEAL)
    )
    # The dome: three horizontal colour bands seen through a half-disc mask.
    radius = 44 * size
    top, base = base_y - 58 * size - radius, base_y - 58 * size
    mask = Image.new("L", canvas.image.size, 0)
    ImageDraw.Draw(mask).pieslice(
        canvas.box(cx - radius, top, cx + radius, base + radius), 180, 360, fill=255
    )
    dome, dome_pen = canvas.new_layer()
    band_height = (base - top) / 3
    for i, colour in enumerate(
        (mix(AQUA, PAPER, 0.15), mix(GREEN, PAPER, 0.1), mix(CORAL, PAPER, 0.1))
    ):
        dome_pen.rectangle(
            canvas.box(
                cx - radius, top + i * band_height, cx + radius, top + (i + 1) * band_height + 1
            ),
            fill=opaque(colour),
        )
    dome_pen.rectangle(
        canvas.box(cx - 5 * size, top, cx + 5 * size, base), fill=opaque(PAPER, 110)
    )  # the slit
    canvas.image.paste(dome, (0, 0), mask)
    canvas.circle(cx, top - 4 * size, 4 * size, opaque(MARIGOLD))


def repair_hut(canvas: Canvas, cx, base_y, size) -> None:
    """Project 3 (upper right): a repair hut with a magnifying-glass weathervane."""
    ground_shadow(canvas, cx, base_y, 58 * size, 7 * size)
    wall = mix(PAPER, SAND, 0.4)
    canvas.rounded_rect(
        cx - 46 * size, base_y - 62 * size, cx + 46 * size, base_y, 5 * size, opaque(wall)
    )
    canvas.rounded_rect(
        cx + 16 * size,
        base_y - 62 * size,
        cx + 46 * size,
        base_y,
        5 * size,
        opaque(mix(wall, COCOA, 0.07)),
    )
    canvas.polygon(
        [
            (cx - 58 * size, base_y - 58 * size),
            (cx, base_y - 108 * size),
            (cx + 58 * size, base_y - 58 * size),
        ],
        opaque(AQUA),
    )
    canvas.polygon(
        [
            (cx, base_y - 108 * size),
            (cx + 58 * size, base_y - 58 * size),
            (cx + 30 * size, base_y - 58 * size),
        ],
        opaque(mix(AQUA, TEAL, 0.35)),
    )
    canvas.rounded_rect(
        cx - 30 * size, base_y - 40 * size, cx - 6 * size, base_y, 10 * size, opaque(TEAL)
    )
    canvas.circle(cx + 22 * size, base_y - 34 * size, 10 * size, opaque(mix(MARIGOLD, PAPER, 0.3)))
    canvas.capped_line(
        [(cx, base_y - 108 * size), (cx, base_y - 140 * size)], opaque(COCOA), 3 * size
    )
    canvas.capped_line(
        [(cx + 9 * size, base_y - 150 * size), (cx + 24 * size, base_y - 165 * size)],
        opaque(COCOA),
        5 * size,
    )
    canvas.circle(cx, base_y - 141 * size, 13 * size, opaque(COCOA))
    canvas.circle(cx, base_y - 141 * size, 9.5 * size, opaque(mix(AQUA, PAPER, 0.55)))


def multimeter_sign(canvas: Canvas, cx, base_y, size) -> None:
    """A multimeter on a post, beside the repair hut."""
    ground_shadow(canvas, cx, base_y, 26 * size, 5 * size)
    post = mix(COCOA, SAND, 0.4)
    canvas.rounded_rect(
        cx - 4 * size, base_y - 40 * size, cx + 4 * size, base_y, 2 * size, opaque(post)
    )
    canvas.rounded_rect(
        cx - 34 * size,
        base_y - 136 * size,
        cx + 34 * size,
        base_y - 34 * size,
        14 * size,
        opaque(MARIGOLD),
    )
    canvas.rounded_rect(
        cx + 10 * size,
        base_y - 136 * size,
        cx + 34 * size,
        base_y - 34 * size,
        14 * size,
        opaque(mix(MARIGOLD, APRICOT, 0.45)),
    )
    canvas.rounded_rect(
        cx - 24 * size,
        base_y - 126 * size,
        cx + 24 * size,
        base_y - 100 * size,
        6 * size,
        opaque(mix(AQUA, PAPER, 0.6)),
    )
    canvas.circle(cx, base_y - 74 * size, 16 * size, opaque(PAPER))
    canvas.circle(cx, base_y - 74 * size, 6 * size, opaque(COCOA))
    canvas.capped_line(
        [(cx, base_y - 74 * size), (cx + 9 * size, base_y - 85 * size)],
        opaque(COCOA),
        4 * size,
    )
    canvas.circle(cx - 14 * size, base_y - 46 * size, 4 * size, opaque(COCOA))
    canvas.circle(cx + 14 * size, base_y - 46 * size, 4 * size, opaque(CORAL))


def shed(canvas: Canvas, cx, base_y, size) -> None:
    """Project 2 (lower left): a workshop shed with a big dial and a push button by the door."""
    ground_shadow(canvas, cx, base_y, 70 * size, 8 * size)
    wall = mix(APRICOT, CREAM, 0.35)
    canvas.rounded_rect(
        cx - 62 * size, base_y - 74 * size, cx + 62 * size, base_y, 5 * size, opaque(wall)
    )
    canvas.rounded_rect(
        cx + 30 * size,
        base_y - 74 * size,
        cx + 62 * size,
        base_y,
        5 * size,
        opaque(mix(wall, COCOA, 0.08)),
    )
    canvas.polygon(
        [
            (cx - 72 * size, base_y - 72 * size),
            (cx - 72 * size, base_y - 86 * size),
            (cx + 72 * size, base_y - 106 * size),
            (cx + 72 * size, base_y - 72 * size),
        ],
        opaque(TEAL),
    )
    canvas.polygon(
        [
            (cx - 72 * size, base_y - 72 * size),
            (cx + 72 * size, base_y - 72 * size),
            (cx + 72 * size, base_y - 78 * size),
            (cx - 72 * size, base_y - 78 * size),
        ],
        opaque(mix(TEAL, COCOA, 0.2)),
    )
    dial_x, dial_y, dial_radius = cx - 22 * size, base_y - 40 * size, 25 * size
    canvas.circle(dial_x, dial_y, dial_radius + 4 * size, opaque(TEAL))
    canvas.circle(dial_x, dial_y, dial_radius, opaque(PAPER))
    for tick in range(7):
        angle = math.radians(210 - tick * 40)
        tick_x = dial_x + math.cos(angle) * dial_radius * 0.75
        tick_y = dial_y - math.sin(angle) * dial_radius * 0.75
        canvas.circle(tick_x, tick_y, 2 * size, opaque(mix(COCOA, SAND, 0.3)))
    canvas.capped_line(
        [(dial_x, dial_y), (dial_x + 12 * size, dial_y - 13 * size)],
        opaque(CORAL),
        4 * size,
    )
    canvas.circle(dial_x, dial_y, 4 * size, opaque(COCOA))
    canvas.rounded_rect(
        cx + 22 * size,
        base_y - 46 * size,
        cx + 46 * size,
        base_y,
        4 * size,
        opaque(mix(COCOA, APRICOT, 0.35)),
    )
    canvas.rounded_rect(
        cx + 6 * size,
        base_y - 34 * size,
        cx + 17 * size,
        base_y - 23 * size,
        3 * size,
        opaque(PAPER),
    )
    canvas.circle(cx + 11.5 * size, base_y - 28.5 * size, 3.5 * size, opaque(CORAL))


def cottage(canvas: Canvas, cx, base_y, size) -> None:
    """Project 1 (bottom centre): a cottage with a glowing round window, like a lit LED."""
    ground_shadow(canvas, cx, base_y, 66 * size, 8 * size)
    wall = CREAM
    canvas.rounded_rect(
        cx - 54 * size, base_y - 66 * size, cx + 54 * size, base_y, 6 * size, opaque(wall)
    )
    canvas.rounded_rect(
        cx + 24 * size,
        base_y - 66 * size,
        cx + 54 * size,
        base_y,
        6 * size,
        opaque(mix(wall, COCOA, 0.07)),
    )
    canvas.rounded_rect(
        cx + 26 * size,
        base_y - 124 * size,
        cx + 40 * size,
        base_y - 90 * size,
        3 * size,
        opaque(mix(CORAL, COCOA, 0.25)),
    )
    canvas.polygon(
        [
            (cx - 66 * size, base_y - 60 * size),
            (cx, base_y - 118 * size),
            (cx + 66 * size, base_y - 60 * size),
        ],
        opaque(CORAL),
    )
    canvas.polygon(
        [
            (cx, base_y - 118 * size),
            (cx + 66 * size, base_y - 60 * size),
            (cx + 34 * size, base_y - 60 * size),
        ],
        opaque(mix(CORAL, PINK, 0.4)),
    )
    canvas.rounded_rect(
        cx - 40 * size, base_y - 44 * size, cx - 16 * size, base_y, 11 * size, opaque(TEAL)
    )
    canvas.glow(cx + 14 * size, base_y - 36 * size, 17 * size, APRICOT, 90, 6 * size)
    canvas.circle(cx + 14 * size, base_y - 36 * size, 14 * size, opaque(mix(SAND, COCOA, 0.15)))
    canvas.circle(cx + 14 * size, base_y - 36 * size, 11 * size, opaque(MARIGOLD))
    canvas.circle(cx + 10 * size, base_y - 40 * size, 4 * size, opaque(PAPER))


def battery_tower(canvas: Canvas, cx, base_y, size) -> None:
    """A water tower shaped like a battery, beside the cottage."""
    ground_shadow(canvas, cx, base_y, 36 * size, 6 * size)
    leg = opaque(mix(COCOA, SAND, 0.45))
    canvas.capped_line(
        [(cx - 20 * size, base_y), (cx - 14 * size, base_y - 46 * size)], leg, 5 * size
    )
    canvas.capped_line(
        [(cx + 20 * size, base_y), (cx + 14 * size, base_y - 46 * size)], leg, 5 * size
    )
    canvas.capped_line(
        [(cx - 17 * size, base_y - 22 * size), (cx + 17 * size, base_y - 22 * size)],
        leg,
        4 * size,
    )
    canvas.rounded_rect(
        cx - 26 * size,
        base_y - 126 * size,
        cx + 26 * size,
        base_y - 42 * size,
        10 * size,
        opaque(AQUA),
    )
    canvas.rounded_rect(
        cx + 8 * size,
        base_y - 126 * size,
        cx + 26 * size,
        base_y - 42 * size,
        10 * size,
        opaque(mix(AQUA, TEAL, 0.3)),
    )
    canvas.rounded_rect(
        cx - 26 * size,
        base_y - 62 * size,
        cx + 26 * size,
        base_y - 42 * size,
        8 * size,
        opaque(TEAL),
    )
    canvas.rounded_rect(
        cx - 10 * size,
        base_y - 138 * size,
        cx + 10 * size,
        base_y - 124 * size,
        4 * size,
        opaque(MARIGOLD),
    )
    canvas.rounded_rect(
        cx - 18 * size,
        base_y - 116 * size,
        cx - 12 * size,
        base_y - 72 * size,
        3 * size,
        opaque(PAPER, 120),
    )


def draw_landmarks(canvas: Canvas) -> None:
    """One landmark per clearing, for the workshop's four projects."""
    observatory(canvas, 500, 186, 0.78)
    repair_hut(canvas, 648, 556, 0.82)
    multimeter_sign(canvas, 560, 512, 0.62)
    shed(canvas, 132, 806, 0.9)
    cottage(canvas, 506, 1110, 0.95)
    battery_tower(canvas, 628, 1096, 0.85)
    for cx, base_y, size in [(250, 1150, 0.7), (300, 860, 0.6)]:  # foreground accents
        bush(canvas, cx, base_y, size, -0.05)
