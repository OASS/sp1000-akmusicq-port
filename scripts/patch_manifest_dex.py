#!/usr/bin/env python3
"""Patch the SP3000 AkMusicQ APK for Android 6 / API 23.

Usage:
    python patch_manifest_dex.py AkMusicQ.apk AkMusicQ.stage1-unsigned.apk

Changes:
  * AndroidManifest.xml: minSdkVersion 29 -> 23, versionCode 1 -> 2
  * every classes*.dex: DEX magic 039 -> 035, recompute SHA-1 / Adler-32
  * drop v1 signature entries (the result is unsigned; sign with platform key)
"""
from __future__ import annotations

import argparse
import hashlib
import struct
import zipfile
import zlib
from pathlib import Path

MIN_SDK_RES_ID = 0x0101020C
VERSION_CODE_RES_ID = 0x0101021B
OLD_MIN_SDK = 29
NEW_MIN_SDK = 23
OLD_VERSION_CODE = 1
NEW_VERSION_CODE = 2


def chunks(data: bytes):
    if len(data) < 8:
        return
    root_type, root_header_size, root_size = struct.unpack_from("<HHI", data, 0)
    if root_type != 0x0003 or root_size != len(data):
        raise ValueError("not an Android binary XML document")
    offset = root_header_size
    while offset + 8 <= len(data):
        chunk_type, header_size, size = struct.unpack_from("<HHI", data, offset)
        if size < 8 or offset + size > len(data):
            raise ValueError(f"bad chunk at {offset}: type={chunk_type:#x} size={size}")
        yield offset, chunk_type, header_size, size
        offset += size


def _find_attribute(data: bytes, name_index: int):
    for offset, chunk_type, _header_size, _size in chunks(data):
        if chunk_type != 0x0102:  # XML start element
            continue
        # ResXMLTree_node is 16 bytes; ResXMLTree_attrExt follows at offset + 16.
        attr_ext = offset + 16
        attr_start, attr_size, attr_count = struct.unpack_from("<HHH", data, attr_ext + 8)
        attr_base = attr_ext + attr_start
        for index in range(attr_count):
            attr = attr_base + index * attr_size
            fields = struct.unpack_from("<IIIHBBI", data, attr)
            if fields[1] == name_index:
                yield attr, fields


def patch_manifest(data: bytes) -> bytes:
    names: dict[int, int] = {}
    for offset, chunk_type, header_size, size in chunks(data):
        if chunk_type == 0x0180:  # XML resource map
            values = struct.unpack_from(f"<{(size - header_size) // 4}I", data, offset + header_size)
            for residue_id in (MIN_SDK_RES_ID, VERSION_CODE_RES_ID):
                if residue_id in values:
                    names[residue_id] = values.index(residue_id)
    if MIN_SDK_RES_ID not in names or VERSION_CODE_RES_ID not in names:
        raise ValueError("resource map does not contain minSdkVersion/versionCode")
    name_index, version_index = names[MIN_SDK_RES_ID], names[VERSION_CODE_RES_ID]

    patched = bytearray(data)
    min_found = 0
    version_found = 0
    for attr, fields in _find_attribute(data, name_index):
        _ns, _name, _raw, _size, _res0, data_type, value = fields
        if data_type != 0x10 or value != OLD_MIN_SDK:
            raise ValueError(f"unexpected minSdkVersion: type={data_type:#x} value={value}")
        struct.pack_into("<I", patched, attr + 16, NEW_MIN_SDK)
        min_found += 1
    for attr, fields in _find_attribute(data, version_index):
        _ns, _name, _raw, _size, _res0, data_type, value = fields
        if data_type != 0x10 or value != OLD_VERSION_CODE:
            raise ValueError(f"unexpected versionCode: type={data_type:#x} value={value}")
        struct.pack_into("<I", patched, attr + 16, NEW_VERSION_CODE)
        version_found += 1
    if min_found != 1 or version_found != 1:
        raise ValueError(
            f"expected exactly one attribute: minSdk={min_found}, versionCode={version_found}"
        )
    print(f"AndroidManifest: minSdk {OLD_MIN_SDK} -> {NEW_MIN_SDK}; "
          f"versionCode {OLD_VERSION_CODE} -> {NEW_VERSION_CODE}")
    return bytes(patched)


def patch_dex(data: bytes) -> bytes:
    if data[:4] != b"dex\n":
        return data
    version = data[4:8]
    if version == b"035\x00":
        return data
    if version != b"039\x00":
        raise ValueError(f"unexpected dex version {version!r}")
    patched = bytearray(data)
    patched[4:8] = b"035\x00"
    # DEX checksum covers bytes[12:]; signature covers bytes[32:].
    patched[12:32] = hashlib.sha1(patched[32:]).digest()
    struct.pack_into("<I", patched, 8, zlib.adler32(patched[12:]) & 0xFFFFFFFF)
    return bytes(patched)


def is_old_signature(name: str) -> bool:
    upper = name.upper()
    if upper == "META-INF/MANIFEST.MF":
        return True
    return upper.startswith("META-INF/") and upper.endswith((".SF", ".RSA", ".DSA", ".EC"))


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("input", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()

    args.output.parent.mkdir(parents=True, exist_ok=True)
    dex_count = 0
    with zipfile.ZipFile(args.input) as source, zipfile.ZipFile(args.output, "w") as destination:
        for info in source.infolist():
            if is_old_signature(info.filename):
                continue
            data = source.read(info)
            if info.filename == "AndroidManifest.xml":
                data = patch_manifest(data)
            elif info.filename.endswith(".dex"):
                data = patch_dex(data)
                dex_count += 1
            destination.writestr(info, data)
    if dex_count == 0:
        raise SystemExit("no DEX files found")
    digest = hashlib.sha256(args.output.read_bytes()).hexdigest()
    print(f"wrote {args.output} ({args.output.stat().st_size} bytes) with {dex_count} DEX files")
    print("sha256:", digest)


if __name__ == "__main__":
    main()
