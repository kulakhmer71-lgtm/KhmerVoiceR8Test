import unittest

from tools.inspect_flint_pre_models import parse_pre_models


class PreModelsReaderTests(unittest.TestCase):
    def make_block(self):
        table = bytes(range(1, 209))
        labels = b"phone-a**phone-b**silence"
        opaque = bytes([1, 2, 0, 255, 17, 33])
        body = table + labels + opaque
        prefix = (len(body) - 4).to_bytes(4, "little")
        prefix += len(table).to_bytes(2, "little")
        return prefix + body

    def test_reads_verified_prefix_and_regions(self):
        raw = self.make_block()
        parsed = parse_pre_models(raw)
        self.assertEqual(parsed.declared_length, len(raw) - 10)
        self.assertEqual(parsed.count_or_length_field, 208)
        self.assertEqual(parsed.byte_table, bytes(range(1, 209)))
        self.assertEqual(parsed.label_blob, b"phone-a**phone-b**silence")
        self.assertEqual(parsed.opaque_numeric_payload, bytes([1, 2, 0, 255, 17, 33]))

    def test_rejects_bad_declared_length(self):
        raw = bytearray(self.make_block())
        raw[:4] = (123).to_bytes(4, "little")
        with self.assertRaisesRegex(ValueError, "does not match"):
            parse_pre_models(bytes(raw))

    def test_rejects_table_out_of_bounds(self):
        raw = bytearray(self.make_block())
        raw[4:6] = (65535).to_bytes(2, "little")
        with self.assertRaisesRegex(ValueError, "invalid"):
            parse_pre_models(bytes(raw))

    def test_rejects_missing_printable_label_region(self):
        raw = bytearray(self.make_block())
        raw[6 + 208] = 1
        with self.assertRaisesRegex(ValueError, "printable label"):
            parse_pre_models(bytes(raw))


if __name__ == "__main__":
    unittest.main()
