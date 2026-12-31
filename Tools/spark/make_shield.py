#!/usr/bin/env python3
"""Puts the app's logo where Telegram's paper plane is in animations.

    Tools/spark/make_shield.py

The logo goes through the movement that the plane has: in each keyframe it is moved, turned and
squeezed as the plane is there. Needs numpy.
"""
import json
import pathlib

import numpy as np

import make_brand

RAW = make_brand.RES / "raw"


def area(v):
    x, y = np.array(v).T
    return float(np.sum(x * np.roll(y, -1) - y * np.roll(x, -1)))


def replace(path, items, at, width):
    """Replaces the path items[at] by the shapes of the logo, width wide in its last keyframe."""
    keys = items[at]["ks"]["k"]
    last = np.array([k for k in keys if "s" in k][-1]["s"][0]["v"])
    middle = (last.min(0) + last.max(0)) / 2
    shapes = [np.array(s) for s in make_brand.logo_shapes(8)]
    scale = width / make_brand.LOGO_WIDTH
    new = []
    for n, shape in enumerate(shapes):
        shape = (shape - 50) * scale + middle
        if (area(shape) > 0) != (area(last) > 0):
            shape = shape[::-1]  # a hole goes round the other way
        frames = []
        for k in keys:
            k = json.loads(json.dumps(k))
            if "s" in k:
                there = np.array(k["s"][0]["v"])
                move = np.linalg.lstsq(np.c_[last, np.ones(len(last))], there, rcond=None)[0]
                v = np.round(np.c_[shape, np.ones(len(shape))] @ move, 3).tolist()
                k["s"] = [{"i": [[0, 0]] * len(v), "o": [[0, 0]] * len(v), "v": v, "c": True}]
            frames.append(k)
        new.append({"ind": 10 + n, "ty": "sh", "ks": {"a": 1, "k": frames}, "nm": f"Logo {n + 1}", "hd": False})
    items[at:at + 1] = new


def main():
    path = RAW / "msg_antispam.json"
    d = json.loads(path.read_text())
    shield = next(l for l in d["layers"] if l["nm"].startswith("Shield"))
    items = shield["shapes"][0]["it"][0]["it"]
    assert items[0]["nm"] == "Path 1", "it is done already"
    replace(path, items, 0, 190)
    path.write_text(json.dumps(d, separators=(",", ":")))


if __name__ == "__main__":
    main()
