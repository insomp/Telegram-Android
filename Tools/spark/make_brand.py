#!/usr/bin/env python3
"""Draws the app's icons and wordmark, which replace Telegram's.

    Tools/spark/make_brand.py "Sidelane" path/to/SairaSemiCondensed-Bold.ttf

Needs Pillow and fonttools. The font is the one Firo's brand guidelines give for headlines. Telegram's terms do not let other apps use its name or its paper plane.
"""
import json
import pathlib
import sys

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parents[2]
RES = ROOT / "TMessagesProj/src/main/res"
STANDALONE = ROOT / "TMessagesProj_AppStandalone/src/main/res"
COLOR = (0x9B, 0x1C, 0x2E)  # Firo's burgundy
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
S = 8  # drawn this much larger, then scaled down


# The logo: white shapes on a burgundy square of 100 by 100, drawn with straight lines (L) and curves (Q).
LOGO = ("M 19 55 L 36 24 Q 38 20 44 20 L 83 20 L 74 36 L 48 36 Q 46 36 45 38 L 35 55 Z "
        "M 17 80 L 26 64 L 52 64 Q 54 64 55 62 L 65 45 L 81 45 L 64 76 Q 62 80 56 80 Z "
        "M 49 43 L 59 43 L 51 57 L 41 57 Z")
LOGO_WIDTH = 66  # of the white shapes


def logo_shapes(steps=16):
    """The shapes as polygons."""
    shapes, tokens = [], LOGO.split()
    while tokens:
        c = tokens.pop(0)
        if c == "Z":
            continue
        points = [(float(tokens.pop(0)), float(tokens.pop(0))) for _ in range(2 if c == "Q" else 1)]
        if c == "M":
            shapes.append(points)
        elif c == "L":
            shapes[-1] += points
        else:
            p0, (p1, p2) = shapes[-1][-1], points
            for i in range(1, steps + 1):
                t = i / steps
                shapes[-1].append(tuple((1 - t) ** 2 * u + 2 * t * (1 - t) * v + t * t * w for u, v, w in zip(p0, p1, p2)))
    return shapes


def mark(size, scale):
    """The white shapes as a mask; they are scale of the picture wide."""
    n = size * S
    img = Image.new("L", (n, n), 0)
    d = ImageDraw.Draw(img)
    k = n * scale / LOGO_WIDTH
    for shape in logo_shapes():
        d.polygon([(n / 2 + (x - 50) * k, n / 2 + (y - 50) * k) for x, y in shape], fill=255)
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
    out.alpha_composite(tinted(mark(size, 0.58), (255, 255, 255)))
    return out


def vector_mark(size, width):
    """The white shapes as Android path data."""
    k = width / LOGO_WIDTH
    return " ".join(t if t.isalpha() else f"{size / 2 + (float(t) - 50) * k:.2f}" for t in LOGO.split())


def tile():
    """The whole logo, for the login screen: it has its own background, so it suits light and dark."""
    c = "#%02X%02X%02X" % COLOR
    return (f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="88dp"\n    android:height="88dp"\n'
            f'    android:viewportWidth="100"\n    android:viewportHeight="100">\n    <path\n        android:fillColor="{c}"\n'
            f'        android:pathData="M20 0 H80 Q100 0 100 20 V80 Q100 100 80 100 H20 Q0 100 0 80 V20 Q0 0 20 0 Z" />\n'
            f'    <path\n        android:fillColor="#FFFFFF"\n        android:pathData="{LOGO}" />\n</vector>\n')


def splash():
    """The picture Android shows while the app starts. Android cuts it to a circle two thirds as wide."""
    c = "#%02X%02X%02X" % COLOR
    return (f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="320dp"\n    android:height="320dp"\n'
            f'    android:viewportWidth="320"\n    android:viewportHeight="320">\n    <path\n        android:fillColor="{c}"\n'
            f'        android:pathData="M160 60 A100 100 0 1 1 160 260 A100 100 0 1 1 160 60 Z" />\n'
            f'    <path\n        android:fillColor="#FFFFFF"\n        android:pathData="{vector_mark(320, 116)}" />\n</vector>\n')


def still_animation(size, width, circle):
    """The mark as an animation in which it stands still, on a burgundy circle if asked."""
    still = lambda v: {"a": 0, "k": v}
    k = size * width / LOGO_WIDTH

    def fill(color):
        return [{"ty": "fl", "c": still(color), "o": still(100), "r": 1},
                {"ty": "tr", "p": still([0, 0]), "a": still([0, 0]), "s": still([100, 100]), "r": still(0), "o": still(100)}]

    paths = []
    for shape in logo_shapes():
        v = [[round(size / 2 + (x - 50) * k, 2), round(size / 2 + (y - 50) * k, 2)] for x, y in shape]
        flat = [[0, 0]] * len(v)
        paths.append({"ty": "sh", "ks": still({"c": True, "v": v, "i": flat, "o": flat})})
    groups = [{"ty": "gr", "it": paths + fill([1, 1, 1, 1])}]
    if circle:
        round_ = {"ty": "el", "p": still([size / 2, size / 2]), "s": still([size, size])}
        groups.append({"ty": "gr", "it": [round_] + fill([c / 255 for c in COLOR] + [1])})
    layer = {"ddd": 0, "ind": 1, "ty": 4, "nm": "Mark", "sr": 1, "ao": 0, "ip": 0, "op": 74, "st": 0, "bm": 0, "shapes": groups,
             "ks": {"o": still(100), "r": still(0), "p": still([0, 0, 0]), "a": still([0, 0, 0]), "s": still([100, 100, 100])}}
    return json.dumps({"v": "5.5.7", "fr": 60, "ip": 20, "op": 74, "w": size, "h": size, "nm": "Mark", "ddd": 0, "assets": [],
                       "layers": [layer]}, separators=(",", ":"))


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
            tinted(mark(p(108), 0.44), (255, 255, 255)).save(mip / f"icon_foreground{suffix}.png", optimize=True)
        tinted(mark(p(108), 0.44), (255, 255, 255)).save(mip / "icon_foreground_sa.png", optimize=True)
        clear = Image.new("RGBA", (p(108), p(108)), (0, 0, 0, 0))
        for suffix in ("", "_round"):
            if (mip / f"icon_background_clip{suffix}.png").exists():
                clear.save(mip / f"icon_background_clip{suffix}.png", optimize=True)
        for f in (STANDALONE / f"mipmap-{folder}").glob("ic_launcher_sa*.png"):
            launcher(p(48), "round" in f.name).save(f, optimize=True)
        draw = RES / f"drawable-{folder}"
        for f in list(draw.glob("logo_middle.*")) + list(draw.glob("intro_tg_plane.*")):
            w, h = Image.open(f).size
            picture = tinted(mark(min(w, h), 0.58), (255, 255, 255))
            if f.stem == "logo_middle":
                back = Image.new("L", (w * S, h * S), 0)
                ImageDraw.Draw(back).ellipse((0, 0, w * S - 1, h * S - 1), fill=255)
                under = tinted(back.resize((w, h), Image.LANCZOS), COLOR)
            else:
                under = Image.new("RGBA", (w, h), (255, 255, 255, 0))
            under.alpha_composite(picture, ((w - min(w, h)) // 2, (h - min(w, h)) // 2))
            under.save(f, **({"lossless": True} if f.suffix == ".webp" else {"optimize": True}))
        if (draw / "ic_launcher_dr.webp").exists():
            launcher(p(48), False).save(draw / "ic_launcher_dr.webp", lossless=True)
        if (draw / "notification.webp").exists():
            tinted(mark(p(24), 0.92), (255, 255, 255)).save(draw / "notification.webp", lossless=True)
    (RES / "raw/plane_logo_plain.json").write_text(still_animation(512, 0.5, False))
    (RES / "raw/qr_code_logo.json").write_text(still_animation(512, 0.5, True))
    (RES / "raw/qr_logo.svg").write_text(
        '<?xml version="1.0" encoding="UTF-8"?><svg width="150px" height="150px" viewBox="0 0 150 150" version="1.1" '
        f'xmlns="http://www.w3.org/2000/svg"><circle fill="{"#%02X%02X%02X" % COLOR}" cx="75" cy="75" r="75" />'
        f'<path fill="#FFFFFF" d="{vector_mark(150, 78)}" /></svg>\n')
    plane = RES / "drawable/icon_plane.xml"
    plane.write_text(vector(108, 108, 108, 108, vector_mark(108, 46)))
    c = "#%02X%02X%02X" % COLOR
    (RES / "drawable/icon_background_sa.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android">\n'
        f'    <solid android:color="{c}" />\n</shape>\n')
    (RES / "drawable/tg_splash_320.xml").write_text(splash())
    (RES / "drawable/spark_logo.xml").write_text(tile())
    (RES / "drawable/telegram_logo.xml").write_text(wordmark(name, font, 19, 0.62))
    (RES / "drawable/telegram_logo_2.xml").write_text(wordmark(name, font, 20.4, 0.62))


if __name__ == "__main__":
    main()
