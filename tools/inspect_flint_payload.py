#!/usr/bin/env python3
"""Conservative byte-level audit of opaque FLINT-HMM acoustic model payloads.

This tool reports measurable structure only. It does NOT decode model records,
assign meanings to fields, or claim that candidate floats are model parameters.
"""
from __future__ import annotations

import argparse
from collections import Counter
import hashlib
import json
import math
from pathlib import Path
import struct


def _entropy(data: bytes) -> float:
    if not data:
        return 0.0
    counts = Counter(data)
    size = len(data)
    return -sum((n / size) * math.log2(n / size) for n in counts.values())


def _zero_runs(data: bytes, minimum: int = 4) -> list[dict[str, int]]:
    runs = []
    start = None
    for i, value in enumerate(data):
        if value == 0 and start is None:
            start = i
        elif value != 0 and start is not None:
            if i - start >= minimum:
                runs.append({"offset": start, "length": i - start})
            start = None
    if start is not None and len(data) - start >= minimum:
        runs.append({"offset": start, "length": len(data) - start})
    return runs


def _candidate_float_scan(data: bytes, endian: str, width: int) -> dict:
    fmt = ("<" if endian == "little" else ">") + ("f" if width == 4 else "d")
    total = max(0, len(data) // width)
    finite = 0
    plausible = 0
    samples = []
    for index in range(total):
        value = struct.unpack_from(fmt, data, index * width)[0]
        if math.isfinite(value):
            finite += 1
            if abs(value) <= 1.0e6:
                plausible += 1
            if len(samples) < 12:
                samples.append(value)
    return {
        "endian": endian,
        "width_bytes": width,
        "aligned_value_count": total,
        "finite_count": finite,
        "finite_ratio": round(finite / total, 6) if total else 0.0,
        "abs_le_1e6_count": plausible,
        "sample_values": samples,
        "warning": "candidate numeric view only; alignment and semantics unknown",
    }


def audit_payload(data: bytes, chunk_size: int = 4096) -> dict:
    if not data:
        raise ValueError("acoustic payload is empty")
    if chunk_size < 256:
        raise ValueError("chunk_size must be at least 256 bytes")

    histogram = [0] * 256
    for value, count in Counter(data).items():
        histogram[value] = count

    chunks = []
    for offset in range(0, len(data), chunk_size):
        part = data[offset:offset + chunk_size]
        chunks.append({
            "offset": offset,
            "length": len(part),
            "sha256": hashlib.sha256(part).hexdigest(),
            "entropy_bits_per_byte": round(_entropy(part), 6),
            "unique_byte_values": len(set(part)),
        })

    return {
        "format": "khm-r8-opaque-payload-audit-v1",
        "payload_bytes": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),
        "entropy_bits_per_byte": round(_entropy(data), 6),
        "unique_byte_values": len(set(data)),
        "zero_byte_count": histogram[0],
        "byte_histogram": histogram,
        "zero_runs_min_4": _zero_runs(data),
        "candidate_float_views": [
            _candidate_float_scan(data, endian, width)
            for endian in ("little", "big") for width in (4, 8)
        ],
        "chunks": chunks,
        "interpretation": (
            "No internal record layout, compression codec, quantization, HMM "
            "state structure, or parameter meaning has been established."
        ),
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("payload", type=Path, help="raw acoustic_models.bin")
    parser.add_argument("--chunk-size", type=int, default=4096)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    try:
        report = audit_payload(args.payload.read_bytes(), args.chunk_size)
    except (OSError, ValueError) as exc:
        parser.error(str(exc))
    rendered = json.dumps(report, ensure_ascii=False, indent=2)
    if args.output:
        args.output.write_text(rendered + "\n", encoding="utf-8")
    print(rendered)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
