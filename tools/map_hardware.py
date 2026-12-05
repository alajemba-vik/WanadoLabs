"""The PC Hardware map's landmarks: a PSU station, a memory row, GPU works and a chip temple.

Called by make_world_map.py; coordinates are map pixels.
"""

import math

from art_kit import (
    APRICOT,
    AQUA,
    COCOA,
    CORAL,
    DEEP_GREEN,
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
from map_scenery import ground_shadow


def chip_temple(canvas: Canvas, cx, base_y, size) -> None:
    """Project 4 (top centre): a CPU-shaped hall with a gold corner mark and a glowing core."""
    for colour, offset in ((AQUA, -14), (MARIGOLD, 14)):
        canvas.glow(cx + offset * size, base_y - 40 * size, 34 * size, colour, 55, 14 * size)
    ground_shadow(canvas, cx, base_y, 60 * size, 7 * size)
    leg = mix(SAND, COCOA, 0.25)
    for i in range(6):
        x = cx - 40 * size + i * 16 * size
        canvas.rounded_rect(
            x - 3 * size, base_y - 8 * size, x + 3 * size, base_y, 1.5 * size, opaque(leg)
        )
    canvas.rounded_rect(
        cx - 50 * size,
        base_y - 62 * size,
        cx + 50 * size,
        base_y - 6 * size,
        8 * size,
        opaque(mix(GREEN, DEEP_GREEN, 0.35)),
    )
    canvas.rounded_rect(
        cx - 40 * size,
        base_y - 56 * size,
        cx + 40 * size,
        base_y - 12 * size,
        7 * size,
        opaque(mix(PAPER, SAND, 0.35)),
    )
    canvas.rounded_rect(
        cx + 10 * size,
        base_y - 56 * size,
        cx + 40 * size,
        base_y - 12 * size,
        7 * size,
        opaque(mix(mix(PAPER, SAND, 0.35), COCOA, 0.07)),
    )
    canvas.polygon(
        [
            (cx - 50 * size, base_y - 62 * size),
            (cx - 34 * size, base_y - 62 * size),
            (cx - 50 * size, base_y - 46 * size),
        ],
        opaque(MARIGOLD),
    )
    canvas.rounded_rect(
        cx - 12 * size,
        base_y - 34 * size,
        cx + 12 * size,
        base_y - 12 * size,
        11 * size,
        opaque(TEAL),
    )


def fan(canvas: Canvas, cx, cy, radius, frame, blade) -> None:
    """A round fan seen from the front: frame, dark well, five blades and a hub."""
    canvas.circle(cx, cy, radius, opaque(frame))
    canvas.circle(cx, cy, radius * 0.84, opaque(mix(frame, COCOA, 0.35)))
    for index in range(5):
        angle = math.radians(index * 72 + 20)
        canvas.circle(
            cx + math.cos(angle) * radius * 0.45,
            cy + math.sin(angle) * radius * 0.45,
            radius * 0.3,
            opaque(blade),
        )
    canvas.circle(cx, cy, radius * 0.22, opaque(frame))


def gpu_works(canvas: Canvas, cx, base_y, size) -> None:
    """Project 3 (upper right): a long workshop shaped like a graphics card, with three fans."""
    ground_shadow(canvas, cx, base_y, 70 * size, 8 * size)
    body = mix(COCOA, SAND, 0.35)
    canvas.rounded_rect(
        cx - 66 * size, base_y - 58 * size, cx + 62 * size, base_y, 8 * size, opaque(body)
    )
    canvas.rounded_rect(
        cx + 30 * size,
        base_y - 58 * size,
        cx + 62 * size,
        base_y,
        8 * size,
        opaque(mix(body, COCOA, 0.12)),
    )
    canvas.rounded_rect(
        cx - 62 * size,
        base_y - 56 * size,
        cx + 58 * size,
        base_y - 48 * size,
        4 * size,
        opaque(AQUA),
    )
    for fan_x in (-40, -6, 28):
        fan(
            canvas,
            cx + fan_x * size,
            base_y - 22 * size,
            15 * size,
            mix(body, PAPER, 0.2),
            mix(AQUA, PAPER, 0.35),
        )
    canvas.rounded_rect(
        cx - 74 * size,
        base_y - 66 * size,
        cx - 64 * size,
        base_y,
        3 * size,
        opaque(mix(PAPER, SAND, 0.4)),
    )
    canvas.rounded_rect(
        cx + 44 * size,
        base_y - 76 * size,
        cx + 54 * size,
        base_y - 56 * size,
        3 * size,
        opaque(mix(SAND, COCOA, 0.25)),
    )


def fan_tower(canvas: Canvas, cx, base_y, size) -> None:
    """A fan on a post, beside the GPU works."""
    ground_shadow(canvas, cx, base_y, 20 * size, 4 * size)
    canvas.rounded_rect(
        cx - 4 * size,
        base_y - 60 * size,
        cx + 4 * size,
        base_y,
        2 * size,
        opaque(mix(COCOA, SAND, 0.4)),
    )
    fan(canvas, cx, base_y - 70 * size, 22 * size, MARIGOLD, mix(MARIGOLD, PAPER, 0.55))


def ram_stick(canvas: Canvas, cx, base_y, height, size, light) -> None:
    """One memory-stick tower, `height` tall before scaling, with a coloured light strip on top."""
    top = base_y - height * size
    ground_shadow(canvas, cx, base_y, 14 * size, 4 * size)
    canvas.rounded_rect(cx - 12 * size, top, cx + 12 * size, base_y, 4 * size, opaque(CORAL))
    canvas.rounded_rect(
        cx + 2 * size, top, cx + 12 * size, base_y, 4 * size, opaque(mix(CORAL, PINK, 0.45))
    )
    canvas.rounded_rect(
        cx - 12 * size, top - 6 * size, cx + 12 * size, top + 2 * size, 3 * size, opaque(light)
    )
    for chip in range(3):
        y = top + 14 * size + chip * 18 * size
        if y < base_y - 8 * size:
            canvas.rounded_rect(
                cx - 7 * size,
                y,
                cx + 7 * size,
                y + 10 * size,
                2 * size,
                opaque(mix(COCOA, CORAL, 0.35)),
            )
    canvas.rounded_rect(
        cx - 12 * size, base_y - 6 * size, cx + 12 * size, base_y, 2 * size, opaque(MARIGOLD)
    )


def memory_row(canvas: Canvas, cx, base_y, size) -> None:
    """Project 2 (lower left): a little row of memory-stick towers."""
    for i, (height, light) in enumerate([(70, AQUA), (86, GREEN), (78, MARIGOLD)]):
        ram_stick(canvas, cx - 34 * size + i * 34 * size, base_y, height, size, light)


def psu_station(canvas: Canvas, cx, base_y, size) -> None:
    """Project 1 (bottom centre): a station shaped like a power supply, with a fan and a lit switch."""
    ground_shadow(canvas, cx, base_y, 66 * size, 8 * size)
    body = mix(COCOA, SAND, 0.42)
    canvas.rounded_rect(
        cx - 58 * size, base_y - 76 * size, cx + 58 * size, base_y, 7 * size, opaque(body)
    )
    canvas.rounded_rect(
        cx + 26 * size,
        base_y - 76 * size,
        cx + 58 * size,
        base_y,
        7 * size,
        opaque(mix(body, COCOA, 0.12)),
    )
    fan(
        canvas,
        cx - 18 * size,
        base_y - 38 * size,
        26 * size,
        mix(body, PAPER, 0.25),
        mix(SAND, PAPER, 0.3),
    )
    canvas.rounded_rect(
        cx + 26 * size,
        base_y - 52 * size,
        cx + 44 * size,
        base_y - 24 * size,
        4 * size,
        opaque(mix(COCOA, body, 0.3)),
    )
    canvas.glow(cx + 35 * size, base_y - 44 * size, 10 * size, GREEN, 120, 5 * size)
    canvas.rounded_rect(
        cx + 29 * size,
        base_y - 50 * size,
        cx + 41 * size,
        base_y - 38 * size,
        3 * size,
        opaque(GREEN),
    )
    for vent in range(3):
        left = cx - 50 * size + vent * 18 * size
        canvas.rounded_rect(
            left,
            base_y - 86 * size,
            cx - 38 * size + vent * 18 * size,
            base_y - 76 * size,
            2 * size,
            opaque(mix(COCOA, body, 0.2)),
        )


def plug_tower(canvas: Canvas, cx, base_y, size) -> None:
    """A giant mains plug on a post, beside the PSU station."""
    ground_shadow(canvas, cx, base_y, 30 * size, 5 * size)
    canvas.rounded_rect(
        cx - 5 * size,
        base_y - 60 * size,
        cx + 5 * size,
        base_y,
        2 * size,
        opaque(mix(COCOA, SAND, 0.45)),
    )
    canvas.rounded_rect(
        cx - 24 * size,
        base_y - 112 * size,
        cx + 24 * size,
        base_y - 58 * size,
        12 * size,
        opaque(MARIGOLD),
    )
    canvas.rounded_rect(
        cx + 6 * size,
        base_y - 112 * size,
        cx + 24 * size,
        base_y - 58 * size,
        12 * size,
        opaque(mix(MARIGOLD, APRICOT, 0.5)),
    )
    for prong_x in (-10, 10):
        canvas.rounded_rect(
            cx + prong_x * size - 3 * size,
            base_y - 132 * size,
            cx + prong_x * size + 3 * size,
            base_y - 110 * size,
            2 * size,
            opaque(mix(PAPER, SAND, 0.3)),
        )
    canvas.circle(cx, base_y - 84 * size, 8 * size, opaque(mix(MARIGOLD, COCOA, 0.25)))


def draw_landmarks(canvas: Canvas) -> None:
    """One landmark per clearing, for the workshop's four projects."""
    chip_temple(canvas, 500, 186, 0.9)
    gpu_works(canvas, 648, 556, 0.92)
    fan_tower(canvas, 556, 512, 0.62)
    memory_row(canvas, 130, 806, 0.95)
    psu_station(canvas, 510, 1110, 0.92)
    plug_tower(canvas, 630, 1096, 0.82)
