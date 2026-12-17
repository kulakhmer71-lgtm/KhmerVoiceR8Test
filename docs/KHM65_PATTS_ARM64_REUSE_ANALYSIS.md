# Khmer Voice 6.5 PATTS Runtime Reuse Analysis

Date: 2026-12-17

## Supplied project inputs

The existing repository contains both:
- `incoming/khmer-voice-6.5.apk` (21,560,203 bytes)
- `incoming/khm-r8.zip` (3,877,550 bytes)

No re-upload is required.

## Confirmed findings from the successful APK extraction workflow

The original APK extraction artifact was produced successfully by workflow run 50006036764.

Original APK contents:
- `lib/armeabi-v7a/libtts_android.so`
- `lib/armeabi-v7a/libtts_android_neon.so`
- `classes.dex`

Both native libraries are ELF32 ARM EABI5. They are not ARM64 libraries and must not be copied into an ARM64-only APK.

The decompiled controller establishes the exact JNI contract:
- `jniConstruct() -> long`
- `jniDelete(long)`
- `jniInit(long, String pipelineText, String projectDirectory) -> boolean`
- `jniSyncSetupBuffered(long, byte[] request, byte[] engineRequest) -> long`
- `jniSyncReadBuffered(long, long session) -> byte[]`
- `jniSyncFinalizeBuffered(long session)`

The previous project wrapper incorrectly declared `jniInit(long, byte[], String)`. This is not ABI-compatible with the original controller. The ARM64 test branch now declares the original String-based JNI signature and verifies its descriptor during CI.

## What the 6.5 native library contains

Static strings in the original ARM32 `libtts_android.so` identify:
- PATTS2 utterance conversion and PATTS1 hybrid synthesis
- `Patts1HybridSynthesizerStream`
- `HmmVoiceResourceResourceBuilder`
- FLINT HMM voice loading code
- embedded HMM synthesis
- Vocaine synthesis and DSP components

This is strong evidence that the 6.5 native runtime contains the HMM/PATTS/Vocaine synthesis path relevant to the KHM R8 model. It does not, by itself, prove that every KHM R8 resource format is compatible with that runtime.

## Separate ARM64 candidate

The project also contains `incoming/KHM-R8-ARM64-Native-Candidate.zip`. Its `lib/arm64-v8a/libtts_android.so` is ELF64 AArch64 and exports the six JNI symbols required by the recovered controller. Its SONAME is `libgoogle_speech_sbg_tts_jni.so`.

Static inspection found generic OpenFst registration symbols (`GenericRegister`, `FstRegister`) but did not find the exact custom KHM R8 FST type marker strings. Static string absence is not proof that the implementation cannot support those types.

The ARM64 candidate is not proven to be byte-for-byte or source-version-identical to the original 6.5 ARM32 library. It must be runtime-tested against KHM R8 before it is treated as compatible.

## Current ARM64 test changes

- Keep the test isolated to branch `test/arm64-only-khm-r8`.
- Do not copy either ARM32 6.5 library into the ARM64 APK.
- Stage only the separately supplied AArch64 candidate library as `lib/arm64-v8a/libtts_android.so`.
- Use the recovered controller's exact JNI signatures.
- Run the controller in an isolated Android process and initialize it with the KHM R8 `hmm/pipeline` and KHM R8 voice directory.
- Report pipeline initialization separately from actual speech synthesis.

## Remaining work after pipeline initialization

The original protobuf request graph is not yet integrated. The recovered controller's buffered API requires serialized request and engine-specific protobuf messages. The original APK's decompiled flow creates a text utterance message and a synthesis configuration (including 22,050 Hz output) before calling `initBufferedSession`.

A successful pipeline initialization is not proof of PCM generation. The next gate is to reconstruct/port the minimal request message graph, submit a Khmer test phrase, decode the returned response protobuf, and validate non-empty PCM16 at 22,050 Hz.

Do not enable TTS readiness or claim successful speech until real Khmer PCM is produced and listened to.
