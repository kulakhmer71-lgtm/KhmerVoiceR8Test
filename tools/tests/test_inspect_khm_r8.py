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

    def test_flint_voice_header_fields(self):
        header = b"""PHONETIC-ARTS3
<FLINT-HMM-VOICE>
<COMPRESSION>
2
</COMPRESSION>
<CHECKSUM>
3197503977
</CHECKSUM>
<DSP>
<VOICE-TYPE>
5
</VOICE-TYPE>
<SAMPLE-RATE>
22050
</SAMPLE-RATE>
<FRAME-PERIOD>
109
</FRAME-PERIOD>
<FREQ-WARPING>
0.460
</FREQ-WARPING>
<MGC-GAMMA-STAGE>
0
</MGC-GAMMA-STAGE>
</DSP>"""
        result = inspector.parse_flint_voice_header(
            header + b"binary-payload</FLINT-HMM-VOICE>"
        )
        self.assertEqual(result["compression"], "2")
        self.assertEqual(result["checksum"], "3197503977")
        self.assertEqual(result["sample_rate"], "22050")
        self.assertEqual(result["frame_period"], "109")
        self.assertEqual(result["payload_bytes"], len(b"binary-payload</FLINT-HMM-VOICE>"))
        self.assertTrue(result["has_flint_footer"])

    def test_flint_voice_header_rejects_truncation(self):
        with self.assertRaises(ValueError):
            inspector.parse_flint_voice_header(b"PHONETIC-ARTS3<FLINT-HMM-VOICE>")

    def test_pipeline_resource_inventory(self):
        pipeline = (
            'resource {\\n name: "voice"\\n classname: "HmmVoiceResource"\\n'
            ' params {\\n data_source {\\n path: "voice.voice"\\n }\\n }\\n}\\n'
            'resource {\\n name: "lexicon"\\n classname: "LexiconResource"\\n'
            ' params {\\n data_source {\\n path: "lexicon.blex"\\n }\\n }\\n}\\n'
        )
        self.assertEqual(
            inspector.extract_pipeline_resources(pipeline),
            [
                {"name": "voice", "class": "HmmVoiceResource", "paths": ["voice.voice"]},
                {"name": "lexicon", "class": "LexiconResource", "paths": ["lexicon.blex"]},
            ],
        )


if __name__ == "__main__":
    unittest.main()
