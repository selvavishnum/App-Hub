"""Draws the Google Play feature graphic (1024 x 500, no transparency). Run: python3 -I make_feature.py out.png"""
import sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont

OUT = sys.argv[1]
K = 3                                   # drawn 3 times larger, then shrunk, so that the edges are smooth
W, H = 1024 * K, 500 * K
PEARL, INK_TOP, INK_BOT = (246, 245, 242), (38, 41, 48), (18, 20, 24)
GOLD_TOP, GOLD_BOT, SOFT = (205, 171, 112), (154, 118, 62), (107, 111, 120)
INK = (22, 24, 29)

def vgrad(w, h, top, bot):
    g = Image.new("RGB", (1, h))
    for y in range(h):
        t = y / max(1, h - 1)
        g.putpixel((0, y), tuple(round(top[i] + (bot[i] - top[i]) * t) for i in range(3)))
    return g.resize((w, h))

img = Image.new("RGB", (W, H), PEARL)

# ---- the shelf mark: three ink tiles and a gold circle, as in the app icon
def mark(left, top, size):
    u = size / 44.0
    r = int(4 * u)
    tiles = [(0, 0), (0, 1), (1, 1)]
    boxes = [(left + x * 24 * u, top + y * 24 * u, left + x * 24 * u + 20 * u, top + y * 24 * u + 20 * u) for x, y in tiles]
    cx, cy, cr = left + 34 * u, top + 10 * u, 10 * u
    lift = int(7 * K)
    shadow = Image.new("L", (W, H), 0)
    sd = ImageDraw.Draw(shadow)
    for b in boxes: sd.rounded_rectangle((b[0], b[1] + lift, b[2], b[3] + lift), r, fill=255)
    sd.ellipse((cx - cr, cy - cr + lift, cx + cr, cy + cr + lift), fill=255)
    shadow = shadow.filter(ImageFilter.GaussianBlur(9 * K)).point(lambda v: int(v * 0.22))
    img.paste(Image.new("RGB", (W, H), INK), (0, 0), shadow)
    for b in boxes:
        w, h = int(b[2] - b[0]), int(b[3] - b[1])
        m = Image.new("L", (w, h), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, w - 1, h - 1), r, fill=255)
        img.paste(vgrad(w, h, INK_TOP, INK_BOT), (int(b[0]), int(b[1])), m)
    d = int(2 * cr)
    m = Image.new("L", (d, d), 0); ImageDraw.Draw(m).ellipse((0, 0, d - 1, d - 1), fill=255)
    img.paste(vgrad(d, d, GOLD_TOP, GOLD_BOT), (int(cx - cr), int(cy - cr)), m)

mark(left=612 * K, top=92 * K, size=316 * K)

# ---- words
d = ImageDraw.Draw(img)
title = ImageFont.truetype("/usr/share/fonts/opentype/inter/InterDisplay-Bold.otf", 108 * K)
line = ImageFont.truetype("/usr/share/fonts/opentype/inter/Inter-Regular.otf", 31 * K)
x = 84 * K
d.rounded_rectangle((x, 128 * K, x + 64 * K, 134 * K), 3 * K, fill=GOLD_BOT)        # a short gold rule above the name
d.text((x - 4 * K, 150 * K), "App Hub", font=title, fill=INK)
d.text((x, 292 * K), "Your apps, notes and steps", font=line, fill=SOFT)
d.text((x, 292 * K + 44 * K), "on one calm shelf.", font=line, fill=SOFT)

img.resize((1024, 500), Image.LANCZOS).convert("RGB").save(OUT, "PNG", optimize=True)
print(OUT)
