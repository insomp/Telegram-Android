#!/usr/bin/env python3
"""Puts your Google Maps key into the app before it is built.

    MAPS_API_KEY=... Tools/spark/set_maps_key.py

The key needs "Maps SDK for Android" and nothing else. Do not commit the result: the repository is public.
"""
import os
import pathlib
import re
import sys

CONFIG = pathlib.Path(__file__).resolve().parents[2] / "TMessagesProj/config"
FIND = re.compile(r'(android:name="com\.google\.android\.maps\.v2\.API_KEY" android:value=")[^"]*(")')


def main():
    key = os.environ.get("MAPS_API_KEY", "").strip()
    if not re.fullmatch(r"[A-Za-z0-9_\-]{30,60}", key):
        sys.exit("MAPS_API_KEY is not a Google key. It should begin with AIza, without spaces or quotes.")
    changed = 0
    for path in sorted(CONFIG.glob("*/AndroidManifest*.xml")):
        text, n = FIND.subn(lambda m: m.group(1) + key + m.group(2), path.read_text(encoding="utf-8"))
        if n:
            path.write_text(text, encoding="utf-8")
            changed += n
    if not changed:
        sys.exit("cannot find where to put the key")
    print(f"The maps key is in {changed} manifests.")


if __name__ == "__main__":
    main()
