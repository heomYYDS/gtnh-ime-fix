"""Generate the MC百科 cover image for GTNH IME Fix (720x450, 16:10).

Pure Pillow drawing; no external artwork, only Windows system fonts.
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageFilter

OUT = Path(__file__).resolve().parents[1] / "assets" / "mcmod-cover.png"
W, H = 720, 450
S = 2  # supersampling

FONT_CN_B = r"C:\Windows\Fonts\msyhbd.ttc"
FONT_CN = r"C:\Windows\Fonts\msyh.ttc"
FONT_EN_B = r"C:\Windows\Fonts\segoeuib.ttf"
FONT_MONO = r"C:\Windows\Fonts\consolab.ttf"


def font(path, size):
    return ImageFont.truetype(path, size * S)


# ---------- background: deep navy vertical gradient ----------
img = Image.new("RGB", (W * S, H * S), "#0b1220")
px = img.load()
for y in range(H * S):
    t = y / (H * S - 1)
    r = int(10 + (25 - 10) * t)
    g = int(17 + (36 - 17) * t)
    b = int(31 + (62 - 31) * t)
    for x in range(W * S):
        px[x, y] = (r, g, b)

# soft glow blobs (alpha composited properly on an RGBA overlay)
glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
gd = ImageDraw.Draw(glow)
gd.ellipse((-150 * S, -200 * S, 330 * S, 250 * S), fill=(20, 184, 166, 85))
gd.ellipse((430 * S, 210 * S, 850 * S, 610 * S), fill=(79, 70, 229, 80))
glow = glow.filter(ImageFilter.GaussianBlur(75 * S))
img = Image.alpha_composite(img.convert("RGBA"), glow).convert("RGB")
d = ImageDraw.Draw(img)

# subtle pixel grid
for x in range(0, W * S, 36 * S):
    d.line([(x, 0), (x, H * S)], fill=(34, 50, 76), width=1 * S)
for y in range(0, H * S, 36 * S):
    d.line([(0, y), (W * S, y)], fill=(34, 50, 76), width=1 * S)

# ---------- keycap logo (top right): 中 -> A ----------
def keycap(x, y, size, label, accent, glyph_scale=0.52, sublabel=None):
    r = int(size * 0.2)
    d.rounded_rectangle((x, y + size * 0.10, x + size, y + size * 1.10), radius=r, fill=(3, 7, 18))
    d.rounded_rectangle((x, y + size * 0.055, x + size, y + size * 1.055), radius=r, fill=accent)
    d.rounded_rectangle((x, y, x + size, y + size), radius=r, fill=(244, 247, 251))
    d.rounded_rectangle((x + 4 * S, y + 4 * S, x + size - 4 * S, y + size - 4 * S), radius=int(r * 0.82), outline=(148, 163, 184), width=1 * S)
    f = font(FONT_CN_B, int(size / S * glyph_scale))
    bb = d.textbbox((0, 0), label, font=f)
    tw, th = bb[2] - bb[0], bb[3] - bb[1]
    d.text((x + size / 2 - tw / 2 - bb[0], y + size / 2 - th / 2 - bb[1] - (5 * S if sublabel else 0)), label, font=f, fill=accent)


K = 76 * S
keycap(516 * S, 78 * S, K, "中", (13, 148, 136))
keycap(620 * S, 78 * S, K, "A", (79, 70, 229))
# arrow between the two small keycaps
ay = 116 * S
d.line([(598 * S, ay), (614 * S, ay)], fill=(148, 163, 184), width=3 * S)
d.polygon([(620 * S, ay), (611 * S, ay - 6 * S), (611 * S, ay + 6 * S)], fill=(148, 163, 184))

# ---------- title block ----------
d.text((64 * S, 40 * S), "MINECRAFT 1.7.10  ·  FORGE", font=font(FONT_EN_B, 13), fill=(125, 211, 252))

title = "GTNH IME Fix"
d.text((62 * S, 66 * S), title, font=font(FONT_EN_B, 56), fill=(248, 250, 252))

# gradient accent underline
underline_w = 392 * S
for i in range(underline_w):
    c = (
        int(45 + (99 - 45) * i / underline_w),
        int(212 + (102 - 212) * i / underline_w),
        int(191 + (241 - 191) * i / underline_w),
    )
    d.line([(64 * S + i, 144 * S), (64 * S + i, 148 * S)], fill=c)

d.text((64 * S, 162 * S), "输入法自动切换 · 兼容 F11 全屏", font=font(FONT_CN_B, 25), fill=(226, 232, 240))

d.text((65 * S, 214 * S), "无文本框时关闭 / 分离 Windows 输入法，", font=font(FONT_CN, 15), fill=(148, 163, 184))
d.text((65 * S, 240 * S), "聚焦文本框时启用；支持 NEI、AE2、ModularUI 等输入框。", font=font(FONT_CN, 15), fill=(148, 163, 184))

# ---------- feature chips ----------
chips = [
    ("仅客户端", "#5eead4", "#123b3a", "#2dd4bf"),
    ("无 Mixin", "#a5b4fc", "#222858", "#818cf8"),
    ("GTNH 2.9.0", "#fcd34d", "#3d2f10", "#fbbf24"),
    ("v1.1.0", "#fda4af", "#3c1a22", "#fb7185"),
]
x = 64 * S
y = 294 * S
fchip = font(FONT_CN_B, 13)
for text, fg, bg, border in chips:
    bb = d.textbbox((0, 0), text, font=fchip)
    tw = bb[2] - bb[0]
    w = tw + 30 * S
    d.rounded_rectangle((x, y, x + w, y + 30 * S), radius=15 * S, fill=bg, outline=border, width=1 * S)
    d.text((x + 15 * S - bb[0], y + 15 * S - (bb[3] - bb[1]) / 2 - bb[1]), text, font=fchip, fill=fg)
    x += w + 10 * S

# footer brand
d.text((64 * S, 402 * S), "GTNH IME FIX  ·  gtnhimefix", font=font(FONT_MONO, 12), fill=(100, 116, 139))

# corner brackets
d.line([(W * S - 92 * S, 30 * S), (W * S - 30 * S, 30 * S)], fill=(45, 212, 191), width=3 * S)
d.line([(W * S - 30 * S, 30 * S), (W * S - 30 * S, 92 * S)], fill=(45, 212, 191), width=3 * S)
d.line([(30 * S, H * S - 92 * S), (30 * S, H * S - 30 * S)], fill=(129, 140, 248), width=3 * S)
d.line([(30 * S, H * S - 30 * S), (92 * S, H * S - 30 * S)], fill=(129, 140, 248), width=3 * S)

img = img.resize((W, H), Image.LANCZOS)
OUT.parent.mkdir(parents=True, exist_ok=True)
img.save(OUT, "PNG", optimize=True)
print("saved", OUT, img.size)
