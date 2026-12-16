#!/usr/bin/env python3
"""Import AsteraGram's Android strings from a Hosted Weblate ZIP."""
import argparse
from collections import Counter
from io import BytesIO
import re
from pathlib import Path
from urllib.request import Request, urlopen
from xml.etree import ElementTree as ET
from xml.sax.saxutils import escape
from zipfile import ZipFile

EXPORT = "https://hosted.weblate.org/api/components/asteragram/asteragram-ui/file/?format=zip"
RES = Path("TMessagesProj/src/main/res")
PREFIXES = ("asteragram/asteragram-ui/", "asteragram-ui/", "")
LOCALE = re.compile(r"(?:[a-z]{2,3}(?:-r(?:[A-Z]{2}|[0-9]{3}))?|b\+[a-z]{2,3}(?:\+[A-Za-z0-9]{2,8}){1,3})")
EMPTY_XML = b'<?xml version="1.0" encoding="utf-8"?>\n<resources>\n</resources>\n'
ARCHIVE_LIMIT = 10 * 1024 * 1024
XML_LIMIT = 1024 * 1024
STRING = re.compile(r'<string(?=\s)[^<>]*?\bname=(["\'])([A-Za-z0-9_.]+)\1[^<>]*>([^<]*)</string>')
FORMAT = re.compile(r"%(?:(\d+)\$)?[-#+ 0,(<]*\d*(?:\.\d+)?([tT][A-Za-z]|[bBhHsScCdoxXeEfgGaA%hn])")
OLD_BRAND = re.compile(r"(?i)(?<![\w])(?:exteragram|extera[ -]?gram|экстераграм)(?![\w])")
KEEP_CREDITS = {"AsteraBasedOnExteraGram", "AsteraPluginOriginNotice"}


def parse(data: bytes):
    if len(data) > XML_LIMIT or re.search(rb"<!\s*(DOCTYPE|ENTITY)", data, re.IGNORECASE):
        raise ValueError("unsupported XML")
    text = data.decode("utf-8")
    root = ET.fromstring(text)
    if root.tag != "resources":
        raise ValueError("expected Android XML resources")
    entries = {}
    for entry in root:
        if entry.tag != "string" or len(entry) or "name" not in entry.attrib:
            raise ValueError("unsupported Android resource in AsteraGram dictionary")
        name = entry.attrib["name"]
        if name in entries:
            raise ValueError(f"duplicate string {name}")
        entries[name] = entry
    return text, entries


def placeholders(text):
    implicit = 0
    result = Counter()
    for m in FORMAT.finditer(text):
        num, kind = m.groups()
        if kind in ("%", "n"):
            continue
        if num is None:
            implicit += 1
        result[(int(num) if num is not None else implicit, kind)] += 1
    return result


def adjusted(text):
    # Android treats straight quotes as resource syntax. Keep existing escapes;
    # escape standalone quotes outside an intentional enclosing quote pair.
    if len(text) >= 2 and text[0] == '"' and text[-1] == '"':
        return text
    return re.sub(r"""(?<!\\)((?:\\\\)*)(["'])""", r"\1\\\2", text)


def archive_read(z, file):
    for prefix in PREFIXES:
        try:
            info = z.getinfo(prefix + file.as_posix())
        except KeyError:
            continue
        if info.file_size > XML_LIMIT:
            raise ValueError("exported XML is too large")
        return z.read(info)
    return None


def merge(current, exported, upstream, exported_source):
    source_text, existing = parse(current)
    _, incoming = parse(exported)
    replacements, insertions, skipped = {}, {}, 0
    for key, val in incoming.items():
        base = upstream.get(key)
        target, old = val.text or "", existing.get(key)
        if base is None or not target.strip() or base.get("translatable") == "false":
            continue
        remote_base = exported_source.get(key)
        if remote_base is None or remote_base.text != base.text:
            skipped += 1
            continue
        english = base.text or ""
        if old is not None and target == (old.text or ""):
            continue
        if target == english:
            # An export can contain a copy of the source for strings not translated.
            continue
        attrs = old.attrib if old is not None else base.attrib
        if (
            (attrs.get("formatted") != "false" and placeholders(english) != placeholders(target))
            or (OLD_BRAND.search(target) and key not in KEEP_CREDITS)
            or (target.lstrip().startswith(("@", "?")) and not english.lstrip().startswith(("@", "?")))
        ):
            skipped += 1
            continue
        rendered = escape(adjusted(target))
        if old is None:
            extra = ' formatted="false"' if base.get("formatted") == "false" else ""
            insertions[key] = f'    <string name="{key}"{extra}>{rendered}</string>'
        else:
            replacements[key] = rendered
    def apply(match):
        value = replacements.pop(match[2], None)
        if value is None:
            return match[0]
        begin, end = match.span(3)
        return source_text[match.start():begin] + value + source_text[end:match.end()]
    count = len(insertions) + len(replacements)
    if not count:
        return current, count, skipped
    result = STRING.sub(apply, source_text)
    if replacements:
        raise ValueError(f"cannot safely replace {', '.join(sorted(replacements))}")
    if insertions:
        end = result.rfind("</resources>")
        result = result[:end] + "\n".join(insertions.values()) + "\n" + result[end:]
    data = result.encode()
    parse(data)
    return data, count, skipped


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--zip", type=Path, help="reuse the ZIP downloaded from Weblate")
    ap.add_argument("--root", type=Path, default=Path.cwd())
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()
    if args.zip:
        with args.zip.open("rb") as file:
            data = file.read(ARCHIVE_LIMIT + 1)
    else:
        with urlopen(Request(EXPORT, headers={"Accept": "application/zip"}), timeout=45) as response:
            if response.url != EXPORT:
                raise SystemExit("Unexpected Weblate download redirect")
            data = response.read(ARCHIVE_LIMIT + 1)
    if len(data) > ARCHIVE_LIMIT:
        raise SystemExit("Weblate archive exceeds size limit")
    source = RES / "values" / "asteragram.xml"
    _, upstream = parse((args.root / source).read_bytes())
    updates = {}
    downloaded = set()
    with ZipFile(BytesIO(data)) as z:
        base_data = archive_read(z, source)
        if base_data is None:
            raise SystemExit("Weblate export lacks the original AsteraGram source dictionary")
        _, exported_source = parse(base_data)
        locales = set()
        for name in z.namelist():
            for prefix in PREFIXES:
                start = prefix + RES.as_posix() + "/values-"
                if name.startswith(start) and name.endswith("/asteragram.xml"):
                    locale = name[len(start):-len("/asteragram.xml")]
                    if LOCALE.fullmatch(locale):
                        locales.add(locale)
        for locale in sorted(locales):
            path = RES / ("values-" + locale) / "asteragram.xml"
            raw = archive_read(z, path)
            if raw is None:
                print(f"{locale}: not exported; kept existing dictionary")
                continue
            downloaded.add(locale)
            local = args.root / path
            new, count, skipped = merge(local.read_bytes() if local.exists() else EMPTY_XML, raw, upstream, exported_source)
            print(f"{locale}: {count} update(s), {skipped} incompatible string(s) skipped")
            if count:
                updates[local] = new
    if not downloaded:
        raise SystemExit("No supported AsteraGram dictionaries in this Weblate export")
    if not args.dry_run:
        for file, data in updates.items():
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_bytes(data)
    print(f"{len(updates)} dictionary file(s) {'would change' if args.dry_run else 'updated'}")


if __name__ == "__main__":
    main()
