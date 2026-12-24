#!/usr/bin/env python3
"""Иконка CallerVoice: телефонная трубка и звуковые волны."""
import sys
import math
from PIL import Image, ImageDraw, ImageFilter

S = 432
K = 4
W = S * K


def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def main(out):
    img = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    top, bottom = (38, 42, 88), (16, 18, 40)
    bg = Image.new("RGB", (W, W))
    bd = ImageDraw.Draw(bg)
    for y in range(W):
        bd.line([(0, y), (W, y)], fill=lerp(top, bottom, y / (W - 1)))
    mask = Image.new("L", (W, W), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, W - 1, W - 1], radius=96 * K, fill=255)
    img.paste(bg, (0, 0), mask)

    glow = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    ImageDraw.Draw(glow).ellipse([54 * K, 70 * K, 378 * K, 372 * K],
                                 fill=(110, 150, 255, 75))
    img.alpha_composite(glow.filter(ImageFilter.GaussianBlur(26 * K)))

    pale = (238, 243, 255)
    blue = (122, 158, 255)
    green = (90, 228, 172)

    # трубка (наклонённый классический handset)
    tube = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    td = ImageDraw.Draw(tube)
    # основание трубки
    td.rounded_rectangle([150 * K, 132 * K, 282 * K, 300 * K], radius=66 * K, fill=pale)
    # выемка внутри
    td.rounded_rectangle([184 * K, 166 * K, 248 * K, 266 * K], radius=38 * K, fill=(0, 0, 0, 0))
    # ушки
    td.rounded_rectangle([126 * K, 122 * K, 212 * K, 190 * K], radius=34 * K, fill=pale)
    td.rounded_rectangle([220 * K, 242 * K, 306 * K, 310 * K], radius=34 * K, fill=pale)
    # повернуть на -35° вокруг центра
    tube = tube.rotate(-35, resample=Image.BICUBIC, center=(216 * K, 216 * K))
    img.alpha_composite(tube)

    # блик на трубке
    d.line([(186 * K, 152 * K), (238 * K, 190 * K)], fill=(180, 200, 255, 180), width=7 * K)

    # звуковые волны сверху/справа
    for r, alpha in ((52, 230), (84, 175), (116, 125)):
        layer = Image.new("RGBA", (W, W), (0, 0, 0, 0))
        ld = ImageDraw.Draw(layer)
        cx, cy = 290 * K, 150 * K
        bbox = [cx - r * K, cy - r * K, cx + r * K, cy + r * K]
        ld.arc(bbox, start=-70, end=25, fill=(green[0], green[1], green[2], alpha), width=13 * K)
        img.alpha_composite(layer)

    # маленькая точка-индикатор
    d.ellipse([196 * K, 196 * K, 236 * K, 236 * K], fill=green)

    img = img.resize((S, S), Image.LANCZOS)
    img.save(out, "PNG", optimize=True)
    print("written", out, img.size)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "icon.png")
