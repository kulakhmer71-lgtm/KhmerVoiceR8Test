# KHM R8 Inner Acoustic Model Decode Investigation

Date: 2026-12-17
Target: `test/arm64-only-khm-r8` only

## Scope and safety

This investigation concerns the original KHM R8 acoustic voice file. It does not modify
`incoming/khm-r8.zip` or extracted voice resources, does not add ARM32 binaries, and does
not call the Legacy 6.5 / Google legacy synthesizer.

## Confirmed from the current repository

- The FLINT-HMM outer reader recognizes the `PHONETIC-ARTS3` container and validates
  the declared metadata: compression=2, sample rate=22050 Hz, frame period=109.
- The reader locates `<MODELS>...</MODELS>` and preserves the enclosed bytes as an opaque
  payload. It does not decompress or interpret the payload.
- The separate `<WINDOW-COEFFS>` section contains text coefficient rows named `mcp`,
  `me`, and `lf0`; these are validated as numeric rows, but their complete semantics
  and relationship to the packed acoustic model still require the engine contract.
- The voice configuration names `vocaine-embedded_mcep` and
  `vocaine_mcep_band_ap`. This identifies the expected vocoder family/configuration,
  but does not specify the binary model packing, parameter-generation algorithm, or
  Vocaine implementation ABI.
- The application correctly keeps `nativeIsReady()` false and returns no synthesized
  PCM until a compatible decoder and waveform generator exist.

## Public-source investigation

1. Google's public research article describes small mobile HMM voices and discusses
   Vocaine as a vocoder, but it is background on model families, not a specification
   for this KHM R8 binary payload:
   https://research.google/blog/text-to-speech-for-low-resource-languages-episode-2-building-a-parametric-voice/
2. The Vocaine paper describes an AM-FM vocoder and synthesis approach. It does not
   document this voice's proprietary FLINT-HMM payload encoding or provide a compatible
   drop-in runtime contract:
   https://storage.googleapis.com/gweb-research2023-media/pubtools/pdf/43336.pdf
3. HTS is a publicly released HMM speech-synthesis toolkit, but its public documentation
   describes the HTS/HTK ecosystem and does not establish compatibility with the
   Phonetic Arts FLINT-HMM container or its compression=2 model payload:
   https://hts.sp.nitech.ac.jp/

Therefore, substituting HTS or a generic HMM implementation would not be a valid decoder
for the original KHM R8 model without a proven conversion/specification path.

## Exact technical blockers

A real decoder needs evidence for all of the following, not guesses:

1. The meaning of FLINT container `COMPRESSION=2`: codec, framing, block boundaries,
   byte order, checksums, and decompression parameters.
2. The binary grammar inside the `MODELS` payload: model count, phone/context keys,
   state topology, duration representation, transition probabilities, mixture counts,
   parameter dimensions, and quantization/scaling.
3. The relationship between `project_hq`, `pipeline`, `phoneme_hmm.params`,
   `compile_hmm_phoneme.cfg`, the engine config, and the acoustic payload.
4. The exact MCEP + band-aperiodicity + LF0 parameter contract expected by the
   Vocaine implementation, including frame interpolation, excitation, phase/noise
   generation, and output conventions.
5. The custom G2P/FAR/BLEX readers and text-normalization behavior needed to turn Khmer
   input into the context labels expected by the acoustic model.

## Work sequence

### A. Preserve and fingerprint inputs
- Keep the ZIP and extracted files immutable.
- Record SHA-256 for each resource and for the exact `MODELS` byte range.
- Use repeatable host-side reports so any future decoder can be tested against identical
  bytes.

### B. Decode only proven sub-formats
- Parse any documented configuration and protobuf fields using their real schemas.
- Inventory FAR keys, arc types, symbols, states, and custom FST type identifiers.
- Do not claim an archive is corrupt merely because stock OpenFst lacks a custom reader.
- Keep G2P, BLEX, grammar, and acoustic decoding as separate gates.

### C. Obtain the acoustic decoder contract
Preferred route: obtain a redistributable PATTS/Phonetic Arts runtime or complete format
specification, including permission to use and redistribute it in this app.

Alternative route: continue clean-room format analysis only where the binary layout and
algorithms can be established from legitimate, sufficient evidence. If the compression
or model layout remains undocumented, stop rather than fabricate a parser.

### D. Implement and validate
- Implement the exact decoder behind the existing ARM64 JNI boundary.
- Add fixtures and unit tests for each independently decoded field.
- Add real Khmer text-to-phoneme and model-inference tests.
- Generate PCM16 mono at the declared 22,050 Hz only after acoustic parameter generation
  and Vocaine-compatible waveform synthesis are verified.
- Keep readiness false until non-empty PCM passes numeric validation and is audibly
  verified as Khmer speech on an ARM64 Android device with networking disabled.

## Current result

The outer container and text coefficient sections are readable. The acoustic model bytes
inside `<MODELS>` remain opaque. No valid implementation of compression=2, acoustic HMM
inference, or the matching Vocaine synthesis path has yet been established. A successful
APK build or successful header parse is not proof of KHM R8 speech synthesis.
