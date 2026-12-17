# KHM R8 Four-Phase Execution Status

Date: 2026-12-17
Target: original Khmer R8 voice only (`km-kh-x-khm`, revision 8)
Branch: `test/arm64-only-khm-r8`

## Scope and safety rules

- Preserve the original `incoming/khm-r8.zip` byte-for-byte.
- Keep the approximately 38 MB ARM64 PATTS candidate library out of the APK, as requested.
- Do not alter the ARM32 branch.
- Do not substitute another voice or call a generic TTS engine and label it KHM R8.
- Do not infer proprietary binary layouts from names, magic bytes, or failed decompression attempts.
- Keep synthesis readiness false until real Khmer PCM is generated and validated.

## Phase 1 — FAR / FST

### Evidence

- All three FAR files begin with the OpenFst FAR magic.
- The first embedded FST header exposes custom serialized FST types, including:
  - `compact_low_order_label_densifying_2124_monotone_shrunk_store`
  - `compact_low_order_label_densifying_1124_monotone_array_ilabel_lookahead`
  - `compact_low_order_label_densifying_1124_monotone_shrunk_store`
- Stock OpenFst FAR inspection fails after reading one entry. This is not evidence that the source archives are empty or corrupt.
- A previous stock `VectorFst` registration experiment did not resolve the unknown custom FST types.

### Work performed

- Retained the read-only FAR/FST header inventory.
- Retained a host OpenFst FAR reader test that reports open/read failures distinctly.
- Fixed the CI setup so the `diagnostics/` output directory exists before the FLINT probe writes its report.
- The corrected workflow run is currently exercising the FAR inspection stage.

### Remaining blocker

A compatible implementation of the custom serialized FST types and their compaction/symbol-table semantics has not been located. The exact type strings have no public GitHub code-search hits in this investigation.

## Phase 2 — G2P / BLEX

### Evidence

- The standalone G2P file declares type `compact_low_order_1124_shrunk_array` and arc type `standard`.
- The BLEX file identifies itself as `PHONETIC_ARTS lexicon / Format 05`.
- The archive contains Khmer phonology labels and configuration, but these declarations are not a G2P execution algorithm or a BLEX record schema.

### Status

- Header/signature and resource-presence validation are available.
- No compatible public G2P custom-FST implementation or BLEX Format 05 reader has been verified.
- Do not implement speculative readers or invent pronunciation test vectors.

## Phase 3 — FLINT-HMM / PATTS / Vocaine

### Evidence

- The FLINT-HMM outer envelope is parsed successfully.
- The voice declares compression 2, 22,050 Hz, frame period 109, and contains a 574,474-byte opaque model payload.
- Standard codec probes do not establish the compression-2 codec or the internal model layout.
- Chromium documentation describes PATTS as Google's internally developed engine and states that source-build instructions are for Googlers only:
  https://chromium.googlesource.com/chromium/src/+/f808e464d4c7d0f3b2856e62e7882eb6ceae0c97/docs/accessibility/patts.md
- Public ChromeOS PATTS assets use Native Client `.nexe` artifacts; these are not Android NDK shared libraries or a documented Android SDK.
- Google Research's Vocaine paper is background research, not a compatible production runtime/API:
  https://research.google/pubs/vocaine-the-vocoder-and-applications-in-speech-synthesis/

### Remaining blocker

An authorized Android PATTS/FLINT-HMM runtime or complete licensed format specifications and implementation rights are required. No compatible redistributable Android SDK was identified.

## Phase 4 — Android integration and PCM validation

### Current gate

The Android native layer must remain not-ready until all preceding stages are implemented. A successful Gradle build, imported model, parsed FLINT envelope, or readable FAR header is not speech synthesis.

### Required acceptance test

1. Run the exact original R8 package without mutation.
2. Process a deterministic Khmer test sentence through segmentation, rewrite, tokenization, verbalization, pronunciation and G2P.
3. Convert the verified phone sequence into PATTS events.
4. Decode the exact R8 HMM model and synthesize using a compatible Vocaine path.
5. Produce mono PCM at 22,050 Hz.
6. Validate non-zero duration, non-silence, finite samples, clipping limits and successful WAV playback.
7. Confirm the result by listening before declaring KHM R8 ready.

## Current honest outcome

The project has made diagnostic and validation progress, but no compatible custom FST/BLEX reader or PATTS/FLINT/Vocaine runtime is currently verified. Therefore genuine KHM R8 PCM synthesis is still blocked. The next actionable path is obtaining authorized reader/runtime source, SDK access, or complete specifications from the relevant maintainers/rights holder.
