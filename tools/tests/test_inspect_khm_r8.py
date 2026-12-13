#!/usr/bin/env python3
"""Unit tests for the Khmer R8 read-only archive inspector."""
from __future__ import annotations
import importlib.util
import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
MODULE_PATH = ROOT / "tools" / "inspect_khm_r8.py"
spec = importlib.util.spec_from_file_location("inspect_khm_r8", MODULE_PATH)
inspector = importlib.util.module_from_spec(spec)
assert spec.loader is not None
sys.modules[spec.name] = inspector
spec.loader.exec_module(inspector)


def varint(value: int) -> bytes:
    out = bytearray()
    while value > 0x7F:
        out.append((value & 0x7F) | 0x80)
        value >>= 7
    out.append(value)
    return bytes(out)


def length_field(number: int, value: bytes) -> bytes:
    return varint((number << 3) | 2) + varint(len(value)) + value


class InspectorTests(unittest.TestCase):
    def test_metadata_identity_fields(self):
        encoded = varint(24) + varint(8) + length_field(9, b"km-kh-x-khm") + length_field(14, b"km-KH")
        self.assertEqual(
            inspector.decode_metadata_identity(encoded),
            {"revision": 8, "voice_id": "km-kh-x-khm", "locale": "km-KH"},
        )

    def test_voice_container_probe_reports_raw_bytes_only(self):
        raw = b"PHONETIC-ARTS3<FLINT-HMM-VOICE>" + bytes([0, 1, 255])
        result = inspector.probe_voice_container(raw, limit=96)
        self.assertEqual(result["total_bytes"], len(raw))
        self.assertEqual(result["prefix_hex"], raw[:96].hex())
        self.assertTrue(result["known_markers"]["phonetic_arts3_at_offset_0"])
        self.assertTrue(result["known_markers"]["flint_hmm_voice_marker_present"])
        self.assertIn("undecoded", result["warning"])

    def test_flint_header_parses_declared_fields_without_decoding_payload(self):
        header = (
            b"PHONETIC-ARTS3\r\n"
            b"<FLINT-HMM-VOICE>\n"
            b"<COMPRESSION>\n2\n</COMPRESSION>\n"
            b"<CHECKSUM>\n1234\n</CHECKSUM>\n"
            b"<DSP>\n"
            b"<VOICE-TYPE>\n5\n</VOICE-TYPE>\n"
            b"<SAMPLE-RATE>\n22050\n</SAMPLE-RATE>\n"
            b"<FRAME-PERIOD>\n109\n</FRAME-PERIOD>\n"
            b"<FREQ-WARPING>\n0.460\n</FREQ-WARPING>\n"
            b"<MGC-GAMMA-STAGE>\n0\n</MGC-GAMMA-STAGE>\n"
            b"</DSP>\n"
        )
        result = inspector.parse_flint_voice_header(header + b"\x01\x02payload")
        self.assertEqual(result["compression_declared"], 2)
        self.assertEqual(result["sample_rate_hz"], 22050)
        self.assertEqual(result["frame_period"], 109)
        self.assertEqual(result["frequency_warping"], 0.460)
        self.assertEqual(result["header_bytes"], len(header))
        self.assertEqual(result["payload_bytes"], 9)
        payload_audit = inspector.probe_voice_container(header + b"\x01\x02payload")["payload_audit"]
        self.assertEqual(payload_audit["offset"], len(header))
        self.assertEqual(payload_audit["bytes"], 9)
        self.assertEqual(payload_audit["unique_byte_values"], len(set(b"\x01\x02payload")))
        self.assertEqual(payload_audit["first_64_bytes_hex"], b"\x01\x02payload".hex())
        self.assertEqual(len(payload_audit["sha256"]), 64)
        self.assertIn("no compression or HMM field layout is inferred", payload_audit["note"])

    def test_pipeline_excludes_resource_classnames(self):
        pipeline = (
            'stream { classname: "CopyStream" }\n'
            'stream { classname: "Patts1HybridSynthesizerStream" }\n'
            'resource { classname: "EngineConfig" }\n'
            'resource { classname: "HmmVoiceResource" }\n'
        )
        self.assertEqual(
            inspector.extract_pipeline_streams(pipeline),
            ["CopyStream", "Patts1HybridSynthesizerStream"],
        )

    def test_pipeline_preserves_stream_order(self):
        pipeline = (
            'stream { classname: "CopyStream" }\n'
            'stream { classname: "BasicPronounceStream" }\n'
            'resource { classname: "LexiconResource" }\n'
        )
        self.assertEqual(
            inspector.extract_pipeline_streams(pipeline),
            ["CopyStream", "BasicPronounceStream"],
        )


if __name__ == "__main__":
    unittest.main()
