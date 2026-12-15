#!/usr/bin/env python3
"""Check scoped Android translations and merge valid Crowdin downloads without losing local strings."""

import argparse
import collections
import copy
from pathlib import Path
import re
import xml.etree.ElementTree as ET

RES = Path("TMessagesProj/src/main/res")
LANGUAGES = ("ar", "es", "in", "pt-rBR", "ru", "tr", "uk")
PLACEHOLDER = re.compile(r"%%|%(?:\d+\$)?[a-zA-Z]")

def load(path):
    root = ET.parse(path).getroot()
    entries = {}
    if root.tag != "resources":
        raise ValueError(f"{path}: expected Android resources")
    for item in root:
        name = item.get("name")
        if item.tag != "string" or not name or name in entries:
            raise ValueError(f"{path}: invalid or duplicate string {name!r}")
        entries[name] = item
    return entries

def text(item):
    return "".join(item.itertext())

def placeholders(item):
    return collections.Counter(PLACEHOLDER.findall(text(item)))

def verify(items, original, path):
    for name, item in items.items():
        if name not in original:
            raise ValueError(f"{path}: unknown key {name}")
        if not text(item).strip() or placeholders(item) != placeholders(original[name]):
            raise ValueError(f"{path}: empty or placeholder mismatch for {name}")

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--import-dir", type=Path)
    args = parser.parse_args()
    original = load(RES / "values/asteragram.xml")
    updated = {}
    for locale in LANGUAGES:
        relative = RES / f"values-{locale}/asteragram.xml"
        entries = load(relative)
        verify(entries, original, relative)
        if args.import_dir:
            downloaded = args.import_dir / relative
            if downloaded.exists():
                incoming = load(downloaded)
                verify(incoming, original, downloaded)
                entries.update(incoming)
                updated[relative] = entries

    if args.import_dir and not updated:
        raise ValueError("No matching language files were downloaded; shipped translations were not changed")
    for relative, entries in updated.items():
        root = ET.Element("resources")
        for key in original:
            if key in entries:
                root.append(copy.deepcopy(entries[key]))
        ET.indent(root, space="    ")
        relative.write_text('<?xml version="1.0" encoding="utf-8"?>\n' +
                            ET.tostring(root, encoding="unicode") + "\n", encoding="utf-8")
    print(f"Checked {len(original)} English source strings and {len(LANGUAGES)} target locales")

if __name__ == "__main__":
    main()
