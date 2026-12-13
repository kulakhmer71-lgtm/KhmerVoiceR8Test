# KHM R8 Native Decoder — R8-Only Engineering Plan

Date: 2026-12-13

## Product decision

The project remains focused on the original Google legacy Khmer voice:
- Voice ID: `km-kh-x-khm`
- Locale: `km-KH`
- Revision: 8
- Acoustic package: original KHM R8 `.voice` and its companion resources.

Do not integrate Meta MMS, another neural voice, Google system TTS, or any other substitute into the KHM R8 engine. The optional Android system TTS bridge is a diagnostic only and must remain clearly labelled as the phone's installed voice.

## Verified current state

- The ZIP installer validates and installs the original R8 package.
- Native JNI loads and validates the required resource files.
- The three Android FAR archives are inspected using OpenFst.
- The acoustic `.voice` signature, custom G2P FST signature, and BLEX header are checked.
- The app deliberately reports R8 synthesis as unavailable. `nativeSynthesize()` returns null; it does not fabricate audio.
- The acoustic decoder, custom compact G2P reader, BLEX reader, linguistic pipeline executor, and Vocaine waveform generator are not implemented.

## Correct engineering sequence

### Gate 1 — Inventory and preserve the source package
1. Keep the imported ZIP and extracted R8 files byte-for-byte unchanged.
2. Record SHA-256 hashes for every resource and compare them after installation.
3. Record file sizes, headers, endianness, version markers, and all archive entry names.
4. Never patch the original `.voice`, FST, BLEX, FAR, or protobuf resources in place.

### Gate 2 — Decode documented/interoperable front-end resources
1. Inspect FAR keys and each embedded FST's type, arc type, input/output symbol tables, state counts, and properties.
2. Identify protobuf message schemas from available descriptors or legitimate public specifications before parsing fields.
3. Study the custom G2P FST header and binary layout. OpenFst's standard FST reader must not be assumed to support this custom format merely because its magic resembles an FST header.
4. Study BLEX format version 05 and its indexing/encoding rules before implementing a reader.
5. Add isolated read-only parsers and unit tests. Do not infer unknown fields or silently reinterpret bytes.

### Gate 3 — Establish the acoustic model contract
1. Determine the exact `.voice` container layout, compression, numeric representation, state/mixture layout, transition data, and feature dimensions from a legitimate specification, source implementation, or sufficiently complete format evidence.
2. Determine how `project_hq`, `pipeline`, engine configuration, HMM parameters, and the voice file fit together.
3. Verify whether the model requires proprietary Phonetic Arts/PATTS runtime behavior or a licensed Vocaine implementation.
4. Do not treat a generic HMM library, a readable file header, or a successful FAR parse as proof of acoustic compatibility.

### Gate 4 — Implement a compatible runtime only after Gate 3
1. Implement the exact model loader and HMM inference contract.
2. Implement compatible duration/state selection and parameter generation.
3. Implement the matching Vocaine/vocoder path and output at the voice's native 22,050 Hz mono PCM format.
4. Keep the implementation isolated behind the existing JNI contract.
5. Do not ship code copied from proprietary components or bypass licensing/access controls.

### Gate 5 — Proof of real synthesis
1. Use a fixed Khmer test corpus covering consonants, dependent vowels, independent vowels, diacritics, numerals, punctuation, and mixed text.
2. Generate actual non-empty PCM from the original R8 resources.
3. Check sample rate, channel count, amplitude, clipping, silence, duration, and deterministic repeatability.
4. Listen on ARM64 and ARM32 Android devices with network disabled.
5. Have a fluent Khmer speaker assess intelligibility and pronunciation.
6. Only then allow `nativeIsReady()` and Android TTS language availability to return ready.

## Current blocker and honest boundary

The archive is model data, not a complete executable synthesizer. A new implementation can be written only when the binary contracts and required inference algorithms are known. The current package inventory and signatures do not reveal enough to correctly decode the proprietary acoustic `.voice` representation. A guessed decoder would risk corrupt audio and false claims.

If the exact PATTS/Phonetic Arts runtime or format specification is not available, the remaining legitimate routes are:
- obtain a redistributable runtime/specification or written permission from its rights holder; or
- reverse-engineer only the documented/interoperable parts through read-only analysis, then determine whether the acoustic format can be independently implemented without protected code or undocumented assumptions.

Until a compatible acoustic decoder and vocoder are proven, keep the R8 service unavailable and preserve all imported assets.

## Immediate next implementation tasks

- Add a read-only R8 package audit report that records hashes and resource metadata without modifying files.
- Add FAR inspection output for keys and FST properties, not just archive readability.
- Add independent unit tests for any fully identified public/interoperable resource format.
- Add a Khmer R8 test corpus and PCM validation harness.
- Keep synthesis readiness fail-closed throughout these tasks.
