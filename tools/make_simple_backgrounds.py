"""Generate the four minimalist page backdrops and their frosted-glass maps.

Run with the bundled Python runtime. All output is deterministic; the small
amount of grain is fixed-seed so APK hashes stay stable between builds.
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "res" / "drawable-nodpi"
SHEET = ROOT / "docs" / "simple-backgrounds-preview.png"
PREVIEW = ROOT / "docs" / "simple-backgrounds"

PORTRAIT = (1260, 2800)
LANDSCAPE = (2800, 1260)


def rgb(value):
    value = value.lstrip("#")
    return np.array([int(value[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.float32)


def grid(w, h):
    y, x = np.ogrid[0:h, 0:w]
    return x.astype(np.float32), y.astype(np.float32), float(w), float(h)


def radial_glow(canvas, cx, cy, rx, ry, color, strength, aspect=2.2):
    h, w = canvas.shape[:2]
    y, x = np.ogrid[0:h, 0:w]
    nx = (x.astype(np.float32) - w * cx) / (w * rx)
    ny = (y.astype(np.float32) - h * cy) / (h * ry)
    falloff = np.exp(-(nx * nx + ny * ny) * aspect)
    canvas += falloff[:, :, None] * rgb(color) * strength
    return canvas


def vertical_base(w, h, top, bottom):
    y = np.linspace(0.0, 1.0, h, dtype=np.float32)[:, None, None]
    top_c = rgb(top)[None, None, :]
    bottom_c = rgb(bottom)[None, None, :]
    base = top_c * (1.0 - y) + bottom_c * y
    return np.broadcast_to(base, (h, w, 3)).copy()


def add_arc(canvas, box, start, end, width, color, alpha, blur):
    h, w = canvas.shape[:2]
    scale = 2
    overlay = Image.new("L", (w * scale, h * scale), 0)
    draw = ImageDraw.Draw(overlay)
    coords = [int(v * scale) for v in box]
    draw.arc(coords, start, end, fill=255, width=max(1, int(width * scale)))
    overlay = overlay.resize((w, h), Image.Resampling.LANCZOS)
    overlay = overlay.filter(ImageFilter.GaussianBlur(blur))
    mask = np.asarray(overlay, dtype=np.float32) / 255.0 * alpha
    canvas += mask[:, :, None] * rgb(color)
    return canvas


def add_dots(canvas, spacing, radius, color, alpha, x_fade=0.0, fade_width=0.0):
    h, w = canvas.shape[:2]
    yy, xx = np.ogrid[0:h, 0:w]
    cx = np.round(xx / spacing) * spacing
    cy = np.round(yy / spacing) * spacing
    inside = ((xx - cx) ** 2 + (yy - cy) ** 2) <= (radius * radius)
    if fade_width > 0:
        # A faint diagonal field makes the regular grid feel less mechanical.
        nx = xx / float(w)
        ny = yy / float(h)
        field = np.clip(1.0 - np.abs((nx * 0.72 + ny * 0.28) - x_fade) / fade_width, 0.0, 1.0)
        strength = alpha * (0.35 + 0.65 * field)
    else:
        strength = np.full((h, w), alpha, dtype=np.float32)
    mask = np.where(inside, strength, 0.0).astype(np.float32)
    canvas = canvas * (1.0 - mask[:, :, None]) + rgb(color) * mask[:, :, None]
    return canvas


def add_vignette(canvas, strength):
    h, w = canvas.shape[:2]
    yy, xx = np.ogrid[0:h, 0:w]
    nx = (xx.astype(np.float32) - w * 0.5) / (w * 0.5)
    ny = (yy.astype(np.float32) - h * 0.5) / (h * 0.5)
    falloff = np.clip((nx * nx + ny * ny) * 0.32, 0.0, 1.0)
    canvas *= (1.0 - falloff[:, :, None] * strength)
    return canvas


def add_grain(canvas, amount):
    h, w = canvas.shape[:2]
    rng = np.random.default_rng(203 + w + h)
    noise = rng.normal(0.0, amount, (h, w, 1)).astype(np.float32)
    return canvas + noise


def scene(theme, width, height, landscape):
    w, h = width, height
    if theme == "white":
        canvas = vertical_base(w, h, "#F7F8FB", "#C9D5E6")
        radial_glow(canvas, 0.16, 0.16, 0.72, 0.30, "#D7E2F6", 0.32)
        radial_glow(canvas, 0.90, 0.10, 0.52, 0.26, "#F1D6CA", 0.26)
        radial_glow(canvas, 0.50, 0.56, 0.62, 0.34, "#FFFFFF", 0.08)
        radial_glow(canvas, 0.28, 0.94, 0.80, 0.30, "#9DB4D4", 0.30)
        add_arc(canvas, (w * 0.08, h * 0.30, w * 1.20, h * 0.86),
                196, 360, max(2, w * 0.0032), "#FFFFFF", 0.50, w * 0.004)
        add_arc(canvas, (w * -0.12, h * 0.40, w * 0.92, h * 0.92),
                160, 330, max(2, w * 0.0028), "#7F97BB", 0.44, w * 0.006)
        canvas = add_dots(canvas, max(38, round(w / 30)), max(1.1, w / 1000),
                          "#5F7190", 0.24, x_fade=0.42, fade_width=0.46)
        canvas = add_vignette(canvas, 0.15)
        grain = 2.0
    elif theme == "silver":
        canvas = vertical_base(w, h, "#747985", "#B8BCC7")
        radial_glow(canvas, 0.78, 0.14, 0.64, 0.30, "#AEBBD6", 0.35)
        radial_glow(canvas, 0.12, 0.20, 0.48, 0.27, "#8E9AB5", 0.30)
        radial_glow(canvas, 0.78, 0.94, 0.78, 0.33, "#E3B39F", 0.38)
        radial_glow(canvas, 0.22, 0.76, 0.52, 0.23, "#D7C5CC", 0.24)
        add_arc(canvas, (w * -0.10, h * 0.36, w * 1.12, h * 0.90),
                205, 350, max(2, w * 0.0036), "#FFFFFF", 0.42, w * 0.006)
        add_arc(canvas, (w * 0.20, h * 0.48, w * 1.36, h * 1.02),
                170, 315, max(2, w * 0.0030), "#3F4555", 0.32, w * 0.008)
        canvas = add_dots(canvas, max(40, round(w / 28)), max(1.1, w / 1000),
                          "#F6F7FA", 0.16, x_fade=0.60, fade_width=0.40)
        canvas = add_vignette(canvas, 0.17)
        grain = 2.2
    elif theme == "gray":
        canvas = vertical_base(w, h, "#0D0F14", "#272C38")
        radial_glow(canvas, 0.24, 0.16, 0.70, 0.28, "#2F4264", 0.66)
        radial_glow(canvas, 0.92, 0.30, 0.50, 0.26, "#443B54", 0.46)
        radial_glow(canvas, 0.50, 0.84, 0.76, 0.32, "#253B58", 0.52)
        radial_glow(canvas, 0.28, 0.98, 0.46, 0.18, "#5A3349", 0.30)
        add_arc(canvas, (w * -0.10, h * 0.34, w * 1.18, h * 0.94),
                200, 356, max(2, w * 0.0034), "#B9C8E6", 0.24, w * 0.007)
        add_arc(canvas, (w * 0.14, h * 0.48, w * 1.30, h * 1.04),
                170, 310, max(2, w * 0.0028), "#0A0C10", 0.58, w * 0.007)
        canvas = add_dots(canvas, max(44, round(w / 26)), max(1.15, w / 980),
                          "#C5D2EA", 0.13, x_fade=0.42, fade_width=0.38)
        canvas = add_vignette(canvas, 0.28)
        grain = 1.8
    else:
        # True near-black theme: the base stays almost pure black and only very
        # faint charcoal glows/arcs keep it from looking like a flat patch.
        canvas = vertical_base(w, h, "#010102", "#07080A")
        radial_glow(canvas, 0.20, 0.14, 0.62, 0.26, "#101216", 0.36)
        radial_glow(canvas, 0.88, 0.24, 0.46, 0.24, "#0D0E11", 0.28)
        radial_glow(canvas, 0.50, 0.86, 0.72, 0.30, "#0C0D10", 0.30)
        add_arc(canvas, (w * -0.10, h * 0.34, w * 1.18, h * 0.94),
                200, 356, max(2, w * 0.0030), "#2E3036", 0.20, w * 0.008)
        add_arc(canvas, (w * 0.14, h * 0.48, w * 1.30, h * 1.04),
                170, 310, max(2, w * 0.0026), "#000000", 0.72, w * 0.008)
        canvas = add_dots(canvas, max(46, round(w / 26)), max(1.0, w / 1050),
                          "#2A2C31", 0.15, x_fade=0.42, fade_width=0.34)
        canvas = add_vignette(canvas, 0.36)
        grain = 1.0
    canvas = add_grain(canvas, grain)
    return Image.fromarray(np.clip(canvas, 0.0, 255.0).astype(np.uint8), "RGB")


def save_glass(path, image, strength):
    small = image.resize((360, 800) if image.height > image.width else (800, 360),
                         Image.Resampling.LANCZOS)
    small = small.filter(ImageFilter.GaussianBlur(10 if image.height > image.width else 6))
    arr = np.asarray(small, dtype=np.float32)
    arr = arr * (1.0 - strength) + 255.0 * strength
    Image.fromarray(np.clip(arr, 0.0, 255.0).astype(np.uint8), "RGB").save(
        path, quality=91, subsampling=0, optimize=True)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    PREVIEW.mkdir(parents=True, exist_ok=True)
    previews = []
    sizes = []
    for theme, glass_light in (("white", 0.06), ("silver", 0.10),
                               ("gray", 0.28), ("black", 0.32)):
        for landscape, size, suffix in ((False, PORTRAIT, ""), (True, LANDSCAPE, "_land")):
            image = scene(theme, size[0], size[1], landscape)
            path = OUT / f"bg_simple_{theme}{suffix}.jpg"
            image.save(path, quality=93, subsampling=0, optimize=True)
            save_glass(OUT / f"bg_simple_{theme}_glass{suffix}.jpg", image, glass_light)
            sizes.append((path.name, path.stat().st_size))
            if not landscape:
                previews.append(image)
    # Four-up contact sheet for visual review.
    thumb_w, thumb_h = 420, 933
    sheet = Image.new("RGB", (thumb_w * 4 + 60, thumb_h + 48), "#2A2A2E")
    for i, image in enumerate(previews):
        thumb = image.resize((thumb_w, thumb_h), Image.Resampling.LANCZOS)
        sheet.paste(thumb, (12 + i * (thumb_w + 12), 24))
    sheet.save(SHEET, quality=92, optimize=True)
    for name, size in sizes:
        print(name, size)
    print("sheet", SHEET)


if __name__ == "__main__":
    main()
