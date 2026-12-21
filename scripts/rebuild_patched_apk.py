#!/usr/bin/env python3
"""Replace classes6.dex in an unsigned stage1 APK with a freshly assembled dex.

Usage:
    python rebuild_patched_apk.py AkMusicQ.stage1-unsigned.apk classes6.step.dex \
        AkMusicQ.v2.8-unsigned.apk

BuildSmaliDex (SmaliBuilder API 29) writes a DEX 039. This script converts the
header to DEX 035 and recomputes the SHA-1/Adler-32 before putting it in the
zip. Everything else is copied byte-for-byte from the stage1 APK.
"""
from __future__ import annotations

import argparse
import hashlib
import struct
import zipfile
import zlib
from pathlib import Path


def to_dex_035(data: bytearray) -> bytearray:
    if data[:4] != b"dex\n":
        raise ValueError("not a DEX file")
    version = bytes(data[4:8])
    if version == b"035\x00":
        return data
    if version != b"039\x00":
        raise ValueError(f"unexpected DEX version {version!r}")
    data[4:8] = b"035\x00"
    data[12:32] = hashlib.sha1(data[32:]).digest()
    struct.pack_into("<I", data, 8, zlib.adler32(data[12:]) & 0xFFFFFFFF)
    return data


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("stage1_unsigned", type=Path)
    parser.add_argument("classes6_dex", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()

    dex = to_dex_035(bytearray(args.classes6_dex.read_bytes()))
    print("classes6 DEX size:", len(dex), "version:", bytes(dex[4:8]))
    replaced = False
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(args.stage1_unsigned) as source, \
            zipfile.ZipFile(args.output, "w") as destination:
        for info in source.infolist():
            content = dex if info.filename == "classes6.dex" else source.read(info)
            if info.filename == "classes6.dex":
                replaced = True
            destination.writestr(info, content)
    if not replaced:
        raise SystemExit("classes6.dex was not present in the stage1 APK")
    print(f"wrote {args.output} ({args.output.stat().st_size} bytes)")
    print("sha256:", hashlib.sha256(args.output.read_bytes()).hexdigest())


if __name__ == "__main__":
    main()
