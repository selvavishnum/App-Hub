import sys
from PIL import Image, ImageDraw, ImageFilter
out = sys.argv[1]
S = 2048                      # drawn big, then shrunk, so the edges are smooth
u = 1160 / 44.0               # the shelf grid of the app icon: 44 units wide
off = (S - 1160) // 2
PEARL, INK_TOP, INK_BOT = (246, 245, 242), (38, 41, 48), (18, 20, 24)
GOLD_TOP, GOLD_BOT = (205, 171, 112), (154, 118, 62)

def vgrad(w, h, top, bot):
    g = Image.new("RGB", (1, h))
    for y in range(h):
        t = y / max(1, h - 1)
        g.putpixel((0, y), tuple(round(top[i] + (bot[i] - top[i]) * t) for i in range(3)))
    return g.resize((w, h))

img = Image.new("RGB", (S, S), PEARL)
shadow = Image.new("L", (S, S), 0)
sd = ImageDraw.Draw(shadow)

def box(x, y):                # grid cell (0 or 1, 0 or 1) -> pixel box of one tile
    x0 = off + (x * 24) * u; y0 = off + (y * 24) * u
    return (x0, y0, x0 + 20 * u, y0 + 20 * u)

tiles = [box(0, 0), box(0, 1), box(1, 1)]
r = int(4 * u)
cx, cy, cr = off + 34 * u, off + 10 * u, 10 * u        # the gold circle stands where the 4th tile would be
for b in tiles: sd.rounded_rectangle((b[0], b[1] + 34, b[2], b[3] + 34), r, fill=255)
sd.ellipse((cx - cr, cy - cr + 34, cx + cr, cy + cr + 34), fill=255)
shadow = shadow.filter(ImageFilter.GaussianBlur(38)).point(lambda v: int(v * 0.22))
img.paste(Image.new("RGB", (S, S), (22, 24, 29)), (0, 0), shadow)

for b in tiles:
    w, h = int(b[2] - b[0]), int(b[3] - b[1])
    m = Image.new("L", (w, h), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, w - 1, h - 1), r, fill=255)
    img.paste(vgrad(w, h, INK_TOP, INK_BOT), (int(b[0]), int(b[1])), m)
d = int(2 * cr)
m = Image.new("L", (d, d), 0); ImageDraw.Draw(m).ellipse((0, 0, d - 1, d - 1), fill=255)
img.paste(vgrad(d, d, GOLD_TOP, GOLD_BOT), (int(cx - cr), int(cy - cr)), m)
img = img.resize((512, 512), Image.LANCZOS).convert("RGBA")
img.save(out, "PNG", optimize=True)
print(out, img.size, img.mode)
