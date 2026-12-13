#!/usr/bin/env python3
"""Evidence-based structural reader for the KHM R8 FLINT-HMM pre-MODELS block.

Only byte boundaries verified in the supplied KHM R8 voice file are decoded.
The 208-byte table's semantic meaning and the trailing compact numeric payload
remain unresolved and are deliberately not guessed.
"""
from __future__ import annotations

from dataclasses import dataclass
import hashlib
import json
from pathlib import Path
import struct
import sys

PRINTABLE_MIN = 0x20
PRINTABLE_MAX = 0x7E


@dataclass(frozen=True)
class PreModelsBlock:
    declared_length: int
    observed_length: int
    count_or_length_field: int
    byte_table: bytes
    label_blob: bytes
    opaque_numeric_payload: bytes
    diagnostics: dict


def parse_pre_models(data: bytes) -> PreModelsBlock:
    """Parse the verified u32/u16 prefix, 208-byte table, labels and opaque tail.

    In the original KHM R8 asset, the first little-endian u32 equals
    len(data)-10, the following u16 is 208, and exactly 208 bytes follow.
    The u16's semantic name is unknown, so it is exposed without renaming it.
    """
    if len(data) < 6:
        raise ValueError("pre-MODELS block is shorter than its 6-byte prefix")

    declared = struct.unpack_from("<I", data, 0)[0]
    table_length = struct.unpack_from("<H", data, 4)[0]
    if declared != len(data) - 10:
        raise ValueError(
            f"declared length {declared} does not match observed "
            f"pre-MODELS size relation {len(data) - 10}"
        )
    if table_length == 0 or 6 + table_length > len(data):
        raise ValueError("bounded byte-table length is invalid")

    table_start = 6
    table_end = table_start + table_length
    table = data[table_start:table_end]

    label_end = table_end
    while label_end < len(data) and PRINTABLE_MIN <= data[label_end] <= PRINTABLE_MAX:
        label_end += 1
    labels = data[table_end:label_end]
    if not labels:
        raise ValueError("expected printable label region after bounded table")

    opaque = data[label_end:]
    diagnostics = {
        "prefix_format": "little-endian u32 + little-endian u16",
        "declared_length_matches_observed_relation": True,
        "u16_field_value": table_length,
        "u16_field_semantics": "unknown; retained as raw bounded-length field",
        "byte_table_offset": table_start,
        "byte_table_length": len(table),
        "byte_table_sha256": hashlib.sha256(table).hexdigest(),
        "label_blob_offset": table_end,
        "label_blob_length": len(labels),
        "label_blob_ascii": labels.decode("ascii"),
        "opaque_numeric_payload_offset": label_end,
        "opaque_numeric_payload_length": len(opaque),
        "opaque_numeric_payload_sha256": hashlib.sha256(opaque).hexdigest(),
        "interpretation_limit": (
            "The label blob and byte table are exposed without claiming their "
            "internal model semantics. The trailing numeric payload is not decoded."
        ),
    }
    return PreModelsBlock(
        declared, len(data), table_length, table, labels, opaque, diagnostics
    )


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: inspect_flint_pre_models.py pre_models.bin", file=sys.stderr)
        return 2
    try:
        result = parse_pre_models(Path(sys.argv[1]).read_bytes())
    except (OSError, ValueError) as exc:
        print(f"Pre-MODELS parse failed: {exc}", file=sys.stderr)
        return 1
    print(json.dumps(result.diagnostics, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
