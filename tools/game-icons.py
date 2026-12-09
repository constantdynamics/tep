#!/usr/bin/env python3
"""
Builds geschiedenis/src/main/assets/geschiedenis/icons.json: the drawing of each event, with the path data of every
drawing the apps use and its maker on game-icons.net (CC BY 3.0).

    git clone --depth 1 https://github.com/game-icons/icons.git /tmp/game-icons
    python3 tools/game-icons.py /tmp/game-icons [choices.json]

choices.json, if given, is {"event-id": "icon-key"} and replaces the events' drawings; without it the events keep
the drawings in icons.json. A key is the drawing's name on game-icons.net, or "name--author" where two makers have a
drawing with the same name. The themes' drawings (Category in model/Event.kt) and the dice of Ontdek are always added.
"""
import glob
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "geschiedenis/src/main/assets/geschiedenis/icons.json")
EVENTS = os.path.join(ROOT, "geschiedenis/src/main/assets/geschiedenis/events.json")
MODEL = os.path.join(ROOT, "geschiedenis/src/main/java/nl/constantdynamics/geschiedenis/model/Event.kt")
GAMEICON = os.path.join(ROOT, "geschiedenis/src/main/java/nl/constantdynamics/geschiedenis/ui/GameIcon.kt")
BACKGROUND = "M0 0h512v512H0z"


def catalog(checkout):
    """Every drawing (but the round badges) by key, as (author, path data)."""
    found = []
    for f in sorted(glob.glob(os.path.join(checkout, "*", "*.svg"))):
        author = os.path.basename(os.path.dirname(f))
        if author == "badges":
            continue
        svg = open(f, encoding="utf-8").read()
        paths = [d for d in re.findall(r'<path[^>]*\sd="([^"]+)"', svg) if d != BACKGROUND]
        if 'viewBox="0 0 512 512"' not in svg or len(paths) != 1:
            continue
        found.append((author, os.path.basename(f)[:-4], paths[0]))
    names = {}
    for _, name, _ in found:
        names[name] = names.get(name, 0) + 1
    return {(name if names[name] == 1 else f"{name}--{author}"): (author, d) for author, name, d in found}


def main():
    icons = catalog(sys.argv[1])
    old = json.load(open(OUT, encoding="utf-8")) if os.path.exists(OUT) else {}
    choices = json.load(open(sys.argv[2], encoding="utf-8")) if len(sys.argv) > 2 else old.get("events", {})
    themes = re.findall(r'\n    [A-Z_]+\("[^"]+", "[^"]+", 0x[0-9A-F]+, "([^"]+)"\)', open(MODEL, encoding="utf-8").read())
    fixed = re.findall(r'const val \w+_ICON = "([^"]+)"', open(GAMEICON, encoding="utf-8").read())
    doc = json.load(open(EVENTS, encoding="utf-8"))
    ids = [e["id"] for e in (doc["events"] if isinstance(doc, dict) else doc)]

    unknown = sorted({k for k in list(choices.values()) + themes + fixed if k not in icons})
    if unknown:
        sys.exit(f"Unknown drawings: {unknown}")
    events = {i: choices[i] for i in ids if i in choices}
    used = sorted(set(events.values()) | set(themes) | set(fixed))
    out = {
        "source": "https://game-icons.net, CC BY 3.0 (https://creativecommons.org/licenses/by/3.0/)",
        "events": events,
        "authors": {k: icons[k][0] for k in used},
        "paths": {k: icons[k][1] for k in used},
    }
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
        f.write("\n")
    missing = [i for i in ids if i not in events]
    print(f"{len(events)} events with their own drawing, {len(missing)} with their theme's; {len(used)} drawings, "
          f"{os.path.getsize(OUT) // 1024} KB")


if __name__ == "__main__":
    main()
