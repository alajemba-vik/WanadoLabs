"""Small things drawn all over the island maps: ground shadows, trees and bushes.

Coordinates are map pixels; `base_y` is where a thing stands and `size` scales it.
"""

from art_kit import (
    COCOA,
    DEEP_GREEN,
    GREEN,
    PAPER,
    SAND,
    Canvas,
    mix,
    opaque,
)


def ground_shadow(canvas: Canvas, cx, cy, radius_x, radius_y, alpha=40) -> None:
    """The soft oval shadow under a building or tree."""
    fill = opaque(DEEP_GREEN, alpha)
    canvas.soft_ellipse(cx - radius_x, cy - radius_y, cx + radius_x, cy + radius_y, fill, 3)


def tree(canvas: Canvas, cx, base_y, size, tone=0.0) -> None:
    """A round tree; a higher `tone` is a darker green."""
    ground_shadow(canvas, cx, base_y, 16 * size, 4 * size, 34)
    canvas.rounded_rect(
        cx - 3 * size,
        base_y - 18 * size,
        cx + 3 * size,
        base_y,
        2 * size,
        opaque(mix(COCOA, SAND, 0.45)),
    )
    leaves = mix(GREEN, DEEP_GREEN, 0.35 + tone)
    canvas.circle(cx, base_y - 30 * size, 17 * size, opaque(leaves))
    canvas.circle(cx - 5 * size, base_y - 35 * size, 8 * size, opaque(mix(leaves, PAPER, 0.18)))


def bush(canvas: Canvas, cx, base_y, size, tone=0.0) -> None:
    leaves = opaque(mix(GREEN, DEEP_GREEN, 0.2 + tone))
    canvas.circle(cx - 9 * size, base_y - 7 * size, 8 * size, leaves)
    canvas.circle(cx + 9 * size, base_y - 7 * size, 8 * size, leaves)
    canvas.circle(cx, base_y - 11 * size, 10 * size, leaves)
    canvas.rounded_rect(cx - 17 * size, base_y - 8 * size, cx + 17 * size, base_y, 4 * size, leaves)
