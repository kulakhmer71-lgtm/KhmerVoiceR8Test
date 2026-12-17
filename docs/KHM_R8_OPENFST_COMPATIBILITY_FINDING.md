# OpenFst Compatibility Finding for KHM R8

Date: 2026-12-13

## Directly inspected package evidence

The supplied `khm.zip` contains three FAR archives and one standalone FST:

| File | Size | First bytes / decoded header |
|---|---:|---|
| `rewrite_android.far` | 146,952 | `5c f3 b2 7e` then FAR version/type metadata |
| `tokenize_and_classify_android.far` | 2,863,722 | `5c f3 b2 7e` then FAR version/type metadata |
| `verbalize_android.far` | 2,035,960 | `5c f3 b2 7e` then FAR version/type metadata |
| `g2p_m3_syls0_stress0_km-KH.fst` | 409,243 | `d6 fd b2 7e`, type string `compact_low_order_1124_shrunk_array`, arc type `standard` |

The FAR header bytes decode as the OpenFst FAR magic number in little-endian representation. The visible FAR header also includes the type name `StringFstSymbolTable`; its first embedded FST header declares type `vector` and arc type `standard`.

## Public implementation evidence

The upstream OpenFst project documents FAR as an indexable collection of FSTs and provides the C++ `FarReader::Open(...)` API for iterating archive entries. Its documented FAR extension is built from `<fst/extensions/far/farlib.h>` and `libfstfar`.

Sources:
- OpenFst upstream repository and build options: https://github.com/google-research/openfst
- OpenFst FAR extension documentation: https://github.com/google-research/openfst/blob/main/docs/extensions.md
- OpenFst FAR reader API in Android's external/openfst source: https://android.googlesource.com/platform/external/openfst/%2B/dfd8b83/src/include/fst/extensions/far/far.h

## What this finding establishes

- The three `.far` resources are strong candidates for OpenFst FAR compatibility; the magic and embedded header structure match the public FAR format.
- The embedded FAR entries identify ordinary `vector` FSTs with `standard` arcs in the inspected header.
- An OpenFst `FarReader` is a concrete, lawful next experiment for opening and enumerating these archives, subject to version/format compatibility tests.

## What this finding does NOT establish

- It does not prove that all Google-specific FAR metadata or grammar conventions are supported by an arbitrary OpenFst build.
- It does not decode the standalone G2P FST. Its type name `compact_low_order_1124_shrunk_array` is not the standard `vector` type seen inside the FAR archives; a matching registered FST implementation/compactor is still needed.
- It does not decode the BLEX lexicon or the proprietary FLINT/PATTS HMM voice.
- It does not provide a working Khmer text-to-speech engine or PCM output.

## Next engineering experiment

1. Pin a known OpenFst source revision and build its FAR extension for Android ABIs in an isolated CI job.
2. Add a small native diagnostic that opens each FAR with `FarReader`, reports archive type, entry count, keys, and FST arc type, and safely fails on unsupported entries.
3. Run this diagnostic against the original R8 archives without modifying them.
4. Investigate the G2P FST separately; do not assume the custom compact type is readable by stock OpenFst.
5. Keep `nativeIsReady()` false until the complete linguistic and acoustic pipeline generates validated Khmer speech.

## Decision

Prioritize OpenFst FAR reader compatibility as the next tractable software component. This can advance the linguistic front end without pretending that the acoustic HMM/Vocaine backend is solved.

## Correction from ARM64 CI run 49981091432 (2026-12-17)

The earlier statement that the embedded FAR entries were ordinary `vector`
FSTs is not sufficient to describe the actual archive contents encountered by
the pinned reader. The CI run registered the stock `VectorFst` reader and
still failed while loading the three archives. The reported embedded types
were:

- `compact_low_order_label_densifying_2124_monotone_shrunk_store`
- `compact_low_order_label_densifying_1124_monotone_array_ilabel_lookahead`

OpenFst reported these as unknown FST types with `standard` arcs. Therefore
the earlier VectorFst registration experiment did not solve the archive
reader problem. The archive header prefix and an individual embedded header
must not be treated as proof that every FST entry uses the stock vector type.

The next safe step is to run the existing read-only Python header inspector
against the original ZIP in CI and retain its output alongside the native
reader diagnostics. This records the declared type strings without guessing
the custom FST serialization. It does not decode entries or make the grammar
usable. A compatible implementation of both custom FST types, including
their compaction and symbol-table semantics, is still required before the
linguistic front end can execute.

No speech backend or PCM synthesis is established by this inspection.
