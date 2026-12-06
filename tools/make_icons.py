#!/usr/bin/env python3
"""Kash Moni Radar - icon pipeline.

Takes the master art (assets/icon/icon-master-1024.png) and produces:
  assets/android-res/mipmap-*/ic_launcher.png           legacy square icons
  assets/android-res/mipmap-*/ic_launcher_round.png     legacy round icons
  assets/android-res/mipmap-*/ic_launcher_foreground.png  adaptive (safe-zone, soft-edged)
  assets/android-res/mipmap-*/ic_launcher_background.png  adaptive solid navy
  assets/android-res/mipmap-*/ic_launcher_monochrome.png  themed-icon glyph (white)
  assets/android-res/mipmap-anydpi-v26/ic_launcher*.xml
  assets/icon/ic_launcher_512.png, ic_launcher_round_512.png, logo-lockup.png

Requires: Pillow.  Run:  python3 tools/make_icons.py
"""
import math
import os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ICON = os.path.join(ROOT, "assets", "icon")
RES = os.path.join(ROOT, "assets", "android-res")

MASTER = os.path.join(ICON, "icon-master-1024.png")
BG = (16, 25, 32)          # #101920 sampled from the art background
GOLD = (232, 184, 75)
TEAL = (46, 211, 198)
FONT_CANDIDATES = [
    "/system/fonts/RobotoStatic-Regular.ttf",
    "/system/fonts/Roboto-Regular.ttf",
    "/system/fonts/RobotoFlex-Regular.ttf",
]

DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}


def rounded(img, radius_ratio=0.22):
    """Round the corners of a square image (legacy launcher look)."""
    w, h = img.size
    r = int(w * radius_ratio)
    mask = Image.new("L", (w * 4, h * 4), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w * 4 - 1, h * 4 - 1], radius=r * 4, fill=255)
    mask = mask.resize((w, h), Image.LANCZOS)
    out = img.convert("RGBA")
    out.putalpha(mask)
    return out


def circular(img):
    w, h = img.size
    mask = Image.new("L", (w * 8, h * 8), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, w * 8 - 1, h * 8 - 1], fill=255)
    mask = mask.resize((w, h), Image.LANCZOS)
    out = img.convert("RGBA")
    out.putalpha(mask)
    return out


def adaptive_foreground(size, art, safe_ratio=0.66, fade=True):
    """Art scaled into the 66% safe zone, edges softly faded so it melts into the
    background layer instead of showing a square patch."""
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    inner = max(1, int(size * safe_ratio))
    art_s = art.resize((inner, inner), Image.LANCZOS).convert("RGBA")
    off = (size - inner) // 2
    if fade:
        m = Image.new("L", (inner, inner), 0)
        pad = int(inner * 0.06)
        ImageDraw.Draw(m).rounded_rectangle(
            [pad, pad, inner - pad - 1, inner - pad - 1], radius=int(inner * 0.18), fill=255
        )
        m = m.filter(ImageFilter.GaussianBlur(inner * 0.045))
        art_s.putalpha(m)
    canvas.alpha_composite(art_s, (off, off))
    return canvas


def monochrome(size, art, safe_ratio=0.66):
    """White glyph on transparent - Android 13 themed icons.
    Drawn procedurally (rings + radar sweep hand + candlestick) from the geometry
    measured off the master art, so the strokes stay crisp at every density instead
    of keying out the art's glow into a blob."""
    SS = 4                                    # supersample factor
    base = 1024 * SS
    d = Image.new("L", (base, base), 0)
    dr = ImageDraw.Draw(d)
    cx = cy = base / 2
    ring_r = [0.150, 0.264, 0.379]            # measured off the master (of canvas)
    stroke = 0.017 * base
    hand_w = 0.030 * base
    angle = math.radians(47)
    # radar sweep hand
    dr.line([(cx, cy),
             (cx + math.cos(angle) * ring_r[2] * base, cy - math.sin(angle) * ring_r[2] * base)],
            fill=255, width=int(hand_w))
    dr.ellipse([cx - hand_w / 2, cy - hand_w / 2, cx + hand_w / 2, cy + hand_w / 2], fill=255)
    # rings
    for r in ring_r:
        rr = r * base
        dr.ellipse([cx - rr, cy - rr, cx + rr, cy + rr], outline=255, width=int(stroke))
    # candlestick sitting on the sweep, just inside the outer ring
    r_c = 0.283 * base
    px_ = cx + math.cos(angle) * r_c
    py_ = cy - math.sin(angle) * r_c
    body_w, body_h = 0.036 * base, 0.074 * base
    wick_w = 0.009 * base
    wick_len = 0.046 * base
    dr.line([(px_, py_ - body_h / 2 - wick_len), (px_, py_ + body_h / 2 + wick_len)],
            fill=255, width=int(wick_w))
    dr.rounded_rectangle([px_ - body_w / 2, py_ - body_h / 2, px_ + body_w / 2, py_ + body_h / 2],
                         radius=body_w * 0.18, fill=255)
    glyph = Image.new("RGBA", (base, base), (255, 255, 255, 0))
    glyph.putalpha(d.resize((base, base), Image.LANCZOS))
    glyph = glyph.resize((size, size), Image.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    inner = max(1, int(size * safe_ratio))
    canvas.alpha_composite(glyph.resize((inner, inner), Image.LANCZOS), ((size - inner) // 2,) * 2)
    return canvas


def lockup(icon, out_path, width=1600):
    """Horizontal logo: icon + wordmark + tagline, for README / splash."""
    h = 420
    img = Image.new("RGB", (width, h), (14, 20, 24))
    ic = rounded(icon.resize((300, 300), Image.LANCZOS), 0.22)
    img.paste(ic, (48, (h - 300) // 2), ic)
    font_path = next((f for f in FONT_CANDIDATES if os.path.exists(f)), None)
    if font_path:
        f_big = ImageFont.truetype(font_path, 92)
        f_small = ImageFont.truetype(font_path, 34)
        d = ImageDraw.Draw(img)
        d.text((396, 128), "Kash Moni Radar", font=f_big, fill=(240, 244, 246))
        d.text((400, 240), "Know the setup before the move.", font=f_small, fill=(140, 158, 168))
        d.line([(400, 300), (400 + 180, 300)], fill=GOLD, width=5)
    img.save(out_path)
    return out_path


def main():
    art = Image.open(MASTER).convert("RGB")
    os.makedirs(RES, exist_ok=True)
    written = []

    # store / readme sizes
    art.resize((512, 512), Image.LANCZOS).save(os.path.join(ICON, "ic_launcher_512.png"))
    rounded(art.resize((512, 512), Image.LANCZOS)).save(os.path.join(ICON, "ic_launcher_round_512.png"))
    lockup(art, os.path.join(ICON, "logo-lockup.png"))
    written += ["ic_launcher_512.png", "ic_launcher_round_512.png", "logo-lockup.png"]

    for dens, scale in DENSITIES.items():
        folder = os.path.join(RES, f"mipmap-{dens}")
        os.makedirs(folder, exist_ok=True)
        legacy = int(48 * scale)
        full = art.resize((legacy, legacy), Image.LANCZOS)
        rounded(full).save(os.path.join(folder, "ic_launcher.png"))
        circular(full).save(os.path.join(folder, "ic_launcher_round.png"))
        adaptive_px = int(108 * scale)          # 108dp canvas
        adaptive_foreground(adaptive_px, art).save(os.path.join(folder, "ic_launcher_foreground.png"))
        Image.new("RGBA", (adaptive_px, adaptive_px), BG + (255,)).save(
            os.path.join(folder, "ic_launcher_background.png"))
        monochrome(adaptive_px, art).save(os.path.join(folder, "ic_launcher_monochrome.png"))
        written.append(f"mipmap-{dens}/ (legacy {legacy}px, adaptive {adaptive_px}px)")

    anydpi = os.path.join(RES, "mipmap-anydpi-v26")
    os.makedirs(anydpi, exist_ok=True)
    xml = """<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/ic_launcher_background" />
    <foreground android:drawable="@mipmap/ic_launcher_foreground" />
    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
</adaptive-icon>
"""
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        with open(os.path.join(anydpi, name), "w") as f:
            f.write(xml)
    written.append("mipmap-anydpi-v26/ic_launcher.xml + ic_launcher_round.xml")

    print("Kash Moni Radar icon set generated:")
    for w in written:
        print("  -", w)


if __name__ == "__main__":
    main()
