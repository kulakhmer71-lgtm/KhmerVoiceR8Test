#!/usr/bin/env python3
"""Extract and fingerprint the opaque FLINT-HMM sections from a KHM ZIP.

This is a forensic/development tool, not an acoustic decoder. It exports the
original model bytes unchanged so later decoder work can be tested against
stable, reproducible inputs.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import zipfile

from flint_voice_reader import read_flint_voice


def inspect_archive(archive: Path, output: Path, voice_suffix: str | None = None) -> dict:
    output.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(archive, "r") as zf:
        candidates = [
            item for item in zf.infolist()
            if item.filename.lower().endswith(".voice") and not item.is_dir()
        ]
        if voice_suffix:
            candidates = [item for item in candidates if item.filename.endswith(voice_suffix)]
        if len(candidates) != 1:
            raise ValueError(
                f"expected exactly one matching .voice file; found {len(candidates)}"
            )
        info = candidates[0]
        raw = zf.read(info)
        parsed = read_flint_voice(raw)

        files = {
            "pre_models.bin": parsed.pre_models,
            "acoustic_models.bin": parsed.models,
        }
        for filename, payload in files.items():
            (output / filename).write_bytes(payload)

        report = {
            "archive": archive.name,
            "voice_entry": info.filename,
            "voice_entry_size": len(raw),
            "header": parsed.header,
            "sections": {
                "pre_models": {
                    "size": len(parsed.pre_models),
                    "sha256": hashlib.sha256(parsed.pre_models).hexdigest(),
                    "export": "pre_models.bin",
                },
                "acoustic_models": {
                    "size": len(parsed.models),
                    "sha256": hashlib.sha256(parsed.models).hexdigest(),
                    "export": "acoustic_models.bin",
                },
            },
            "window_coefficients": parsed.window_coefficients,
            "diagnostics": parsed.diagnostics,
            "decoder_status": (
                "NOT_DECODED: acoustic model bytes are exported unchanged; "
                "internal compression, parameter packing, HMM state layout, "
                "and waveform synthesis are not yet implemented."
            ),
        }
        (output / "analysis.json").write_text(
            json.dumps(report, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )
        return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path, help="original KHM R8 ZIP")
    parser.add_argument("--out", type=Path, default=Path("khm-r8-analysis"))
    parser.add_argument("--voice-suffix", help="optional exact .voice filename suffix")
    args = parser.parse_args()
    try:
        report = inspect_archive(args.archive, args.out, args.voice_suffix)
    except (OSError, zipfile.BadZipFile, ValueError) as exc:
        parser.exit(1, f"KHM R8 analysis failed: {exc}\n")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    print(f"\nRaw sections exported to: {args.out.resolve()}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
