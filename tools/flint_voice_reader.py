#!/usr/bin/env python3
"""Original read-only parser for the confirmed outer FLINT-HMM voice envelope.

The compressed acoustic model bytes remain opaque until their internal encoding
is established from evidence; this module never guesses a codec or HMM layout.
"""
from __future__ import annotations
from dataclasses import dataclass
import hashlib
import re
import struct
import sys
from pathlib import Path

VOICE_SIGNATURE = b"PHONETIC-ARTS3"
MODELS_OPEN = b"<MODELS>"
MODELS_CLOSE = b"</MODELS>"
WINDOW_OPEN = b"<WINDOW-COEFFS>"
WINDOW_CLOSE = b"</WINDOW-COEFFS>"
VOICE_CLOSE = b"</FLINT-HMM-VOICE>"


@dataclass(frozen=True)
class FlintVoice:
    header: dict
    pre_models: bytes
    models: bytes
    window_coefficients: dict[str, list[list[float]]]
    trailing: bytes
    diagnostics: dict


def _parse_header(data: bytes) -> dict:
    if not data.startswith(VOICE_SIGNATURE):
        raise ValueError("missing PHONETIC-ARTS3 signature")
    end = data.find(b"</DSP>")
    if end < 0:
        raise ValueError("missing FLINT DSP header terminator")
    header_end = end + len(b"</DSP>")
    if data[header_end:header_end + 2] == b"\r\n":
        header_end += 2
    elif data[header_end:header_end + 1] == b"\n":
        header_end += 1
    try:
        header_text = data[:header_end].decode("ascii")
    except UnicodeDecodeError as exc:
        raise ValueError("FLINT text header is not ASCII") from exc
    if "<FLINT-HMM-VOICE>" not in header_text:
        raise ValueError("missing FLINT-HMM-VOICE marker")

    def field(tag: str) -> str:
        match = re.search(
            r"<" + re.escape(tag) + r">\s*(.*?)\s*</" + re.escape(tag) + r">",
            header_text, flags=re.DOTALL
        )
        if not match:
            raise ValueError("missing or malformed " + tag + " field")
        return match.group(1).strip()

    try:
        return {
            "compression_declared": int(field("COMPRESSION")),
            "checksum_declared": int(field("CHECKSUM")),
            "voice_type": int(field("VOICE-TYPE")),
            "sample_rate_hz": int(field("SAMPLE-RATE")),
            "frame_period": int(field("FRAME-PERIOD")),
            "frequency_warping": float(field("FREQ-WARPING")),
            "mgc_gamma_stage": int(field("MGC-GAMMA-STAGE")),
            "header_bytes": header_end,
        }
    except ValueError as exc:
        raise ValueError("invalid FLINT header value: " + str(exc)) from exc


def _parse_coefficients(section: bytes) -> dict[str, list[list[float]]]:
    try:
        text = section.decode("ascii")
    except UnicodeDecodeError as exc:
        raise ValueError("WINDOW-COEFFS section is not ASCII") from exc
    result = {}
    for name in ("mcp", "me", "lf0"):
        match = re.search(
            r"<" + name + r">\s*(.*?)\s*</" + name + r">",
            text, flags=re.DOTALL
        )
        if not match:
            raise ValueError("missing " + name + " coefficient block")
        rows = []
        for line_number, line in enumerate(match.group(1).splitlines(), 1):
            fields = line.split()
            if not fields:
                continue
            try:
                count = int(fields[0])
                values = [float(item) for item in fields[1:]]
            except ValueError as exc:
                raise ValueError("invalid " + name + " row " + str(line_number)) from exc
            if count <= 0 or count != len(values):
                raise ValueError(
                    name + " row " + str(line_number) + ": declared "
                    + str(count) + ", found " + str(len(values)) + " values"
                )
            rows.append(values)
        if not rows:
            raise ValueError("empty " + name + " coefficient block")
        result[name] = rows
    return result


def read_flint_voice(data: bytes) -> FlintVoice:
    """Parse known section boundaries and preserve all opaque bytes exactly."""
    header = _parse_header(data)
    header_end = header["header_bytes"]
    models_open = data.find(MODELS_OPEN, header_end)
    models_close = data.find(MODELS_CLOSE, models_open + len(MODELS_OPEN))
    window_open = data.find(WINDOW_OPEN, models_close + len(MODELS_CLOSE))
    window_close = data.find(WINDOW_CLOSE, window_open + len(WINDOW_OPEN))
    voice_close = data.find(VOICE_CLOSE, window_close + len(WINDOW_CLOSE))
    if min(models_open, models_close, window_open, window_close, voice_close) < 0:
        raise ValueError("missing or out-of-order FLINT-HMM section marker")

    content_start = models_open + len(MODELS_OPEN)
    if data[content_start:content_start + 2] == b"\r\n":
        content_start += 2
    elif data[content_start:content_start + 1] == b"\n":
        content_start += 1
    if not (header_end <= models_open < content_start <= models_close
            < window_open < window_close < voice_close):
        raise ValueError("invalid FLINT-HMM section boundaries")

    pre_models = data[header_end:models_open]
    models = data[content_start:models_close]
    coeff_section = data[window_open:window_close]
    trailing = data[voice_close + len(VOICE_CLOSE):]
    if trailing.strip(b" \t\r\n"):
        raise ValueError("unexpected data after FLINT-HMM closing tag")
    prefix_u32 = struct.unpack("<I", pre_models[:4])[0] if len(pre_models) >= 4 else None
    prefix_u16 = struct.unpack("<H", pre_models[4:6])[0] if len(pre_models) >= 6 else None
    diagnostics = {
        "header_bytes": header_end,
        "pre_models_bytes": len(pre_models),
        "models_marker_offset": models_open,
        "models_bytes": len(models),
        "window_coefficients_bytes": len(coeff_section),
        "trailing_bytes": len(trailing),
        "pre_models_first_4_bytes_le": prefix_u32,
        "pre_models_next_2_bytes_le": prefix_u16,
        "models_sha256": hashlib.sha256(models).hexdigest(),
        "note": (
            "Prefix integers are raw observations only. Model bytes are preserved "
            "byte-for-byte; no codec, quantization, HMM layout, or waveform method "
            "is inferred."
        ),
    }
    return FlintVoice(
        header, pre_models, models, _parse_coefficients(coeff_section),
        trailing, diagnostics
    )


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: flint_voice_reader.py path/to/voice.voice", file=sys.stderr)
        return 2
    try:
        parsed = read_flint_voice(Path(sys.argv[1]).read_bytes())
    except (OSError, ValueError) as exc:
        print("FLINT read failed: " + str(exc), file=sys.stderr)
        return 1
    import json
    print(json.dumps({
        "header": parsed.header,
        "window_coefficients": parsed.window_coefficients,
        "diagnostics": parsed.diagnostics,
    }, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
