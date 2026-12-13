#!/usr/bin/env python3
"""Unit tests for the original FLINT-HMM envelope reader."""
from __future__ import annotations
import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from flint_voice_reader import read_flint_voice


HEADER = (
    b"PHONETIC-ARTS3\r\n<FLINT-HMM-VOICE>\n"
    b"<COMPRESSION>\n2\n</COMPRESSION>\n<CHECKSUM>\n1234\n</CHECKSUM>\n"
    b"<DSP>\n<VOICE-TYPE>\n5\n</VOICE-TYPE>\n"
    b"<SAMPLE-RATE>\n22050\n</SAMPLE-RATE>\n"
    b"<FRAME-PERIOD>\n109\n</FRAME-PERIOD>\n"
    b"<FREQ-WARPING>\n0.460\n</FREQ-WARPING>\n"
    b"<MGC-GAMMA-STAGE>\n0\n</MGC-GAMMA-STAGE>\n</DSP>\n"
)
COEFFS = (
    b"<WINDOW-COEFFS>\n"
    b"<mcp>\n1 1.0\n3 -0.5 0.0 0.5\n3 1.0 -2.0 1.0\n</mcp>\n"
    b"<me>\n1 1.0\n3 -0.5 0.0 0.5\n3 1.0 -2.0 1.0\n</me>\n"
    b"<lf0>\n1 1.0\n3 -0.5 0.0 0.5\n3 1.0 -2.0 1.0\n</lf0>\n"
    b"</WINDOW-COEFFS>\n"
)


class FlintVoiceReaderTests(unittest.TestCase):
    def make_voice(self, model=b"\x05\x00\x01\xff"):
        return (
            HEADER + b"\xcd\x79\x01\x00\xd0\x00"
            + b"<MODELS>\n" + model + b"</MODELS>\n"
            + COEFFS + b"</FLINT-HMM-VOICE>\n"
        )

    def test_reads_sections_and_preserves_model_bytes(self):
        model = bytes(range(256)) + b"\x00\xffmodel"
        parsed = read_flint_voice(self.make_voice(model))
        self.assertEqual(parsed.models, model)
        self.assertEqual(parsed.header["sample_rate_hz"], 22050)
        self.assertEqual(parsed.window_coefficients["mcp"][0], [1.0])
        self.assertEqual(parsed.window_coefficients["me"][1], [-0.5, 0.0, 0.5])
        self.assertEqual(parsed.window_coefficients["lf0"][2], [1.0, -2.0, 1.0])
        self.assertEqual(parsed.diagnostics["pre_models_first_4_bytes_le"], 96717)
        self.assertEqual(parsed.diagnostics["pre_models_next_2_bytes_le"], 208)

    def test_rejects_missing_models_close(self):
        with self.assertRaises(ValueError):
            read_flint_voice(self.make_voice().replace(b"</MODELS>", b"", 1))

    def test_rejects_bad_coefficient_row(self):
        broken = self.make_voice().replace(
            b"3 -0.5 0.0 0.5", b"4 -0.5 0.0 0.5", 1
        )
        with self.assertRaises(ValueError):
            read_flint_voice(broken)

    def test_rejects_non_whitespace_after_voice_close(self):
        with self.assertRaises(ValueError):
            read_flint_voice(self.make_voice() + b"unexpected")


if __name__ == "__main__":
    unittest.main()
