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
        result = inspector.probe_voice_container(raw, limit=16)
        self.assertEqual(result["total_bytes"], len(raw))
        self.assertEqual(result["prefix_hex"], raw[:16].hex())
        self.assertTrue(result["known_markers"]["phonetic_arts3_at_offset_0"])
        self.assertTrue(result["known_markers"]["flint_hmm_voice_marker_present"])
        self.assertIn("not decoded", result["warning"])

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
