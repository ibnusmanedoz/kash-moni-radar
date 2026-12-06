#!/usr/bin/env python3
"""Builds assets/icon/icon-preview.png - a contact sheet of the whole icon set so it can
be eyeballed in one glance (legacy, round, adaptive over its background, monochrome,
and the logo lockup).  Run: python3 tools/icon_preview.py
"""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ICON = os.path.join(ROOT, "assets", "icon")
RES = os.path.join(ROOT, "assets", "android-res")
BG = (16, 25, 32)

art = Image.open(os.path.join(ICON, "icon-master-1024.png")).convert("RGB")
fg = Image.open(os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher_foreground.png")).convert("RGBA")
bg = Image.open(os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher_background.png")).convert("RGBA")
mono = Image.open(os.path.join(RES, "mipmap-xxxhdpi", "ic_launcher_monochrome.png")).convert("RGBA")
legacy = Image.open(os.path.join(ICON, "ic_launcher_512.png")).convert("RGBA")
round_i = Image.open(os.path.join(ICON, "ic_launcher_round_512.png")).convert("RGBA")

S = 300
adaptive = bg.copy()
adaptive.alpha_composite(fg)
adaptive = adaptive.resize((S, S), Image.LANCZOS)
mono_show = Image.new("RGBA", (S, S), (90, 100, 110, 255))
mono_show.alpha_composite(mono.resize((S, S), Image.LANCZOS))

cells = [
    ("master 1024", art.resize((S, S), Image.LANCZOS)),
    ("legacy (rounded)", legacy.resize((S, S), Image.LANCZOS)),
    ("round", round_i.resize((S, S), Image.LANCZOS)),
    ("adaptive (fg+bg)", adaptive),
    ("monochrome", mono_show),
]
pad, label_h, top = 28, 34, 70
W = pad + len(cells) * (S + pad)
H = top + S + label_h + 150 + pad
sheet = Image.new("RGB", (W, H), (10, 14, 17))
d = ImageDraw.Draw(sheet)
font = None
for f in ("/system/fonts/RobotoStatic-Regular.ttf", "/system/fonts/Roboto-Regular.ttf"):
    if os.path.exists(f):
        from PIL import ImageFont
        font = ImageFont.truetype(f, 22)
        break
d.text((pad, 24), "Kash Moni Radar - icon set", font=font, fill=(240, 244, 246))
for i, (label, img) in enumerate(cells):
    x = pad + i * (S + pad)
    sheet.paste(img.convert("RGB"), (x, top), img if img.mode == "RGBA" else None)
    d.text((x + 4, top + S + 8), label, font=font, fill=(150, 165, 175))

lock = Image.open(os.path.join(ICON, "logo-lockup.png")).convert("RGB")
lock.thumbnail((W - 2 * pad, 140), Image.LANCZOS)
sheet.paste(lock, (pad, top + S + label_h + 20))
out = os.path.join(ICON, "icon-preview.png")
sheet.save(out)
print("wrote", out, sheet.size)
