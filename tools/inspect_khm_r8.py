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
    """Read the ASCII preamble and keep the compressed acoustic payload opaque."""
    if not data.startswith(VOICE_HEADER):
        raise ValueError("missing PHONETIC-ARTS3 signature")
    marker = b"</DSP>"
    end = data.find(marker)
    if end < 0:
        raise ValueError("FLINT voice header has no </DSP> terminator")
    header_end = end + len(marker)
    header = data[:header_end].decode("ascii")
    fields = {}
    tags = ("COMPRESSION", "CHECKSUM", "VOICE-TYPE", "SAMPLE-RATE",
            "FRAME-PERIOD", "FREQ-WARPING", "MGC-GAMMA-STAGE")
    for tag in tags:
        match = re.search(r"<" + re.escape(tag) + r">\s*(.*?)\s*</" + re.escape(tag) + r">", header, re.S)
        if not match:
            raise ValueError(f"missing {tag} field in FLINT voice header")
        fields[tag.lower().replace("-", "_")] = match.group(1).strip()
    fields["header_bytes"] = header_end
    fields["payload_bytes"] = len(data) - header_end
    fields["has_flint_footer"] = data.rstrip().endswith(b"</FLINT-HMM-VOICE>")
    return fields


def extract_pipeline_resources(pipeline: str) -> list[dict]:
    """Extract resource names/classes and file paths from the pipeline text."""
    resources = []
    for block in re.findall(r"resource\s*\{(.*?)\n\}", pipeline, re.S):
        name = re.search(r'name:\s*"([^"]+)"', block)
        classname = re.search(r'classname:\s*"([^"]+)"', block)
        paths = re.findall(r'path:\s*"([^"]+)"', block)
        if name and classname:
            resources.append({"name": name.group(1), "class": classname.group(1), "paths": paths})
    return resources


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
            resources = extract_pipeline_resources(pipeline)
            check("pipeline_resource_inventory", len(resources) >= 15,
                  f"{len(resources)} pipeline resources inventoried")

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
            voice_header = {}
            try:
                voice_header = parse_flint_voice_header(voice)
                header_ok = (int(voice_header["sample_rate"]) == 22050
                             and int(voice_header["frame_period"]) == 109
                             and voice_header["has_flint_footer"]
                             and voice_header["payload_bytes"] > 0)
                check("flint_voice_header_fields", header_ok, json.dumps(voice_header))
            except (ValueError, UnicodeDecodeError) as exc:
                check("flint_voice_header_fields", False, str(exc))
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
                "voice_container": voice_header,
                "pipeline_streams": streams,
                "pipeline_resources": resources,
                "pipeline_connections": connected,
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
