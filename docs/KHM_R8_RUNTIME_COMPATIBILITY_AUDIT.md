# KHM R8 Runtime Compatibility Audit

Date: 2026-12-13

## Scope

This audit examines the original `km-kh-x-khm_8` package supplied as `khm.zip` and the current Khmer Voice R8 Android source. The package identity is Google KHM voice revision 8, voice ID `km-kh-x-khm`, locale `km-KH`.

## Findings from the R8 package

The package includes the following pipeline stages and resources:

- `WordUnigramSegmenterStream`
- `RewriteStream`
- `TokenizeAndClassifyGrmStream`
- `VerbalizeGrmStream`
- `BasicPronounceStream`
- `AddSpecificationStream`
- `NewUtteranceToPatts2ConverterStream`
- `Patts2UtteranceToEventStream`
- `Patts1HybridSynthesizerStream`

Its pipeline references Google/Phonetic-Arts-specific resource classes including `GrmManager`, `LearnedFstG2pMapper`, `HmmVoiceResource`, `TreeMapConfigResource`, and `Patts1HybridSynthesizerResource`. The HMM configuration explicitly names the Vocaine-embedded MCEP voice configuration.

These resources are not merely a generic HMM model. The package depends on a compatible implementation of the pipeline stream/resource framework, its grammar/FST and lexicon readers, the Phonetic Arts HMM model decoder, and the matching waveform-generation/vocoder path.

## Current Android source status

- `VoicePackageInstaller` validates and installs the revision-8 package.
- `KhmerR8Runtime` checks the installed model and loads the JNI library.
- `khmer_tts_runtime.cpp` validates package files and known signatures only.
- `nativeIsReady()` intentionally returns false.
- `nativeSynthesize()` intentionally returns null.
- `KhmerVoiceTtsService` therefore reports Khmer data missing until a real backend is available.

This is intentional: a valid ZIP and successful APK build do not prove speech synthesis works.

## Compatibility decision

Do not substitute a generic HMM/HTS voice engine and assume it can read the Google `.voice`, `.far`, `.fst`, and `.blex` resources. The AndroidMaryTTS project documents its own MaryTTS/HTS HMM voice format; that is not evidence of compatibility with this Google KHM package.

Likewise, currently found open Android TTS projects using Phonon or Kokoro use their own model formats and language inventories. They are not drop-in decoders for KHM R8 and must not be presented as the requested Khmer voice.

## Required next engineering work

1. Obtain a legally redistributable implementation/specification for the required Google/Phonetic Arts pipeline and synthesis runtime, or implement a clean-room compatible reader/decoder from documented formats.
2. Implement and test each stage independently: Khmer text normalization, tokenization/verbalization, pronunciation/G2P, phoneme feature generation, HMM state/duration/acoustic inference, and waveform generation.
3. Add native unit tests using the supplied R8 assets and known-good reference outputs.
4. Only return ready=true after actual non-empty PCM is generated and verified as intelligible Khmer on an Android device.
5. Keep the original KHM R8 package unchanged and preserve the optional system Google TTS bridge without replacing the user's installed engine.

## Current conclusion

The supplied R8 data is intact and its pipeline structure is now mapped at the configuration level. The synthesis runtime is still the blocking dependency. No new APK from this audit should be described as capable of speaking Khmer.


## New comparative evidence from public Android system dumps (2026-12-17)

A read-only comparison was made against the public `kongwoojin/ef71_system_dump`
repository (IM-100S / IM-100K Korean `ko-kr-x-ism` voice resources). This is
useful because it contains another language package from the same apparent
Phonetic-Arts / PATTS family.

Observed in the public Korean package:

- Its HMM pipeline also uses `NewUtteranceToPatts2ConverterStream`,
  `Patts2UtteranceToEventStream`, and
  `Patts1HybridSynthesizerStream`.
- Its HMM runtime config selects `embedded_hmm` and
  `vocaine_mcep_band_ap`, with a 22050 Hz sample rate.
- Its acoustic voice begins with the same `PHONETIC-ARTS3` container
  signature and declares compression value 2, sample rate 22050, and frame
  period 109.
- Its BLEX lexicon begins with the same
  `PHONETIC_ARTS lexicon\nFormat 05\n` header.
- Its project configuration names the same broad resource families:
  Greco HMM voice, compressed BLEX lexicon, G2P FST, phonology, and PATTS
  synthesis pipeline.

Public reference files:
- https://github.com/kongwoojin/ef71_system_dump/blob/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100S/tts/google/ko-kr-x-ism/hmm/pipeline
- https://github.com/kongwoojin/ef71_system_dump/blob/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100S/tts/google/ko-kr-x-ism/hmm/project_hq
- https://github.com/kongwoojin/ef71_system_dump/blob/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100S/tts/google/ko-kr-x-ism/hmm/engine_hmm_22050_vocaine-embedded_mcep.cfg
- https://github.com/kongwoojin/ef71_system_dump/blob/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100S/tts/google/ko-kr-x-ism/hmm/greco_hmm_voice_ko_kr_ism_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice
- https://github.com/kongwoojin/ef71_system_dump/blob/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100S/tts/google/ko-kr-x-ism/hmm/compressed_lexicon_ko_kr.blex

### What this comparison changes

It raises confidence that the R8 FLINT voice envelope, BLEX Format 05,
and PATTS stream family are shared across more than one language package.
This gives us additional cross-language reference material for controlled
format comparison and test design.

### What it does not prove

- It does not provide source code or a redistributable PATTS runtime.
- It does not prove the Korean and Khmer binary payload layouts are identical
  beyond the observed common headers and declared settings.
- It does not decode either BLEX payload, custom FST type, or FLINT model.
- It does not establish an Android-compatible synthesis backend.

### Revised next experiment

Use the public Korean package strictly as a structural comparison fixture:
compare the complete textual FLINT headers, resource declarations, pipeline
wiring, and configuration fields against KHM R8. Keep binary payloads
separate and opaque unless a documented format or a verifiable decoder is
found. In parallel, continue looking for a legally redistributable PATTS
runtime/API and exact implementations for the custom FST types. Do not copy
the Korean voice or its language-specific linguistic resources into the Khmer
APK.


## FLINT payload probe details from the ARM64 CI artifact (2026-12-17)

The CI artifact's read-only probe report provides additional bounded structure
for the Khmer acoustic voice:

- Total voice file: 671,910 bytes.
- Textual model section starts at byte offset 97,072 and ends at 671,546.
- Model section length: 574,474 bytes; SHA-256:
  `1cbd9b23c6845783fa9255dfc7f2b886c1aa81387f6480be81c28a605a48d613`.
- The pre-model area contains a 208-byte table, a 1,391-byte ASCII label
  blob, and a 95,122-byte numeric payload region. The probe records offsets
  and hashes but does not assign unverified semantics to these structures.
- The declared checksum did not match any tested checksum candidate.
- No tested zlib, raw-deflate, gzip, bzip2, or xz decoder recognized the model
  section at the tested boundaries.
- A follow-up local probe also found no LZ4-frame or Brotli stream beginning
  at offsets 0 through 4095 of the model section. This is a negative result
  for those tested standard wrappers only; it does not identify the vendor
  codec.

The first bytes of the model section are
`05 00 00 00 01 00 13 05 13 05 ...`; these bytes are preserved as evidence,
not treated as a known record header.

This narrows the next task: identify the Compression=2 codec and model
serialization from a documented compatible implementation or a verified
cross-language reference decoder. Do not treat the leading bytes as a
record count, quantization scheme, or HMM layout without corroboration.


## Older public FLINT JNI engine compatibility check (2026-12-17)

A public legacy Android GApps repository contains
`device/google/gapps/lib/libflint_engine_jni_api.so` at:
https://github.com/MiCode/miui_recovery/blob/08058536d0f900be91f1e7664d544c7ce264ce0e/device/google/gapps/lib/libflint_engine_jni_api.so

Read-only ELF inspection of that binary found:

- ELF32, little-endian, ARM machine (EABI32), approximately 1.10 MB.
- JNI entry points and API strings for project resources, text analysis,
  lexicon access, HMM synthesis, buffered waveform generation, and sample-rate
  retrieval.
- Engine diagnostics include `Embedded HMM synthesizer initialized.`,
  `Failed to load HMM voice`, and `Trying to load voice of wrong compression
  type.`
- Most importantly, the binary contains the explicit limitation:
  `Only 16-bit compressed voices are supported in embedded mode`.

KHM R8 selects `embedded_hmm`, while its supplied acoustic resource is named
`...bin_8bit.voice`. Therefore this legacy engine is not accepted as a
compatible R8 backend: its documented-in-binary embedded-mode limitation
conflicts with the R8 resource's 8-bit designation, and its ELF32 ARM ABI
cannot be linked into the ARM64-only APK.

The Java API surface is still useful for understanding the legacy FLINT
architecture (`ProjectFileApi`, `FileResourceApi`, `TextAnalysisApi`,
`LexiconApi`, and `HmmSynthesizerApi`), but we must not copy this binary into
the ARM64 project or claim it can synthesize R8.

### Consequence for the implementation plan

This closes one tempting but incompatible shortcut. Continue searching for a
64-bit runtime whose embedded-HMM codec supports the exact R8 8-bit voice
container, or for a documented decoder for the R8 Compression=2 format.
Preserve the 38 MB candidate exclusion and keep synthesis readiness false
until a compatible runtime generates and validates Khmer PCM.
