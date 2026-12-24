#!/usr/bin/env python3
"""Check that translated AsteraGram controls reach the in-app language dictionaries."""
import argparse
from pathlib import Path
import re
from xml.etree import ElementTree as ET
from zipfile import ZipFile

RES = Path(__file__).resolve().parents[1] / "TMessagesProj/src/main/res"
QUALIFIER = re.compile(r"values(?:-(?:[a-z]{2,3}(?:-r(?:[A-Z]{2}|[0-9]{3}))?|b\+[a-z]{2,3}(?:\+[A-Za-z0-9]{2,8}){0,3}))?")
# New UI strings promised in every app language should be added here alongside their translations.
REQUIRED_KEYS = (
    "AsteraWinterSnow",
    "AsteraWinterGarland",
    "AsteraFallingCapsuleSnow",
    "AsteraProfileBadgeOfficial",
    "AsteraProfileBadgeDeveloper",
    "AsteraProfileBadgeSupport",
    "AsteraProfileBadgeSupporter",
    "AsteraProfileBadgeModerator",
    "AsteraProfileBadgeTester",
    "AsteraProfileBadgeOwner",
    "AsteraProfileBadgeDesigner",
    "AsteraProfileBadgeEarlyAccess",
    "AsteraProfileBadgeGeneric",
)


def read_required(data, label):
    root = ET.fromstring(data)
    strings = {}
    for key in REQUIRED_KEYS:
        entries = root.findall(f"string[@name='{key}']")
        if len(entries) != 1 or not (entries[0].text or "").strip():
            raise ValueError(f"{label}: {key} must have exactly one nonempty translation")
        strings[key] = entries[0].text.strip()
    return strings


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk-dir", type=Path, help="Also verify every APK under this path")
    args = parser.parse_args()
    source = {}
    paths = sorted(p for p in RES.glob("values*/asteragram.xml") if QUALIFIER.fullmatch(p.parent.name))
    if len(paths) < 71:
        raise ValueError(f"Expected at least 71 locale dictionaries, found {len(paths)}")
    for path in paths:
        source[path.parent.name] = read_required(path.read_bytes(), path)
    for locale in ("values", "values-ru", "values-kk"):
        if locale not in source:
            raise ValueError(f"Missing required locale: {locale}")
    english = source["values"]
    for locale, strings in source.items():
        if locale == "values" or locale.startswith(("values-en", "values-b+en")):
            continue
        for key, text in strings.items():
            if text == english[key]:
                raise ValueError(f"{locale}: {key} still shows the English source")
    if args.apk_dir is not None:
        apks = sorted(args.apk_dir.rglob("*.apk"))
        if not apks:
            raise ValueError(f"No APKs to verify under {args.apk_dir}")
        for apk in apks:
            with ZipFile(apk) as bundle:
                for locale, expected in source.items():
                    name = f"assets/asteragram_locales/{locale}/asteragram.xml"
                    actual = read_required(bundle.read(name), f"{apk}: {locale}")
                    if actual != expected:
                        raise ValueError(f"{apk}: stale translations in {locale}")
        print(f"Checked {len(apks)} APKs.")
    print(f"Checked {len(source)} AsteraGram locale dictionaries.")


if __name__ == "__main__":
    main()
