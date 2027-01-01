#!/usr/bin/env python3
"""Generate white-background launcher icons from artwork/icon-source.jpg.

The app icon, the notification fallback and the in-app avatar all keep the
previous white background again; no transparent icon variants are generated.
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "artwork" / "icon-source.jpg"

LEGACY_SIZES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}
ADAPTIVE_SIZES = {
    "mdpi": 108,
    "hdpi": 162,
    "xhdpi": 216,
    "xxhdpi": 324,
    "xxxhdpi": 432,
}
VISIBLE_DP = 72.0  # visible adaptive area (108dp canvas)


def rounded_icon(img: Image.Image, size: int, radius_ratio: float = 0.22) -> Image.Image:
    """Full-bleed portrait with rounded corners, supersampled for clean edges."""
    ss = 4
    big = size * ss
    resized = img.resize((big, big), Image.Resampling.LANCZOS).convert("RGBA")
    mask = Image.new("L", (big, big), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, big - 1, big - 1],
        radius=int(big * radius_ratio),
        fill=255,
    )
    resized.putalpha(mask)
    return resized.resize((size, size), Image.Resampling.LANCZOS)


def adaptive_foreground(source: Image.Image, size: int) -> Image.Image:
    """The complete white-backed square portrait at the visible 72dp area."""
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    side = int(round(VISIBLE_DP / 108.0 * size))
    portrait = source.resize((side, side), Image.Resampling.LANCZOS).convert("RGBA")
    offset = (size - side) // 2
    canvas.alpha_composite(portrait, (offset, offset))
    return canvas


def main() -> None:
    source = Image.open(SOURCE).convert("RGB")

    # Legacy (Android 7.x) icons: rounded white card.
    for density, size in LEGACY_SIZES.items():
        out = ROOT / "res" / f"mipmap-{density}" / "ic_launcher.png"
        rounded_icon(source, size).save(out, "PNG")

    # Adaptive icon layers (Android 8+): white background + portrait.
    for density, size in ADAPTIVE_SIZES.items():
        folder = ROOT / "res" / f"mipmap-{density}"
        Image.new("RGB", (size, size), (255, 255, 255)).save(
            folder / "ic_launcher_background.png", "PNG"
        )
        adaptive_foreground(source, size).save(
            folder / "ic_launcher_foreground.png", "PNG"
        )

    # Documentation previews.
    docs = ROOT / "docs"
    docs.mkdir(exist_ok=True)
    source.resize((512, 512), Image.Resampling.LANCZOS).save(
        docs / "icon-legacy-512.png", "PNG"
    )
    highest = max(ADAPTIVE_SIZES.values())
    composite = Image.new("RGBA", (highest, highest), (255, 255, 255, 255))
    composite.alpha_composite(adaptive_foreground(source, highest))
    visible = int(round(VISIBLE_DP / 108.0 * highest))
    circle = Image.new("L", (highest, highest), 0)
    start = (highest - visible) // 2
    ImageDraw.Draw(circle).ellipse(
        (start, start, start + visible - 1, start + visible - 1), fill=255
    )
    preview = Image.new("RGBA", (highest, highest), (0, 0, 0, 0))
    preview.paste(composite, (0, 0), circle)
    preview.resize((512, 512), Image.Resampling.LANCZOS).save(
        docs / "icon-preview-512.png", "PNG"
    )
    print("white-background launcher icons generated")


if __name__ == "__main__":
    main()
