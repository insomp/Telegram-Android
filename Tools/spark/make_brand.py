#!/usr/bin/env python3
"""Draws the app's icons and wordmark, which replace Telegram's.

    Tools/spark/make_brand.py "SparkChat" path/to/Font-Bold.ttf

Needs Pillow and fonttools. Telegram's terms do not let other apps use its name or its paper plane.
"""
import math
import pathlib
import sys

from PIL import Image, ImageDraw, ImageFilter

ROOT = pathlib.Path(__file__).resolve().parents[2]
RES = ROOT / "TMessagesProj/src/main/res"
STANDALONE = ROOT / "TMessagesProj_AppStandalone/src/main/res"
COLOR = (0x8F, 0x26, 0x47)
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
S = 8  # drawn this much larger, then scaled down


def star(cx, cy, r, waist=0.2, steps=24):
    """A four-pointed spark with curved sides."""
    points = []
    for k in range(4):
        a, b = math.pi / 2 * k - math.pi / 2, math.pi / 2 * (k + 1) - math.pi / 2
        m = (a + b) / 2
        p0 = (cx + r * math.cos(a), cy + r * math.sin(a))
        p1 = (cx + r * waist * math.cos(m), cy + r * waist * math.sin(m))
        p2 = (cx + r * math.cos(b), cy + r * math.sin(b))
        for i in range(steps):
            t = i / steps
            points.append(tuple((1 - t) ** 2 * u + 2 * t * (1 - t) * v + t * t * w for u, v, w in zip(p0, p1, p2)))
    return points


def mark(size, scale, hole=True):
    """A speech bubble with a spark cut out of it, as a mask; the bubble is scale of the picture wide."""
    n = size * S
    img = Image.new("L", (n, n), 0)
    d = ImageDraw.Draw(img)
    w = n * scale
    h = w * 0.84
    x, y = (n - w) / 2, (n - h) / 2 - w * 0.04
    d.rounded_rectangle((x, y, x + w, y + h), radius=w * 0.30, fill=255)
    d.polygon([(x + w * 0.16, y + h * 0.78), (x + w * 0.13, y + h * 1.17), (x + w * 0.48, y + h * 0.96)], fill=255)
    if hole:
        d.polygon(star(n / 2, y + h / 2, w * 0.32), fill=0)
    return img.resize((size, size), Image.LANCZOS)


def tinted(mask, color):
    img = Image.new("RGBA", mask.size, color + (0,))
    img.putalpha(mask)
    return img


def launcher(size, round_):
    n = size * S
    shape = Image.new("L", (n, n), 0)
    d = ImageDraw.Draw(shape)
    m = n * 0.055
    if round_:
        d.ellipse((m, m, n - m, n - m), fill=255)
    else:
        d.rounded_rectangle((m, m, n - m, n - m), radius=n * 0.2, fill=255)
    out = tinted(shape.resize((size, size), Image.LANCZOS), COLOR)
    out.alpha_composite(tinted(mark(size, 0.52), (255, 255, 255)))
    return out


def vector_mark(size=108, width=46):
    """The same mark as Android path data."""
    w, h = width, width * 0.84
    x, y, r = (size - w) / 2, (size - h) / 2 - w * 0.04, w * 0.30
    f = lambda *v: " ".join(f"{i:.2f}" for i in v)
    bubble = (f"M{f(x + r, y)} L{f(x + w - r, y)} A{f(r, r)} 0 0 1 {f(x + w, y + r)} L{f(x + w, y + h - r)} "
              f"A{f(r, r)} 0 0 1 {f(x + w - r, y + h)} L{f(x + w * 0.42, y + h)} L{f(x + w * 0.13, y + h * 1.17)} "
              f"L{f(x + w * 0.16, y + h * 0.965)} A{f(r, r)} 0 0 1 {f(x, y + h - r)} L{f(x, y + r)} A{f(r, r)} 0 0 1 {f(x + r, y)} Z ")
    s = star(size / 2, y + h / 2, w * 0.32, steps=8)
    return bubble + "M" + " L".join(f(*p) for p in s) + " Z"


def vector(w, h, vw, vh, path, color="#FFFFFFFF"):
    return (f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="{w:g}dp"\n    android:height="{h:g}dp"\n'
            f'    android:viewportWidth="{vw:g}"\n    android:viewportHeight="{vh:g}">\n    <path\n        android:fillColor="{color}"\n'
            f'        android:fillType="evenOdd"\n        android:pathData="{path}" />\n</vector>\n')


def wordmark(text, font_path, height, box):
    """Text as a vector as high as the picture it replaces; box is the part of it that capitals fill."""
    from fontTools.pens.svgPathPen import SVGPathPen
    from fontTools.pens.transformPen import TransformPen
    from fontTools.ttLib import TTFont
    font = TTFont(font_path)
    glyphs, cmap = font.getGlyphSet(), font.getBestCmap()
    k = height * box / font["OS/2"].sCapHeight
    x, base, path = 0.0, height * (0.5 + box / 2), ""
    for c in text:
        g = cmap[ord(c)]
        pen = SVGPathPen(glyphs, ntos=lambda v: f"{v:.2f}".rstrip("0").rstrip("."))
        glyphs[g].draw(TransformPen(pen, (k, 0, 0, -k, x, base)))
        path += pen.getCommands()
        x += glyphs[g].width * k
    out = vector(x, height, x, height, path)
    return out.replace('android:fillType="evenOdd"', 'android:fillType="nonZero"')


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    name, font = sys.argv[1:]
    for folder, k in DENSITIES.items():
        p = lambda n: round(n * k)
        mip = RES / f"mipmap-{folder}"
        for suffix, round_ in (("", False), ("_round", True)):
            launcher(p(48), round_).save(mip / f"ic_launcher{suffix}.png", optimize=True)
            tinted(mark(p(108), 0.43), (255, 255, 255)).save(mip / f"icon_foreground{suffix}.png", optimize=True)
        tinted(mark(p(108), 0.43), (255, 255, 255)).save(mip / "icon_foreground_sa.png", optimize=True)
        clear = Image.new("RGBA", (p(108), p(108)), (0, 0, 0, 0))
        for suffix in ("", "_round"):
            if (mip / f"icon_background_clip{suffix}.png").exists():
                clear.save(mip / f"icon_background_clip{suffix}.png", optimize=True)
        for f in (STANDALONE / f"mipmap-{folder}").glob("ic_launcher_sa*.png"):
            launcher(p(48), "round" in f.name).save(f, optimize=True)
        draw = RES / f"drawable-{folder}"
        if (draw / "ic_launcher_dr.webp").exists():
            launcher(p(48), False).save(draw / "ic_launcher_dr.webp", lossless=True)
        if (draw / "notification.webp").exists():
            tinted(mark(p(24), 0.86), (255, 255, 255)).save(draw / "notification.webp", lossless=True)
    plane = RES / "drawable/icon_plane.xml"
    plane.write_text(vector(108, 108, 108, 108, vector_mark()))
    c = "#%02X%02X%02X" % COLOR
    (RES / "drawable/icon_background_sa.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android">\n'
        f'    <solid android:color="{c}" />\n</shape>\n')
    (RES / "drawable/spark_logo.xml").write_text(vector(88, 88, 60, 60, vector_mark(60, 54), c))
    (RES / "drawable/telegram_logo.xml").write_text(wordmark(name, font, 19, 0.62))
    (RES / "drawable/telegram_logo_2.xml").write_text(wordmark(name, font, 20.4, 0.62))


if __name__ == "__main__":
    main()
