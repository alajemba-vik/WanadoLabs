#!/usr/bin/env python3
"""Draws a workshop's island map (768×1376): sky, sea, rolling land, a winding road with four
clearings, trees, and one landmark per clearing for the workshop's four projects.

Usage:  python3 tools/make_world_map.py OUT.png [electronics|hardware]
The results are assets/map/world_map.png (electronics) and assets/map/world_map_hardware.png.
"""

import argparse
import math

import map_electronics
import map_hardware
from art_kit import (
    APRICOT,
    AQUA,
    COCOA,
    CREAM,
    GREEN,
    MARIGOLD,
    PAPER,
    SAND,
    Canvas,
    mix,
    opaque,
)
from map_scenery import bush, tree

WIDTH, HEIGHT, SCALE = 768, 1376, 3

SKY_HEIGHT = 300
SEA_TOP = 205

# The four clearings along the road, from the first project (bottom) to the last (top).
CLEARINGS = [(384, 1142), (230, 839), (538, 578), (384, 220)]
CLEARING_RADIUS = 0.06 * WIDTH  # 12% of the width across
ROAD_CONTROL_POINTS = [
    (384, 1420), (384, 1380), (402, 1268), CLEARINGS[0], (296, 1000), CLEARINGS[1],
    (300, 712), CLEARINGS[2], (468, 450), (420, 330), CLEARINGS[3], (384, 160),
]  # fmt: skip
ROAD_EDGE = mix(SAND, COCOA, 0.10)
ROAD_SURFACE = SAND


def bump(x, centre, width) -> float:
    """A Gaussian bump: 1 at `centre`, falling towards 0 about `width` away."""
    return math.exp(-(((x - centre) / width) ** 2))


def catmull_rom(points, samples_per_segment=60) -> list[tuple[float, float]]:
    """A smooth curve through `points` (the first and last only steer the ends)."""

    def blend(a0, a1, a2, a3, t):
        """One coordinate of a Catmull-Rom segment from a1 (t = 0) to a2 (t = 1)."""
        t2, t3 = t * t, t * t * t
        return 0.5 * (
            (2 * a1)
            + (-a0 + a2) * t
            + (2 * a0 - 5 * a1 + 4 * a2 - a3) * t2
            + (-a0 + 3 * a1 - 3 * a2 + a3) * t3
        )

    curve = []
    for i in range(1, len(points) - 2):
        p0, p1, p2, p3 = points[i - 1], points[i], points[i + 1], points[i + 2]
        for k in range(samples_per_segment):
            t = k / samples_per_segment
            curve.append(tuple(blend(p0[j], p1[j], p2[j], p3[j], t) for j in range(2)))
    return curve


# ---------------------------------------------------------------- landscape


def cloud(canvas: Canvas, cx, cy, size) -> None:
    fill = opaque(PAPER)
    canvas.circle(cx - 22 * size, cy + 4 * size, 15 * size, fill)
    canvas.circle(cx, cy - 6 * size, 20 * size, fill)
    canvas.circle(cx + 22 * size, cy + 3 * size, 14 * size, fill)
    canvas.rounded_rect(cx - 36 * size, cy, cx + 36 * size, cy + 18 * size, 9 * size, fill)


def sky(canvas: Canvas) -> None:
    """A gradient from paper to a warm cream, the sun and two clouds."""
    for y in range(0, SKY_HEIGHT):
        colour = mix(PAPER, mix(CREAM, APRICOT, 0.18), y / SKY_HEIGHT)
        canvas.rect(0, y, WIDTH, y + 1, opaque(colour))
    canvas.glow(590, 92, 40, MARIGOLD, 150, 18)
    canvas.circle(590, 92, 30, opaque(mix(MARIGOLD, PAPER, 0.35)))
    cloud(canvas, 175, 92, 1.0)
    cloud(canvas, 450, 58, 0.7)


def land_band(canvas: Canvas, top_edge, colour) -> None:
    """Fills from the curve `top_edge(x)` down to the bottom of the map."""
    points = [(0, HEIGHT)] + [(x, top_edge(x)) for x in range(0, WIDTH + 1, 4)] + [(WIDTH, HEIGHT)]
    canvas.polygon(points, opaque(colour))


def sea_and_land(canvas: Canvas) -> None:
    """The sea, a lighter horizon line, then five bands of land, paler the further away."""
    canvas.rect(0, SEA_TOP, WIDTH, HEIGHT, opaque(mix(AQUA, PAPER, 0.55)))
    canvas.rect(0, 212, WIDTH, 216, opaque(mix(AQUA, PAPER, 0.75)))
    land_band(
        canvas,
        lambda x: 236 - 104 * bump(x, 410, 230) + 4 * math.sin(x / 40),
        mix(GREEN, PAPER, 0.62),
    )  # far island hill
    land_band(
        canvas,
        lambda x: 420 + 18 * math.sin(x / 95 + 1) - 40 * bump(x, 640, 140),
        mix(GREEN, PAPER, 0.52),
    )
    land_band(
        canvas,
        lambda x: 690 + 22 * math.sin(x / 120 + 2.2) - 34 * bump(x, 120, 150),
        mix(GREEN, PAPER, 0.44),
    )
    land_band(canvas, lambda x: 975 + 20 * math.sin(x / 110 + 0.4), mix(GREEN, PAPER, 0.37))
    land_band(canvas, lambda x: 1235 + 18 * math.sin(x / 90 + 3.0), mix(GREEN, PAPER, 0.30))


def road_width(y) -> float:
    """Wider towards the bottom, so the road seems to come towards the viewer."""
    return 22 + 26 * (y / HEIGHT)


def road(canvas: Canvas) -> None:
    """The road from the bottom edge up to the last clearing, then the four clearings."""
    last_clearing_y = CLEARINGS[-1][1]
    path = [
        point for point in catmull_rom(ROAD_CONTROL_POINTS, 120) if point[1] >= last_clearing_y - 1
    ]
    for x, y in path:
        canvas.circle(x, y, road_width(y) / 2 + 3, opaque(ROAD_EDGE))
    for x, y in path:
        canvas.circle(x, y, road_width(y) / 2, opaque(ROAD_SURFACE))
    for cx, cy in CLEARINGS:
        canvas.circle(cx, cy, CLEARING_RADIUS + 3, opaque(ROAD_EDGE))
        canvas.circle(cx, cy, CLEARING_RADIUS, opaque(mix(SAND, PAPER, 0.25)))


def scenery(canvas: Canvas) -> None:
    """Trees and bushes, as (x, base y, size); far ones are smaller."""
    for cx, base_y, size in [
        (110, 236, 0.55),
        (138, 242, 0.45),
        (660, 250, 0.55),
        (690, 262, 0.5),
        (250, 196, 0.45),
    ]:
        tree(canvas, cx, base_y, size, 0.1)
    for cx, base_y, size in [
        (80, 470, 0.75),
        (705, 640, 0.7),
        (95, 930, 0.8),
        (690, 905, 0.85),
        (300, 1210, 0.9),
        (650, 1280, 0.95),
        (95, 1265, 0.95),
        (680, 760, 0.7),
    ]:
        tree(canvas, cx, base_y, size)
    for cx, base_y, size in [
        (300, 400, 0.6),
        (190, 610, 0.7),
        (440, 780, 0.7),
        (600, 1000, 0.8),
        (150, 1080, 0.85),
        (500, 1330, 0.9),
        (250, 1330, 0.8),
        (640, 820, 0.7),
    ]:
        bush(canvas, cx, base_y, size)


LANDMARKS = {"electronics": map_electronics.draw_landmarks, "hardware": map_hardware.draw_landmarks}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("out", help="where to save the PNG")
    parser.add_argument(
        "theme",
        nargs="?",
        choices=LANDMARKS,
        default="electronics",
        help="which workshop's landmarks to draw",
    )
    args = parser.parse_args()
    canvas = Canvas(WIDTH, HEIGHT, SCALE, opaque(PAPER))
    sky(canvas)
    sea_and_land(canvas)
    road(canvas)
    scenery(canvas)
    LANDMARKS[args.theme](canvas)
    canvas.save(args.out)
    print("saved", args.out)


if __name__ == "__main__":
    main()
