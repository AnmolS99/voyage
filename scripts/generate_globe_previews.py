#!/usr/bin/env python3
"""Generate shared/data/globe-previews/, the mini globes in Settings.

One per Earth texture, lit as shared/shaders/globe.glsl does and turned to the
pose the apps' large preview opens in (iOS GlobePreviewPose, Android
GlobePreviewMotion), so the still and the live globe line up. Run it again
after changing an Earth texture.

Usage:  python3 scripts/generate_globe_previews.py      (needs Pillow)
"""

from __future__ import annotations

import math
from pathlib import Path

from PIL import Image

DATA = Path(__file__).resolve().parent.parent / "shared" / "data"
OUTPUT = DATA / "globe-previews"
STYLES = {
    "stylized": "stylized_earth_texture.jpg",
    "natural": "natural_earth_texture.jpg",
    "realistic": "earth_texture.jpg",
    "antique": "antique_earth_texture.jpg",
}

SIZE = 480
SUPERSAMPLE = 2
TEXTURE_SIZE = (2048, 1024)
LATITUDE, LONGITUDE = math.radians(20), math.radians(15)
VIEW_RADIUS = 1.02
SUN = tuple(axis / math.sqrt(6) for axis in (1, 1, 2))


def to_linear(channel: float) -> float:
    return channel / 12.92 if channel < 0.04045 else ((channel + 0.055) / 1.055) ** 2.4


def to_srgb(channel: float) -> float:
    return channel * 12.92 if channel < 0.0031308 else 1.055 * channel ** (1 / 2.4) - 0.055


LINEAR = [to_linear(value / 255) for value in range(256)]
SRGB = [round(255 * to_srgb(value / 4095)) for value in range(4096)]


def render(texture: Image.Image) -> Image.Image:
    width, height = texture.size
    texels = texture.load()
    side = SIZE * SUPERSAMPLE
    globe = Image.new("RGBA", (side, side))
    pixels = globe.load()
    sin_lat, cos_lat = math.sin(LATITUDE), math.cos(LATITUDE)
    for row in range(side):
        y = (1 - 2 * (row + 0.5) / side) * VIEW_RADIUS
        for column in range(side):
            x = (2 * (column + 0.5) / side - 1) * VIEW_RADIUS
            if x * x + y * y > 1:
                continue
            z = math.sqrt(1 - x * x - y * y)
            light = 0.08 + 0.8 * max(0.0, x * SUN[0] + y * SUN[1] + z * SUN[2])
            north = y * cos_lat + z * sin_lat
            toward = z * cos_lat - y * sin_lat
            u = ((math.atan2(x, toward) + LONGITUDE) / math.tau + 0.5) % 1
            v = 0.5 - math.asin(max(-1.0, min(1.0, north))) / math.pi
            texel = texels[int(u * width) % width, min(height - 1, int(v * height))]
            pixels[column, row] = (*(SRGB[round(LINEAR[c] * light * 4095)] for c in texel), 255)
    return globe.resize((SIZE, SIZE), Image.Resampling.LANCZOS)


def main() -> None:
    Image.MAX_IMAGE_PIXELS = None
    OUTPUT.mkdir(exist_ok=True)
    for style, name in STYLES.items():
        with Image.open(DATA / "textures" / name) as source:
            texture = source.convert("RGB").resize(TEXTURE_SIZE, Image.Resampling.LANCZOS)
        target = OUTPUT / f"{style}.webp"
        render(texture).save(target, quality=85, method=6)
        print(f"{target.name}: {target.stat().st_size / 1024:.0f} KB")


if __name__ == "__main__":
    main()
