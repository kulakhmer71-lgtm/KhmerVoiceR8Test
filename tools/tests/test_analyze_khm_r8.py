from __future__ import annotations

import pathlib
import sys
import tempfile
import unittest
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from analyze_khm_r8 import inspect_archive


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


class KHMArchiveExporterTests(unittest.TestCase):
    def test_exports_opaque_model_bytes_without_modification(self):
        model = bytes(range(256)) + b"original-model-payload"
        voice = (
            HEADER + b"\xcd\x79\x01\x00\xd0\x00"
            + b"<MODELS>\n" + model + b"</MODELS>\n"
            + COEFFS + b"</FLINT-HMM-VOICE>\n"
        )
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            archive = root / "khm.zip"
            output = root / "out"
            with zipfile.ZipFile(archive, "w") as zf:
                zf.writestr("km-kh-x-khm_8/hmm/model.voice", voice)
            report = inspect_archive(archive, output)
            self.assertEqual((output / "acoustic_models.bin").read_bytes(), model)
            self.assertEqual(report["sections"]["acoustic_models"]["size"], len(model))
            self.assertTrue((output / "analysis.json").is_file())

    def test_requires_exactly_one_voice_file(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            archive = root / "empty.zip"
            with zipfile.ZipFile(archive, "w"):
                pass
            with self.assertRaises(ValueError):
                inspect_archive(archive, root / "out")


if __name__ == "__main__":
    unittest.main()
