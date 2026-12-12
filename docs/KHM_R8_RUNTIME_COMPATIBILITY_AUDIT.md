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
