# KHM R8 Buffered JNI Integration Audit

Audit date: 2026-12-18
Branch: `work/khm-r8-native-engine`

## Result

The repository contains a recovered Java-side buffered synthesis scaffold, but it is not a functioning KHM R8 engine and is not connected to the active Android TTS path. Do not treat the scaffold as proof that the native protocol is ready.

## Confirmed source findings

1. The active `KhmerR8Runtime` loads only `khmer_tts_runtime`.
2. Its native `nativeIsReady()` always returns `JNI_FALSE`; `nativeSynthesize()` always returns `nullptr`. The C++ file explicitly states that the PATTS/HMM decoder, custom G2P/BLEX readers, linguistic pipeline, and Vocaine waveform generator are not integrated.
3. `KhmerVoiceTtsService` calls `KhmerR8Runtime.synthesizeStreaming()`, so the live service reaches the diagnostic stub and cannot produce audio.
4. `LegacyTtsSynthesizer` and `LegacySynthesisProto` form a separate Java scaffold around `AndroidTtsController`. The active `KhmerR8Runtime` does not instantiate or call that controller.
5. `AndroidTtsController.loadJni()` deliberately refuses to load any ARM64 candidate. Its ARM32 path loads `tts_android` or `tts_android_neon` only when running in a 32-bit process with ARM32 ABI support. The app Gradle configuration filters to `arm64-v8a`, so that ARM32 path is not usable in the current target APK.
6. `LegacySynthesisProto` documents inferred message fields and constructs request/response buffers, but the repository's prior DEX audit states that the concrete mapping from obfuscated Java message classes to native protobuf descriptors and all field semantics have not yet been proven. Until a reproducible bytecode/schema cross-check or authorized reference implementation confirms every field, these buffers must be considered experimental and must not be sent to a proprietary native library.
7. The Java wrapper's comments describe streaming multiple PCM responses, but this only describes the scaffold; it does not demonstrate that any available ARM64 library accepts these requests or can load the KHM R8 pipeline.

## Correct engineering status

- ARM64 APK build: buildable in CI (build success is not speech success).
- KHM R8 model archive: package identity and required resource checks exist.
- Active native decoder: not implemented.
- ARM64 Legacy HMM runtime: not identified/verified.
- Buffered protobuf request/response contract: partially inferred; not sufficiently verified for runtime use.
- Real PCM generated from original KHM R8: not verified.
- Installable APK that speaks Khmer: not ready.

## Next safe work sequence

1. Keep the active runtime fail-closed. Do not return fake PCM or report the voice ready.
2. Recover the exact message descriptors and field mappings from authorized source/DEX evidence, including the precise Java method descriptors, initialization arguments, and response completion semantics.
3. Identify an authorized ARM64 implementation of the old PATTS/Phonetic Arts HMM + Vocaine pipeline, or a documented clean-room implementation path. A modern VoiceLM library is not interchangeable merely because JNI symbol names overlap.
4. Test the runtime in an isolated ARM64 process against the exact R8 pipeline and assets.
5. Require real Khmer test phrases to produce non-silent PCM16 mono at 22,050 Hz, then verify intelligibility on the target Samsung device.
6. Only then connect the proven backend to `KhmerR8Runtime` and build the user-test APK.

## Scope protection

Keep the original `km-kh-x-khm` revision-8 model. Do not add the unrelated 38/39 MB ARM64 candidate to the production APK until its runtime identity, KHM R8 compatibility, and redistribution rights are established. Do not substitute HTS, VITS, VoiceLM, or another voice model for KHM R8.
