"""Builds the Electronics hero's table layers from its finished scene.

While the parts drop in, the hero used to show them on bare paper and only switched to the
finished scene (lilac table, shadows) as the leads appeared, so the table popped in with the leads.
These layers let the table and each part's shadow arrive with the part that casts it:
- table.webp: the scene with every part taken out; around the battery, plain table.
- battery-shadow.webp: the table around the battery as the scene has it, shadow and all.
Drawn in that order under the parts, they add up to the scene's table.
Run from the repository root (needs Pillow, NumPy and SciPy): python3 tools/make_hero_table.py
"""

from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage, sparse
from scipy.sparse.linalg import splu

HERO = Path("shared/src/commonMain/composeResources/files/illustrations/electronics-hero")
PARTS = ("board", "led", "resistor", "battery")
# Grown past each part's outline so its anti-aliased edge leaves no rim on the table.
EDGE_GROWTH_PX = 2
# How far round a part to look for its own colours that its picture leaves out of its outline.
STRAY_REACH_PX = 12
# How far the battery's shadow reaches across the table, and how softly its zone ends.
BATTERY_SHADOW_REACH_PX = 110
BATTERY_SHADOW_FEATHER_PX = 12.0


def load(name: str) -> np.ndarray:
    return np.asarray(Image.open(HERO / f"{name}.webp").convert("RGBA"), dtype=np.float64) / 255


def save(pixels: np.ndarray, name: str) -> None:
    """Saves straight-alpha [pixels] from premultiplied ones."""
    alpha = np.clip(pixels[..., 3:], 0, 1)
    colour = pixels[..., :3] / np.maximum(alpha, 1e-6)
    image = np.uint8(np.clip(np.concatenate([colour, alpha], axis=-1), 0, 1) * 255 + 0.5)
    Image.fromarray(image, "RGBA").save(HERO / f"{name}.webp", "WEBP", quality=90)


def covered(*parts: str) -> np.ndarray:
    return np.max([load(part)[..., 3] for part in parts], axis=0) > 0


def is_table_colour(scene: np.ndarray) -> np.ndarray:
    """Lilac, lit or shaded: blue over red over green, as the table is everywhere."""
    red, green, blue = scene[..., 0], scene[..., 1], scene[..., 2]
    return (blue > red) & (red > green)


def parts_hole(scene: np.ndarray) -> np.ndarray:
    """Every part's outline, plus any of a part's colours just outside it."""
    outline = covered(*PARTS)
    near = ndimage.binary_dilation(outline, iterations=STRAY_REACH_PX)
    stray = near & ~is_table_colour(scene) & (scene[..., 3] > 0.5)
    return ndimage.binary_dilation(outline | stray, iterations=EDGE_GROWTH_PX)


def harmonic_fill(image: np.ndarray, hole: np.ndarray) -> np.ndarray:
    """Fills [hole] with the smoothest surface that meets the table at its edge (Laplace)."""
    height, width = hole.shape
    index = -np.ones(hole.shape, dtype=np.int64)
    index[hole] = np.arange(hole.sum())
    rows, cols, values = [], [], []
    rhs = np.zeros((hole.sum(), image.shape[-1]))
    for y, x in zip(*np.nonzero(hole)):
        row = index[y, x]
        rows.append(row), cols.append(row), values.append(4.0)
        for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
            ny, nx = min(max(ny, 0), height - 1), min(max(nx, 0), width - 1)
            if hole[ny, nx]:
                rows.append(row), cols.append(index[ny, nx]), values.append(-1.0)
            else:
                rhs[row] += image[ny, nx]
    solver = splu(sparse.csc_matrix((values, (rows, cols)), shape=(len(rhs), len(rhs))))
    filled = image.copy()
    filled[hole] = np.column_stack([solver.solve(rhs[:, c]) for c in range(rhs.shape[1])])
    return filled


def plain_table(scene: np.ndarray, hole: np.ndarray) -> np.ndarray:
    """The table's colour where nothing shades it: the median of its lightest quarter."""
    opaque = (scene[..., 3] > 0.99) & ~hole
    lightness = scene[..., :3].sum(axis=-1)
    lit = opaque & (lightness >= np.percentile(lightness[opaque], 75))
    return np.median(scene[lit][:, :3], axis=0)


def battery_zone(scene: np.ndarray) -> np.ndarray:
    """0 to 1: how much of a pixel's table is the battery's shadow; soft edged, opaque table only."""
    reach = ndimage.binary_dilation(covered("battery"), iterations=BATTERY_SHADOW_REACH_PX)
    zone = ndimage.gaussian_filter(reach.astype(np.float64), BATTERY_SHADOW_FEATHER_PX)
    return zone * (scene[..., 3] > 0.99)


def main() -> None:
    scene = load("scene")
    premultiplied = np.concatenate([scene[..., :3] * scene[..., 3:], scene[..., 3:]], axis=-1)
    hole = parts_hole(scene)
    table = harmonic_fill(premultiplied, hole)
    zone = battery_zone(scene)[..., None]
    plain = np.concatenate([plain_table(scene, hole), [1.0]])
    save(table * (1 - zone) + plain * zone, "table")
    save(table * (zone > 0), "battery-shadow")


if __name__ == "__main__":
    main()
