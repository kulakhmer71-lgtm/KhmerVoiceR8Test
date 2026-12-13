#!/usr/bin/env python3
"""Read-only structural/conformance inspector for the original Khmer R8 ZIP.

This tool validates known container/configuration invariants only. It does not
decode proprietary model resources, synthesize speech, or modify the archive.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
import zipfile
from pathlib import PurePosixPath

VOICE_ID = "km-kh-x-khm"
LOCALE = "km-KH"
REVISION = 8
VOICE_HEADER = b"PHONETIC-ARTS3"
BLEX_HEADER = b"PHONETIC_ARTS lexicon\nFormat 05\n"
G2P_TYPE = b"compact_low_order_1124_shrunk_array"
EXPECTED_STREAMS = [
    "CopyStream",
    "WordUnigramSegmenterStream",
    "RewriteStream",
    "TokenizeAndClassifyGrmStream",
    "VerbalizeGrmStream",
    "BasicPronounceStream",
    "AddSpecificationStream",
    "NewUtteranceToPatts2ConverterStream",
    "Patts2UtteranceToEventStream",
    "Patts1HybridSynthesizerStream",
    "CopyStream",
]
REQUIRED = [
    "voice_metadata",
    "hmm/voice_metadata",
    "hmm/project_hq",
    "hmm/pipeline",
    "hmm/phonology.pb",
    "hmm/phonology.cfg",
    "hmm/engine_config_km_kh.pb",
    "hmm/phoneme_hmm.params",
    "hmm/compile_hmm_phoneme.cfg",
    "hmm/engine_hmm_22050_vocaine-embedded_mcep.cfg",
    "hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice",
    "hmm/g2p_m3_syls0_stress0_km-KH.fst",
    "hmm/compressed_lexicon_km_kh.blex",
    "hmm/rewrite_android.far",
    "hmm/tokenize_and_classify_android.far",
    "hmm/verbalize_android.far",
    "hmm/km_verbalize_spec.pb",
    "hmm/textnorm_params.pb",
]


def decode_metadata_identity(data: bytes) -> dict:
    """Decode only top-level protobuf fields confirmed by the app validator."""
    pos = 0
    values = {"revision": None, "voice_id": None, "locale": None}

    def varint() -> int:
        nonlocal pos
        value = 0
        shift = 0
        while pos < len(data) and shift < 64:
            b = data[pos]
            pos += 1
            value |= (b & 0x7F) << shift
            if not b & 0x80:
                return value
            shift += 7
        raise ValueError("malformed protobuf varint")

    while pos < len(data):
        tag = varint()
        field, wire = tag >> 3, tag & 7
        if field == 0:
            raise ValueError("protobuf field zero")
        if wire == 0:
            value = varint()
            if field == 3:
                values["revision"] = value
        elif wire == 1:
            pos += 8
        elif wire == 2:
            length = varint()
            if length > len(data) - pos:
                raise ValueError("protobuf length exceeds metadata")
            raw = data[pos:pos + length]
            pos += length
            if field in (9, 14):
                text = raw.decode("utf-8")
                values["voice_id" if field == 9 else "locale"] = text
        elif wire == 5:
            pos += 4
        else:
            raise ValueError(f"unsupported protobuf wire type {wire}")
        if pos > len(data):
            raise ValueError("protobuf field exceeds metadata")
    return values


def extract_pipeline_streams(pipeline: str) -> list[str]:
    """Return stream classnames only, excluding later resource declarations."""
    stream_section = pipeline.split("resource {", 1)[0]
    return re.findall(r'classname:\s*"([^"]+)"', stream_section)


def parse_flint_voice_header(data: bytes) -> dict:
    """Parse the textual FLINT header, but leave its binary payload opaque.

    The payload offset is the byte immediately following the closing DSP tag
    and its line ending. Compression is reported as a declared value only;
    no compression codec or model-field layout is inferred.
    """
    if not data.startswith(VOICE_HEADER):
        raise ValueError("missing PHONETIC-ARTS3 signature")
    end = data.find(b"</DSP>")
    if end < 0:
        raise ValueError("missing FLINT DSP header terminator")
    payload_offset = end + len(b"</DSP>")
    if data[payload_offset:payload_offset + 2] == b"\r\n":
        payload_offset += 2
    elif data[payload_offset:payload_offset + 1] == b"\n":
        payload_offset += 1
    header = data[:payload_offset].decode("ascii")
    if "<FLINT-HMM-VOICE>" not in header:
        raise ValueError("missing FLINT-HMM-VOICE marker")

    def value(tag: str) -> str:
        match = re.search(
            rf"<{re.escape(tag)}>\s*(.*?)\s*</{re.escape(tag)}>",
            header,
            flags=re.DOTALL,
        )
        if not match:
            raise ValueError(f"missing or malformed {tag} field")
        return match.group(1).strip()

    try:
        result = {
            "compression_declared": int(value("COMPRESSION")),
            "checksum_declared": int(value("CHECKSUM")),
            "voice_type": int(value("VOICE-TYPE")),
            "sample_rate_hz": int(value("SAMPLE-RATE")),
            "frame_period": int(value("FRAME-PERIOD")),
            "frequency_warping": float(value("FREQ-WARPING")),
            "mgc_gamma_stage": int(value("MGC-GAMMA-STAGE")),
            "header_bytes": payload_offset,
            "payload_bytes": len(data) - payload_offset,
        }
    except ValueError as exc:
        raise ValueError(f"invalid FLINT header value: {exc}") from exc
    return result


def probe_voice_container(data: bytes, limit: int = 96) -> dict:
    """Return raw prefix plus safely parsed text-header fields."""
    prefix = data[:limit]
    printable = "".join(chr(byte) if 32 <= byte < 127 else "." for byte in prefix)
    try:
        parsed_header = parse_flint_voice_header(data)
        parse_error = None
    except ValueError as exc:
        parsed_header = None
        parse_error = str(exc)
    payload_offset = parsed_header["header_bytes"] if parsed_header else None
    payload = data[payload_offset:] if payload_offset is not None else b""
    payload_histogram = [0] * 256
    for byte in payload:
        payload_histogram[byte] += 1
    payload_entropy_bits = 0.0
    if payload:
        import math
        for count in payload_histogram:
            if count:
                probability = count / len(payload)
                payload_entropy_bits -= probability * math.log2(probability)

    return {
        "total_bytes": len(data),
        "prefix_bytes_reported": len(prefix),
        "prefix_hex": prefix.hex(),
        "prefix_ascii_preview": printable,
        "known_markers": {
            "phonetic_arts3_at_offset_0": data.startswith(VOICE_HEADER),
            "flint_hmm_voice_marker_present": b"<FLINT-HMM-VOICE>" in data[:limit],
        },
        "parsed_text_header": parsed_header,
        "header_parse_error": parse_error,
        "payload_audit": {
            "offset": payload_offset,
            "bytes": len(payload),
            "sha256": hashlib.sha256(payload).hexdigest() if payload else None,
            "unique_byte_values": sum(1 for count in payload_histogram if count),
            "shannon_entropy_bits_per_byte": round(payload_entropy_bits, 6),
            "first_64_bytes_hex": payload[:64].hex(),
            "note": "Descriptive statistics only; no compression or HMM field layout is inferred.",
        },
        "warning": "Only the textual header is parsed; the binary acoustic payload remains undecoded.",
    }


def inspect(path: str) -> dict:
    report = {
        "archive": path,
        "checks": {},
        "errors": [],
        "synthesis_ready": False,
        "note": "Structural checks only; this tool does not decode or synthesize R8 speech.",
    }

    def check(name: str, ok: bool, detail: str) -> None:
        report["checks"][name] = {"ok": bool(ok), "detail": detail}
        if not ok:
            report["errors"].append(name)

    with open(path, "rb") as f:
        digest = hashlib.sha256(f.read()).hexdigest()
    report["sha256"] = digest

    try:
        with zipfile.ZipFile(path) as archive:
            bad = archive.testzip()
            check("zip_integrity", bad is None, "CRC validation passed" if bad is None else f"bad entry: {bad}")
            entries = [n for n in archive.namelist() if not n.endswith("/")]
            roots = {PurePosixPath(n).parts[0] for n in entries}
            check("single_voice_root", len(roots) == 1, f"roots={sorted(roots)}")
            root = next(iter(roots)) if len(roots) == 1 else ""
            files = {PurePosixPath(n).relative_to(root).as_posix(): n for n in entries} if root else {}
            missing = [name for name in REQUIRED if name not in files]
            check("required_resources", not missing, "all 18 expected resources present" if not missing else f"missing={missing}")
            if missing:
                return report

            metadata = decode_metadata_identity(archive.read(files["voice_metadata"]))
            identity_ok = (
                metadata["revision"] == REVISION
                and metadata["voice_id"] == VOICE_ID
                and metadata["locale"] == LOCALE
            )
            check("voice_identity", identity_ok, json.dumps(metadata, ensure_ascii=False))

            pipeline = archive.read(files["hmm/pipeline"]).decode("utf-8")
            streams = extract_pipeline_streams(pipeline)
            check("pipeline_stream_order", streams == EXPECTED_STREAMS, json.dumps(streams))
            connected = re.findall(r'from:\s*"([^"]+)"\s*to:\s*"([^"]+)"', pipeline)
            check("pipeline_connections", len(connected) == 10, f"{len(connected)} stream connections found")

            phonology = archive.read(files["hmm/phonology.cfg"]).decode("utf-8")
            all_phones = re.search(r'phone_defs\.all\s*\{([^}]*)\}', phonology)
            phones = re.findall(r'"([^"]+)"', all_phones.group(1)) if all_phones else []
            check("phonology_inventory", bool(phones), f"{len(phones)} phone labels declared")

            params = archive.read(files["hmm/phoneme_hmm.params"]).decode("utf-8")
            context = re.search(r"context_size:\s*(\d+)", params)
            check("triphone_context", bool(context and int(context.group(1)) == 1),
                  f"context_size={context.group(1) if context else 'not found'}")

            runtime = archive.read(files["hmm/engine_hmm_22050_vocaine-embedded_mcep.cfg"]).decode("utf-8")
            rate = re.search(r"engine_sample_rate\s+(\d+)", runtime)
            excitation = re.search(r'hmms\.excitation_type\s+"([^"]+)"', runtime)
            sample_ok = bool(rate and int(rate.group(1)) == 22050)
            check("sample_rate", sample_ok, f"engine_sample_rate={rate.group(1) if rate else 'not found'}")
            check("vocoder_config", bool(excitation and excitation.group(1) == "vocaine_mcep_band_ap"),
                  f"excitation={excitation.group(1) if excitation else 'not found'}")

            voice = archive.read(files["hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice"])
            g2p = archive.read(files["hmm/g2p_m3_syls0_stress0_km-KH.fst"])
            blex = archive.read(files["hmm/compressed_lexicon_km_kh.blex"])
            check("acoustic_voice_header", voice.startswith(VOICE_HEADER), f"header={voice[:len(VOICE_HEADER)]!r}; bytes={len(voice)}")
            report["acoustic_voice_probe"] = probe_voice_container(voice)
            parsed = report["acoustic_voice_probe"]["parsed_text_header"]
            check("flint_text_header", parsed is not None,
                  json.dumps(parsed) if parsed is not None else report["acoustic_voice_probe"]["header_parse_error"])
            check("voice_header_matches_runtime", bool(parsed and parsed["sample_rate_hz"] == (int(rate.group(1)) if rate else -1)),
                  "FLINT header sample rate matches runtime config" if parsed else "FLINT header could not be parsed")
            check("g2p_serialized_type", G2P_TYPE in g2p[:128], f"custom type marker present; bytes={len(g2p)}")
            check("blex_header", blex.startswith(BLEX_HEADER), f"Format 05 header; bytes={len(blex)}")

            report["summary"] = {
                "root": root,
                "file_count": len(entries),
                "phone_count": len(phones),
                "phones": phones,
                "sample_rate_hz": int(rate.group(1)) if rate else None,
                "g2p_serialized_type": G2P_TYPE.decode("ascii"),
                "lexicon_format": "Phonetic Arts BLEX Format 05",
            }
    except (OSError, zipfile.BadZipFile, KeyError, ValueError, UnicodeDecodeError) as exc:
        report["errors"].append(f"inspection_exception: {type(exc).__name__}: {exc}")

    return report


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", help="path to the original khm.zip")
    args = parser.parse_args()
    result = inspect(args.archive)
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0 if not result["errors"] else 1


if __name__ == "__main__":
    sys.exit(main())
