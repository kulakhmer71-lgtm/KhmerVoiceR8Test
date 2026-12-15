# Khmer Voice 6.5 → KHM R8 compatibility inspection

Inspection date: 2026-12-15
Inputs: `incoming/khmer-voice-6.5.apk` and `incoming/khm-r8.zip`
Workflow artifact: `KhmerVoiceR8-legacy-engine-inspection`

## Confirmed from the supplied APK

- The APK contains exactly two native TTS libraries:
  - `lib/armeabi-v7a/libtts_android.so`
  - `lib/armeabi-v7a/libtts_android_neon.so`
- Both are ELF32 ARM libraries for the `armeabi-v7a` ABI.
- No `arm64-v8a` TTS library is present in the supplied APK. The two ARM32 files must not be copied or renamed into an ARM64 directory.
- Both libraries export the JNI entry points for `com.google.speech.tts.engine.AbstractTtsController`: construct, delete, init, buffered setup, buffered read, and buffered finalize.
- The native strings identify Google's local TTS pipeline components, including `NewUtteranceToPatts2ConverterStream`, `Patts2UtteranceToEventStream`, and `Patts1HybridSynthesizerStream`. The latter reports that it handles HMM voices.
- The original Java controller reads the R8-style `pipeline` file as UTF-8 and calls `jniInit(controller, pipelineText, projectPath)`.
- Synthesis is not a plain text JNI call. The controller's buffered interface takes serialized protobuf messages for a structured synthesis request (`bix`) and engine-specific settings (`bfw`); buffered reads return another protobuf message. The original synthesis path configures 22,050 Hz output.

## KHM R8 compatibility status

The native engine's PATTS/HMM components make it a promising runtime candidate for the R8 pipeline. This is not yet proof that the exact 6.5 binary accepts every KHM R8 resource or produces intelligible Khmer. The supplied R8 package uses its own grammar/FST, BLEX, FLINT-HMM, and Vocaine-related resources. Those must be tested through the actual runtime.

## Blocking items before integration

1. Recover and isolate the complete request-building path that converts Android text and locale information into the exact serialized `bix` protobuf, including phonological/utterance fields.
2. Confirm the exact engine-specific `bfw` settings and initialization contract for this R8 pipeline.
3. Run a real synthesis request against the original R8 files using the supplied ARM32 runtime, then verify non-empty PCM at 22,050 Hz and listen to Khmer output.
4. Determine whether the target device can run an ARM32 process. The supplied APK does not contain an ARM64 native engine.
5. Obtain or build a separately verified ARM64-compatible runtime before claiming dual-ABI engine support.

## Integration safety

- Preserve the original KHM R8 archive unchanged.
- Keep synthesis unavailable until the real runtime returns valid PCM.
- Do not place ARM32 ELF files under `arm64-v8a`.
- Do not label the app dual-ABI for synthesis merely because the app's separate diagnostic JNI stub builds for both ABIs.
- Keep the supplied legacy binaries private to this project unless redistribution rights are confirmed.

## Result

The 6.5 APK provides a real ARM32 PATTS/HMM TTS runtime and matching JNI controller exports. It does not provide an ARM64 runtime. The R8 pipeline connection is plausible but not yet executed end-to-end; protobuf request construction and real Khmer playback remain to be proven. No speech-capable APK should be released before those tests pass.
