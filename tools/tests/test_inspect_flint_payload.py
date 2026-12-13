import unittest

from tools.inspect_flint_payload import audit_payload


class AcousticPayloadAuditTests(unittest.TestCase):
    def test_reports_hash_histogram_and_chunks(self):
        raw = bytes(range(256)) * 4
        report = audit_payload(raw, chunk_size=256)
        self.assertEqual(report["payload_bytes"], 1024)
        self.assertEqual(report["unique_byte_values"], 256)
        self.assertEqual(report["zero_byte_count"], 4)
        self.assertEqual(len(report["chunks"]), 4)
        self.assertEqual(report["chunks"][0]["length"], 256)

    def test_candidate_float_views_are_explicitly_nonsemantic(self):
        report = audit_payload(b"\x00\x00\x80?\x00\x00\x00@", 256)
        self.assertEqual(len(report["candidate_float_views"]), 4)
        self.assertIn("semantics unknown", report["candidate_float_views"][0]["warning"])

    def test_detects_zero_runs(self):
        report = audit_payload(b"abc" + b"\x00" * 8 + b"xyz", 256)
        self.assertEqual(report["zero_runs_min_4"], [{"offset": 3, "length": 8}])

    def test_rejects_empty_payload(self):
        with self.assertRaisesRegex(ValueError, "empty"):
            audit_payload(b"")

    def test_rejects_tiny_chunks(self):
        with self.assertRaisesRegex(ValueError, "at least 256"):
            audit_payload(b"abc", 128)


if __name__ == "__main__":
    unittest.main()
