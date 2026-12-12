#!/usr/bin/env python3
"""Read-only inspection of OpenFst-style headers in the original KHM R8 ZIP.

This intentionally reads only the public-looking container/header prefix.
It does not enumerate FAR entries, decode FST states, or modify model files.
"""
from __future__ import annotations

import argparse
import json
import struct
import zipfile
from pathlib import PurePosixPath

FAR_MAGIC = bytes.fromhex("5cf3b27e")
FST_MAGIC = bytes.fromhex("d6fdb27e")
MAX_HEADER_STRING = 4096


def read_u32(data: bytes, offset: int) -> int:
    if offset < 0 or offset + 4 > len(data):
        raise ValueError("Truncated 32-bit header field")
    return struct.unpack_from("<I", data, offset)[0]


def read_string(data: bytes, offset: int) -> tuple[str, int]:
    size = read_u32(data, offset)
    if size > MAX_HEADER_STRING:
        raise ValueError("Header string exceeds safety limit")
    start = offset + 4
    end = start + size
    if end > len(data):
        raise ValueError("Truncated header string")
    return data[start:end].decode("utf-8", "strict"), end


def fst_header(data: bytes, offset: int) -> dict:
    if data[offset:offset + 4] != FST_MAGIC:
        raise ValueError("Expected FST header magic")
    fst_type, pos = read_string(data, offset + 4)
    arc_type, pos = read_string(data, pos)
    return {
        "offset": offset,
        "fst_type": fst_type,
        "arc_type": arc_type,
        "header_prefix_bytes": pos - offset,
    }


def inspect_far(data: bytes) -> dict:
    if data[:4] != FAR_MAGIC:
        raise ValueError("Unexpected FAR magic")
    version = read_u32(data, 4)
    far_type, pos = read_string(data, 8)
    first_fst = fst_header(data, pos)
    return {
        "container": "FAR",
        "size": len(data),
        "far_version": version,
        "far_type": far_type,
        "first_embedded_fst_header": first_fst,
        "scope": "Header prefix only; archive entries are not enumerated.",
    }


def inspect_fst(data: bytes) -> dict:
    header = fst_header(data, 0)
    return {
        "container": "FST",
        "size": len(data),
        **header,
        "scope": "Header prefix only; states/arcs are not decoded.",
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("zip_file", help="Path to the original KHM R8 ZIP")
    args = parser.parse_args()

    reports = []
    with zipfile.ZipFile(args.zip_file) as archive:
        for name in archive.namelist():
            path = PurePosixPath(name)
            if path.is_absolute() or ".." in path.parts:
                continue
            if name.endswith(".far"):
                reports.append({"path": name, **inspect_far(archive.read(name))})
            elif name.endswith(".fst"):
                reports.append({"path": name, **inspect_fst(archive.read(name))})

    if not reports:
        raise SystemExit("No FAR or FST resources found")
    print(json.dumps(reports, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
