#!/usr/bin/env python3
"""Read-only reconnaissance for Google's KHM R8 voice ZIP.

Reports visible metadata and printable symbol-table fragments. It does not
decode the proprietary FLINT-HMM payload and never modifies the archive.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import zipfile
from pathlib import PurePosixPath

VOICE_SUFFIX = ".voice"
PRINTABLE = re.compile(rb"[\\x20-\\x7e]{5,}")
HEADER_END = b"</DSP>"


def inspect(data: bytes) -> dict:
    if not data.startswith(b"PHONETIC-ARTS3"):
        raise ValueError("Unexpected voice signature")
    end = data.find(HEADER_END)
    if end < 0:
        raise ValueError("FLINT-HMM DSP header terminator not found")
    header_end = end + len(HEADER_END)
    header = data[:header_end].decode("ascii", "replace")
    fields = {}
    for tag in ("COMPRESSION", "CHECKSUM", "VOICE-TYPE",
                "SAMPLE-RATE", "FRAME-PERIOD", "FREQ-WARPING",
                "MGC-GAMMA-STAGE"):
        match = re.search(
            rf"<{re.escape(tag)}>\\s*(.*?)\\s*</{re.escape(tag)}>",
            header, re.DOTALL)
        if match:
            fields[tag.lower().replace("-", "_")] = match.group(1).strip()

    runs = []
    for match in PRINTABLE.finditer(data[header_end:], header_end):
        value = match.group().decode("ascii", "replace")
        if any(ch in value for ch in "*^:/"):
            runs.append({"offset": match.start(), "text": value[:240]})
            if len(runs) == 80:
                break

    return {
        "signature": "PHONETIC-ARTS3",
        "file_size": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),
        "header_bytes": header_end,
        "header_fields": fields,
        "printable_label_runs_sample": runs,
        "binary_payload_bytes": len(data) - header_end,
        "warning": (
            "Payload is proprietary binary model data. Printable strings are "
            "diagnostic clues only, not a decoded model or synthesis engine."
        ),
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("zip_file", help="Path to the original KHM ZIP")
    args = parser.parse_args()
    with zipfile.ZipFile(args.zip_file) as archive:
        candidates = [
            name for name in archive.namelist()
            if name.endswith(VOICE_SUFFIX)
            and not PurePosixPath(name).is_absolute()
            and ".." not in PurePosixPath(name).parts
        ]
        if len(candidates) != 1:
            raise SystemExit(
                f"Expected exactly one .voice file, found {len(candidates)}"
            )
        report = inspect(archive.read(candidates[0]))
    print(json.dumps(report, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
