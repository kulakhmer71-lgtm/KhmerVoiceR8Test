#!/usr/bin/env python3
"""Evidence-only codec/checksum probe for a FLINT-HMM voice container.

This utility never changes the source voice. It tests only standard codecs
whose signatures or documented stream boundaries can be checked safely.
A failed probe does not imply that the proprietary Compression=2 codec is
corrupt; it means the codec is not identified by these standard probes.
"""
from __future__ import annotations
import argparse
import bz2
import gzip
import hashlib
import json
import lzma
import pathlib
import struct
import zlib

from flint_voice_reader import read_flint_voice
from inspect_flint_pre_models import parse_pre_models

MAX_OUTPUT = 16 * 1024 * 1024


def _bounded_decompress(kind: str, data: bytes, raw: bool = False) -> dict:
    try:
        if kind == "zlib":
            obj = zlib.decompressobj(-15 if raw else zlib.MAX_WBITS)
            out = obj.decompress(data, MAX_OUTPUT + 1)
            if len(out) > MAX_OUTPUT:
                return {"ok": False, "reason": "output_limit_exceeded"}
            if not obj.eof:
                return {"ok": False, "reason": "stream_not_complete"}
        elif kind == "gzip":
            obj = zlib.decompressobj(16 + zlib.MAX_WBITS)
            out = obj.decompress(data, MAX_OUTPUT + 1)
            if len(out) > MAX_OUTPUT:
                return {"ok": False, "reason": "output_limit_exceeded"}
            if not obj.eof:
                return {"ok": False, "reason": "stream_not_complete"}
        elif kind == "bz2":
            obj = bz2.BZ2Decompressor()
            out = obj.decompress(data, max_length=MAX_OUTPUT + 1)
            if len(out) > MAX_OUTPUT:
                return {"ok": False, "reason": "output_limit_exceeded"}
            if not obj.eof:
                return {"ok": False, "reason": "stream_not_complete"}
        elif kind == "xz":
            obj = lzma.LZMADecompressor()
            out = obj.decompress(data, max_length=MAX_OUTPUT + 1)
            if len(out) > MAX_OUTPUT:
                return {"ok": False, "reason": "output_limit_exceeded"}
            if not obj.eof:
                return {"ok": False, "reason": "stream_not_complete"}
        else:
            raise ValueError(kind)
        return {
            "ok": True, "decoded_bytes": len(out),
            "decoded_sha256": hashlib.sha256(out).hexdigest(),
            "unused_input_bytes": len(getattr(obj, "unused_data", b"")),
        }
    except (zlib.error, OSError, EOFError, ValueError, lzma.LZMAError) as exc:
        return {"ok": False, "reason": type(exc).__name__}


def _checksum_candidates(value: int, ranges: dict[str, bytes]) -> list[dict]:
    matches = []
    for name, data in ranges.items():
        crc = zlib.crc32(data) & 0xffffffff
        adler = zlib.adler32(data) & 0xffffffff
        if crc == value:
            matches.append({"algorithm": "crc32", "range": name})
        if adler == value:
            matches.append({"algorithm": "adler32", "range": name})
        if len(data) >= 4:
            for endian, fmt in (("little", "<I"), ("big", ">I")):
                if struct.unpack(fmt, data[:4])[0] == value:
                    matches.append({"algorithm": "stored-u32-prefix", "range": name, "endian": endian})
    return matches


def probe(data: bytes) -> dict:
    parsed = read_flint_voice(data)
    pre = parse_pre_models(parsed.pre_models)
    models = parsed.models
    ranges = {
        "complete_voice_file": data,
        "text_header": data[:parsed.header["header_bytes"]],
        "pre_models_block": parsed.pre_models,
        "byte_table": pre.byte_table,
        "label_blob": pre.label_blob,
        "opaque_pre_models_tail": pre.opaque_numeric_payload,
        "MODELS_payload": models,
    }

    candidates = []
    for name, blob in ranges.items():
        signatures = (
            ("gzip", b"\\x1f\\x8b"),
            ("bz2", b"BZh"),
            ("xz", b"\\xfd7zXZ\\x00"),
        )
        for kind, magic in signatures:
            start = 0
            while True:
                offset = blob.find(magic, start)
                if offset < 0:
                    break
                result = _bounded_decompress(kind, blob[offset:])
                if result["ok"]:
                    candidates.append({"range": name, "offset": offset, "codec": kind, **result})
                start = offset + 1
        # zlib streams have a two-byte CMF/FLG header with a divisible-by-31 check.
        for offset in range(max(0, len(blob) - 1)):
            cmf, flg = blob[offset], blob[offset + 1]
            if (cmf & 0x0f) == 8 and (cmf >> 4) <= 7 and ((cmf << 8) | flg) % 31 == 0:
                result = _bounded_decompress("zlib", blob[offset:])
                if result["ok"]:
                    candidates.append({"range": name, "offset": offset, "codec": "zlib", **result})

    raw_deflate = []
    for name in ("MODELS_payload", "opaque_pre_models_tail"):
        result = _bounded_decompress("zlib", ranges[name], raw=True)
        if result["ok"]:
            raw_deflate.append({"range": name, "offset": 0, "codec": "raw-deflate", **result})

    return {
        "format": "flint-hmm-standard-codec-probe-v1",
        "file_bytes": len(data),
        "compression_declared": parsed.header["compression_declared"],
        "checksum_declared_u32": parsed.header["checksum_declared"],
        "model_payload_bytes": len(models),
        "model_payload_sha256": hashlib.sha256(models).hexdigest(),
        "pre_models": pre.diagnostics,
        "checksum_matches": _checksum_candidates(parsed.header["checksum_declared"], ranges),
        "standard_compression_matches": candidates + raw_deflate,
        "tested_codecs": ["zlib", "raw-deflate at verified section starts", "gzip", "bzip2", "xz"],
        "interpretation": (
            "A match identifies only a standard codec stream at the reported boundary. "
            "No match leaves the vendor Compression=2 encoding unidentified; it does "
            "not justify guessing an HMM record layout or generating PCM."
        ),
    }


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("voice", type=pathlib.Path)
    ap.add_argument("--output", type=pathlib.Path)
    args = ap.parse_args()
    report = probe(args.voice.read_bytes())
    rendered = json.dumps(report, ensure_ascii=False, indent=2)
    if args.output:
        args.output.write_text(rendered + "\\n", encoding="utf-8")
    print(rendered)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
