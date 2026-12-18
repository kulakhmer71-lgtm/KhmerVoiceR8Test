#!/usr/bin/env python3
"""Read-only forensic inventory for Android/Google FST and FAR assets.

This tool deliberately does not rewrite, normalize, or claim to decode proprietary
Google/Phonetic Arts data. It records byte-level evidence to guide a format reader.
"""
from __future__ import annotations
import argparse, hashlib, json, math, re, struct
from pathlib import Path

TEXT_RE = re.compile(rb"[\x20-\x7e]{5,}")
KNOWN = (b"rewrite", b"tokenize", b"classify", b"verbalize", b"phoneme",
         b"grapheme", b"syllable", b"khm", b"km-KH", b"fst", b"far")
MAGIC_CANDIDATES = {
    "OpenFst FAR magic (little-endian)": bytes.fromhex("d6fdb27e"),
    "OpenFst FAR magic (big-endian)": bytes.fromhex("7eb2fdd6"),
    "ZIP local header": b"PK\x03\x04",
    "gzip": b"\x1f\x8b",
}

def entropy(data: bytes) -> float:
    if not data: return 0.0
    counts = [0] * 256
    for b in data: counts[b] += 1
    n = len(data)
    return -sum((c/n)*math.log2(c/n) for c in counts if c)

def varint(data: bytes, pos: int):
    value = shift = 0
    for i in range(10):
        if pos+i >= len(data): return None
        b = data[pos+i]
        value |= (b & 0x7f) << shift
        if not b & 0x80: return value, i+1
        shift += 7
    return None

def protobuf_probe(data: bytes, start: int, limit: int = 24):
    """Conservative wire-format plausibility probe; not a semantic protobuf decoder."""
    p, fields = start, []
    while p < len(data) and len(fields) < limit:
        tag = varint(data, p)
        if not tag: break
        t, n = tag; p += n
        number, wire = t >> 3, t & 7
        if number == 0 or wire not in (0, 1, 2, 5): break
        item = {"field": number, "wire": wire, "tag_offset": p-n}
        if wire == 0:
            v = varint(data, p)
            if not v: break
            item["value"] = v[0]; p += v[1]
        elif wire == 1:
            if p+8 > len(data): break
            item["value_hex"] = data[p:p+8].hex(); p += 8
        elif wire == 5:
            if p+4 > len(data): break
            item["value_hex"] = data[p:p+4].hex(); p += 4
        else:
            v = varint(data, p)
            if not v: break
            size, n2 = v; p += n2
            if size > len(data)-p: break
            sample = data[p:min(p+size, p+48)]
            item["length"] = size
            item["sample_hex"] = sample.hex()
            item["sample_text"] = sample.decode("utf-8", "replace")
            p += size
        fields.append(item)
    return {"start": start, "end": p, "bytes_consumed": p-start,
            "field_count": len(fields), "fields": fields,
            "plausible": len(fields) >= 2 and p > start}

def inspect(path: Path):
    b = path.read_bytes()
    strings = []
    for m in TEXT_RE.finditer(b):
        s = m.group().decode("ascii", "replace")
        if len(strings) < 250:
            strings.append({"offset": m.start(), "text": s[:240]})
    hits = []
    for needle in KNOWN:
        p = 0
        while True:
            p = b.find(needle, p)
            if p < 0: break
            hits.append({"needle": needle.decode("ascii"), "offset": p})
            p += 1
    magic = []
    for name, sig in MAGIC_CANDIDATES.items():
        if b.startswith(sig): magic.append(name)
        p = b.find(sig, 1)
        if p >= 0: magic.append({"embedded": name, "offset": p})
    windows = []
    for off in sorted(set([0, 4, 8, 12, 16, 24, 32, 48, 64, 96, 128, 256])):
        if off < len(b):
            windows.append({"offset": off, "hex": b[off:off+64].hex()})
    probes = []
    for off in [0, 4, 8, 12, 16, 24, 32, 64, 128, 256]:
        if off < len(b):
            q = protobuf_probe(b, off)
            if q["plausible"]: probes.append(q)
    return {
        "file": str(path), "size": len(b), "sha256": hashlib.sha256(b).hexdigest(),
        "first_32_hex": b[:32].hex(), "entropy_bits_per_byte": round(entropy(b), 4),
        "magic_observations": magic, "header_windows": windows,
        "printable_strings": strings, "known_token_hits": hits[:500],
        "protobuf_wire_plausibility_probes": probes,
        "notes": [
            "Printable strings and protobuf probes are leads, not proof of a valid format.",
            "A FAR container may use a Google/Phonetic Arts dialect unsupported by OpenFst.",
            "No proprietary payload is decoded and no source asset is modified."
        ]
    }

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("root", type=Path, help="Extracted KHM R8 voice directory")
    ap.add_argument("--out", type=Path, required=True, help="Output directory for JSON reports")
    args = ap.parse_args()
    if not args.root.is_dir(): ap.error(f"not a directory: {args.root}")
    args.out.mkdir(parents=True, exist_ok=True)
    targets = sorted(p for p in args.root.rglob("*") if p.is_file() and p.suffix.lower() in {".far", ".fst", ".blex"})
    if not targets: raise SystemExit("No .far/.fst/.blex files found")
    results = [inspect(p) for p in targets]
    report = {"format": "khm-r8-android-fst-far-forensic-inventory-v1",
              "input_root": str(args.root), "files_inspected": len(results), "results": results}
    out = args.out / "forensic_inventory.json"
    out.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(json.dumps({"files_inspected": len(results), "report": str(out),
                      "files": [{"name": Path(x["file"]).name, "bytes": x["size"],
                                 "sha256": x["sha256"], "magic": x["magic_observations"],
                                 "protobuf_candidates": len(x["protobuf_wire_plausibility_probes"])}
                                for x in results]}, indent=2))
if __name__ == "__main__": main()
