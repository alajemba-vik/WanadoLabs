"""Drawing helpers shared by make_world_map.py and make_hardware_cover.py.

Both draw flat vector art with Pillow at a multiple of the final size and scale it down at the end,
which gives smooth edges. Coordinates passed to `Canvas` are in final-size pixels.
"""

from PIL import Image, ImageDraw, ImageFilter

RGB = tuple[int, int, int]
RGBA = tuple[int, int, int, int]


def hex_rgb(hex_colour: str) -> RGB:
    """'F27E68' (with or without '#') → (242, 126, 104)."""
    digits = hex_colour.lstrip("#")
    return tuple(int(digits[i : i + 2], 16) for i in (0, 2, 4))


def opaque(colour: RGB, alpha: int = 255) -> RGBA:
    return (*colour, alpha)


def mix(colour_a: RGB, colour_b: RGB, amount: float) -> RGB:
    """`amount` of the way from colour_a to colour_b."""
    return tuple(round(colour_a[i] + (colour_b[i] - colour_a[i]) * amount) for i in range(3))


# The illustration palette, shared by the covers and the maps so the art looks like one set.
CREAM = hex_rgb("FFF0C8")
PAPER = hex_rgb("FFF8DF")
SAND = hex_rgb("F6E3B7")
GREEN = hex_rgb("78C79B")
DEEP_GREEN = hex_rgb("347A55")
AQUA = hex_rgb("35BDB9")
TEAL = hex_rgb("117773")
CORAL = hex_rgb("F27E68")
MARIGOLD = hex_rgb("F6C94C")
APRICOT = hex_rgb("FFA85C")
PINK = hex_rgb("F47D9C")
COCOA = hex_rgb("40372E")

TRANSPARENT = (0, 0, 0, 0)


class Canvas:
    """An RGBA image drawn at `scale` times its final size."""

    def __init__(self, width: int, height: int, scale: int, background: RGBA):
        self.width = width
        self.height = height
        self.scale = scale
        self.image = Image.new("RGBA", (width * scale, height * scale), background)
        self.draw = ImageDraw.Draw(self.image)

    def box(self, x0, y0, x1, y1) -> list[float]:
        return [x0 * self.scale, y0 * self.scale, x1 * self.scale, y1 * self.scale]

    def point(self, x, y) -> tuple[float, float]:
        return (x * self.scale, y * self.scale)

    def circle(self, cx, cy, radius, fill: RGBA) -> None:
        self.draw.ellipse(self.box(cx - radius, cy - radius, cx + radius, cy + radius), fill=fill)

    def rect(self, x0, y0, x1, y1, fill: RGBA) -> None:
        self.draw.rectangle(self.box(x0, y0, x1, y1), fill=fill)

    def rounded_rect(self, x0, y0, x1, y1, radius, fill: RGBA) -> None:
        self.draw.rounded_rectangle(self.box(x0, y0, x1, y1), radius=radius * self.scale, fill=fill)

    def polygon(self, points, fill: RGBA) -> None:
        self.draw.polygon([self.point(x, y) for x, y in points], fill=fill)

    def line(self, points, fill: RGBA, width, joint: str | None = None) -> None:
        self.draw.line(
            [self.point(x, y) for x, y in points],
            fill=fill,
            width=int(width * self.scale),
            joint=joint,
        )

    def capped_line(self, points, fill: RGBA, width) -> None:
        """A line with round ends."""
        self.line(points, fill, width)
        for x, y in (points[0], points[-1]):
            self.circle(x, y, width / 2, fill)

    def new_layer(self) -> tuple[Image.Image, ImageDraw.ImageDraw]:
        """A transparent layer the size of the canvas, and a pen for it."""
        layer = Image.new("RGBA", self.image.size, TRANSPARENT)
        return layer, ImageDraw.Draw(layer)

    def composite(self, layer: Image.Image) -> None:
        """Lays `layer` over the canvas. The pen is renewed because the image is a new object."""
        self.image = Image.alpha_composite(self.image, layer)
        self.draw = ImageDraw.Draw(self.image)

    def soft_ellipse(self, x0, y0, x1, y1, fill: RGBA, blur) -> None:
        """A blurred ellipse: a glow or a ground shadow."""
        layer, pen = self.new_layer()
        pen.ellipse(self.box(x0, y0, x1, y1), fill=fill)
        self.composite(layer.filter(ImageFilter.GaussianBlur(blur * self.scale)))

    def glow(self, cx, cy, radius, colour: RGB, alpha: int, blur) -> None:
        """A soft round light of `colour`, `alpha` strong at its centre."""
        self.soft_ellipse(
            cx - radius, cy - radius, cx + radius, cy + radius, opaque(colour, alpha), blur
        )

    def soft_rounded_rect(self, x0, y0, x1, y1, radius, fill: RGBA, blur) -> None:
        """A blurred rounded rectangle: a drop shadow."""
        layer, pen = self.new_layer()
        pen.rounded_rectangle(self.box(x0, y0, x1, y1), radius=radius * self.scale, fill=fill)
        self.composite(layer.filter(ImageFilter.GaussianBlur(blur * self.scale)))

    def save(self, path: str) -> None:
        """Scales down to the final size and saves an RGB PNG."""
        final = self.image.convert("RGB").resize((self.width, self.height), Image.LANCZOS)
        final.save(path, optimize=True)
