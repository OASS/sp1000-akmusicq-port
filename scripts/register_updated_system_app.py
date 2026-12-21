#!/usr/bin/env python3
"""Rewrite a pulled SP1000 packages.xml so AkMusicQ loads as an updated system app.

Usage:
    python register_updated_system_app.py packages.xml packages.modified.xml

The input must be a packages.xml from before the manual update (the active package
entry must point to /system/priv-app/AkMusic, version 1). The output is a text copy
with the active package entry moved to /data/app/com.iriver.ak.music-1 plus a
new <updated-package> entry pointing at the system APK. Push the output back as
/data/system/packages.xml (owner system, mode 0660) and reboot.

This script deliberately does not call adb and does not touch a device.
"""
from __future__ import annotations

import argparse
import re
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.iriver.ak.music"
SYSTEM_DIR = "/system/priv-app/AkMusic"
DATA_DIR = "/data/app/com.iriver.ak.music-1"
FLAG_UPDATED_SYSTEM_APP = 0x80


def get_attr(open_tag: str, name: str):
    match = re.search(r"\b" + re.escape(name) + r'="([^"]*)"', open_tag)
    return match.group(1) if match else None


def set_attr(open_tag: str, name: str, value: str) -> str:
    pattern = re.compile(r"(\b" + re.escape(name) + r'=")[^"]*(")')
    if pattern.search(open_tag):
        return pattern.sub(lambda m: m.group(1) + value + m.group(2), open_tag, count=1)
    if not open_tag.endswith(">"):
        raise ValueError(f"not an opening tag: {open_tag!r}")
    return open_tag[:-1].rstrip() + f' {name}="{value}">'


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("input", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()

    text = args.input.read_text(encoding="utf-8")
    pattern = re.compile(r'<package name="com\.iriver\.ak\.music" codePath="[^"]*"[^>]*>')
    matches = list(pattern.finditer(text))
    if len(matches) != 1:
        raise SystemExit(f"expected exactly one package opening tag, got {len(matches)}")
    old_tag = matches[0].group(0)
    if get_attr(old_tag, "codePath") != SYSTEM_DIR:
        raise SystemExit("input is not in the pre-port state (codePath is not the system app)")
    if get_attr(old_tag, "version") != "1":
        raise SystemExit("unexpected original versionCode; expected 1")
    if get_attr(old_tag, "sharedUserId") != "1000":
        raise SystemExit("unexpected sharedUserId; expected 1000")
    if "updated-package" in text and f'name="{PACKAGE}"' in text:
        # There may be no other updated-package; only reject if our package already has one.
        if re.search(r'<updated-package\b[^>]*name="' + re.escape(PACKAGE) + r'"', text):
            raise SystemExit("input already contains an updated-package entry for AkMusicQ")

    new_tag = old_tag
    new_tag = set_attr(new_tag, "codePath", DATA_DIR)
    new_tag = set_attr(new_tag, "nativeLibraryPath", DATA_DIR + "/lib")
    new_tag = set_attr(new_tag, "version", "2")
    flags = int(get_attr(new_tag, "publicFlags"))
    if not (flags & FLAG_UPDATED_SYSTEM_APP):
        new_tag = set_attr(new_tag, "publicFlags", str(flags | FLAG_UPDATED_SYSTEM_APP))

    updated_attrs = [
        ("name", PACKAGE),
        ("codePath", SYSTEM_DIR),
        ("ft", get_attr(old_tag, "ft")),
        ("it", get_attr(old_tag, "it")),
        ("ut", get_attr(old_tag, "ut")),
        ("version", "1"),
        ("nativeLibraryPath", SYSTEM_DIR + "/lib"),
        ("primaryCpuAbi", "arm64-v8a"),
        ("sharedUserId", "1000"),
    ]
    updated = "    <updated-package " + " ".join(f'{k}="{v}"' for k, v in updated_attrs) + " />\n"
    text = text[:matches[0].start()] + new_tag + text[matches[0].end():]
    close = text.rfind("</packages>")
    if close < 0 or text.find("</packages>") != close:
        raise SystemExit("unexpected packages.xml root/closing tag")
    text = text[:close] + updated + text[close:]

    # Validate well-formedness and the expected structure before writing.
    root = ET.fromstring(text)
    active = [el for el in root.findall("package") if el.get("name") == PACKAGE]
    disabled = [el for el in root.findall("updated-package") if el.get("name") == PACKAGE]
    if len(active) != 1 or len(disabled) != 1:
        raise SystemExit("post-edit validation failed")
    if active[0].get("codePath") != DATA_DIR or active[0].get("version") != "2":
        raise SystemExit("post-edit active entry is wrong")

    args.output.write_bytes(text.encode("utf-8"))
    print("wrote", args.output, args.output.stat().st_size, "bytes")
    print("active:", active[0].attrib)
    print("updated-package:", disabled[0].attrib)


if __name__ == "__main__":
    main()
