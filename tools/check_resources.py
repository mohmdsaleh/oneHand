#!/usr/bin/env python3
"""Fails when a module's Arabic strings lag behind the English ones or break a placeholder.

Run from the project root: python3 tools/check_resources.py
"""
import glob
import re
import sys
import xml.etree.ElementTree as ET

PH = re.compile(r"%\d\$[sd]")
problems = []
for en_path in sorted(glob.glob("**/src/main/res/values/strings.xml", recursive=True)):
    ar_path = en_path.replace("/values/", "/values-ar/")
    try:
        ar_root = ET.parse(ar_path).getroot()
    except (OSError, ET.ParseError) as e:
        problems.append(f"{ar_path}: missing or unreadable ({e})")
        continue
    en_root = ET.parse(en_path).getroot()
    en = {e.get("name"): "".join(e.itertext()) for e in en_root if e.tag == "string" and e.get("translatable") != "false"}
    ar = {e.get("name"): "".join(e.itertext()) for e in ar_root if e.tag == "string"}
    for name, text in en.items():
        if name not in ar:
            problems.append(f"{ar_path}: missing translation for {name}")
        elif sorted(PH.findall(text)) != sorted(PH.findall(ar[name])):
            problems.append(f"{ar_path}: placeholders differ in {name}")
    for p in {e.get("name") for e in en_root if e.tag == "plurals"}:
        if not any(e.tag == "plurals" and e.get("name") == p for e in ar_root):
            problems.append(f"{ar_path}: missing plurals {p}")

print("\n".join(problems) if problems else "Arabic resources are complete.")
_code = 1 if problems else 0


def _duplicates():
    """The same string name twice in one module breaks the real Android build (packageDebugResources)."""
    import collections, glob, re
    bad = []
    for f in glob.glob("**/res/values*/strings.xml", recursive=True):
        names = re.findall(r'<string name="([^"]+)"', open(f, encoding="utf-8").read())
        bad += [f"{f}: {n}" for n, c in collections.Counter(names).items() if c > 1]
    return bad


if __name__ == "__main__":
    dups = _duplicates()
    if dups:
        print("DUPLICATE string names:")
        print("\n".join(dups))
        _code = 1
    else:
        print("No duplicate string names.")
    sys.exit(_code)
