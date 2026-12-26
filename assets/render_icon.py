from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter


ROOT = Path(__file__).resolve().parent
SIZE = 1024
SCALE = 3
N = SIZE * SCALE


def px(value):
    return round(value * SCALE)


def gradient(height, top, bottom, width=N):
    image = Image.new("RGB", (width, height))
    draw = ImageDraw.Draw(image)
    for y in range(height):
        t = y / max(1, height - 1)
        color = tuple(round(a * (1 - t) + b * t) for a, b in zip(top, bottom))
        draw.line((0, y, width, y), fill=color)
    return image


# Rounded blue tile and a quiet upper-left sheen.
tile_mask = Image.new("L", (N, N), 0)
ImageDraw.Draw(tile_mask).rounded_rectangle(
    (px(28), px(28), px(996), px(996)), radius=px(250), fill=255
)
tile = gradient(N, (98, 197, 255), (35, 87, 223)).convert("RGBA")
glow = Image.new("RGBA", (N, N), (0, 0, 0, 0))
glow_draw = ImageDraw.Draw(glow)
glow_draw.ellipse((px(-100), px(-170), px(850), px(500)), fill=(255, 255, 255, 24))
tile = Image.alpha_composite(tile, glow)
tile.putalpha(tile_mask)

# Coin shadow, then the softly shaded white disc.
shadow = Image.new("RGBA", (N, N), (0, 0, 0, 0))
ImageDraw.Draw(shadow).ellipse((px(170), px(190), px(770), px(790)), fill=(8, 39, 105, 66))
shadow = shadow.filter(ImageFilter.GaussianBlur(px(20)))
tile = Image.alpha_composite(tile, shadow)

disc_mask = Image.new("L", (N, N), 0)
ImageDraw.Draw(disc_mask).ellipse((px(170), px(165), px(770), px(765)), fill=255)
disc = gradient(N, (255, 255, 255), (231, 241, 255)).convert("RGBA")
disc.putalpha(disc_mask)
tile = Image.alpha_composite(tile, disc)
ImageDraw.Draw(tile).ellipse(
    (px(184), px(179), px(756), px(751)), outline=(255, 255, 255, 205), width=px(5)
)

# Geometric percent symbol: clear at launcher and title-bar sizes.
ink = ImageDraw.Draw(tile)
blue = (46, 99, 217, 255)
ink.ellipse((px(328), px(311), px(436), px(419)), fill=blue)
ink.ellipse((px(531), px(514), px(639), px(622)), fill=blue)
ink.line((px(350), px(620), px(620), px(310)), fill=blue, width=px(56))
ink.ellipse((px(350 - 28), px(620 - 28), px(350 + 28), px(620 + 28)), fill=blue)
ink.ellipse((px(620 - 28), px(310 - 28), px(620 + 28), px(310 + 28)), fill=blue)

# Mint rising line overlaps the coin edge to suggest accrued interest.
mint = (53, 211, 166, 255)
points = [(585, 770), (690, 690), (770, 718), (866, 575)]
ink.line([(px(x), px(y)) for x, y in points], fill=mint, width=px(48), joint="curve")
for x, y in points:
    ink.ellipse((px(x - 24), px(y - 24), px(x + 24), px(y + 24)), fill=mint)
ink.line((px(814), px(574), px(869), px(570), px(865), px(625)), fill=mint, width=px(48), joint="curve")

tile.resize((SIZE, SIZE), Image.Resampling.LANCZOS).save(ROOT / "interest-calculator-icon.png", optimize=True)
