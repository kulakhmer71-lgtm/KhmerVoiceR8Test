#!/usr/bin/env python3
import pathlib
import sys
import unittest
import gzip
import bz2
import lzma
import zlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
from probe_flint_model_encodings import _bounded_decompress


class CodecProbeTests(unittest.TestCase):
    def test_zlib(self):
        raw = b"model-data" * 100
        self.assertTrue(_bounded_decompress("zlib", zlib.compress(raw))["ok"])

    def test_gzip(self):
        raw = b"model-data" * 100
        self.assertTrue(_bounded_decompress("gzip", gzip.compress(raw))["ok"])

    def test_bzip2(self):
        raw = b"model-data" * 100
        self.assertTrue(_bounded_decompress("bz2", bz2.compress(raw))["ok"])

    def test_xz(self):
        raw = b"model-data" * 100
        self.assertTrue(_bounded_decompress("xz", lzma.compress(raw))["ok"])

    def test_rejects_unrecognized_bytes(self):
        self.assertFalse(_bounded_decompress("zlib", b"not a stream")["ok"])


if __name__ == "__main__":
    unittest.main()
