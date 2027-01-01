#!/usr/bin/env python3
"""Prepare the page background from artwork/home-source.jpg.

The page shows the illustration as a full-screen cover image (the app picks the
crop focus in CoverImageView so the character stays visible). The full source
resolution and quality are kept.
"""
import shutil
from pathlib import Path
from PIL import Image, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "artwork" / "home-source.jpg"
TERMINAL_SOURCE = ROOT / "artwork" / "terminal-source.jpg"
PERMISSION_SOURCE = ROOT / "artwork" / "permission-source.jpg"
SETTINGS_SOURCE = ROOT / "artwork" / "settings-source.jpg"


def save_glass(source_path: Path, output_name: str) -> None:
    with Image.open(source_path) as source_image:
        image = source_image.convert("RGB")
    glass_width = 720
    glass = image.resize(
        (glass_width, round(image.height * glass_width / image.width)),
        Image.Resampling.LANCZOS,
    ).filter(ImageFilter.GaussianBlur(radius=26))
    glass.save(
        ROOT / "res" / "drawable-nodpi" / output_name,
        "JPEG",
        quality=82,
        optimize=True,
        progressive=True,
    )


def main() -> None:
    with Image.open(SOURCE) as source:
        size = source.size

    out_dir = ROOT / "res" / "drawable-nodpi"
    out_dir.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(SOURCE, out_dir / "page_bg.jpg")

    # Frothy backdrop used inside the liquid-glass navigation bar. It is the
    # same artwork, strongly blurred, aligned to the page by LiquidGlassView.
    save_glass(SOURCE, "page_bg_glass.jpg")
    if TERMINAL_SOURCE.exists():
        save_glass(TERMINAL_SOURCE, "page_terminal_bg_glass.jpg")
    if PERMISSION_SOURCE.exists():
        save_glass(PERMISSION_SOURCE, "page_permission_bg_glass.jpg")
    if SETTINGS_SOURCE.exists():
        save_glass(SETTINGS_SOURCE, "page_settings_bg_glass.jpg")

    docs = ROOT / "docs"
    docs.mkdir(exist_ok=True)
    shutil.copyfile(SOURCE, docs / "background.jpg")
    print("background copied", size)


if __name__ == "__main__":
    main()
