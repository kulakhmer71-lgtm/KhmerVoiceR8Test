# KHM R8 PATTS ARM64 Error — Triage and Clean-room Work Order

Date: 2026-12-18

## User-observed device result

`KHM R8 PATTS compatibility test failed: IllegalStateException - Could not load the ARM64 PATTS JNI library. Model present=true, JNI loaded=false, pipeline initialized=false, PCM generated=false, bytes=0.`

Interpretation:
- The installed R8 model package was found.
- The test's PATTS JNI load step failed before pipeline initialization.
- No synthesis or PCM output occurred.
- This is a runtime-loading failure, not evidence that the model archive is missing.

## Source-to-device discrepancy that must be resolved

In the current `work/arm64-pcm-validation` source, `KhmerR8Runtime.java` loads only `khmer_tts_runtime` using `System.loadLibrary("khmer_tts_runtime")`. The CMake target builds `khmer_tts_runtime`. There is no PATTS JNI target or `System.loadLibrary("patts...")` call in this source snapshot.

Therefore the exact message "Could not load the ARM64 PATTS JNI library" is not emitted by the inspected `KhmerR8Runtime.java` source. The tested APK may have been built from a different commit, another branch, or a separate compatibility-test class. Before changing native loading code, record the APK version/commit and locate the exact class that throws this message. Do not guess a library filename.

## Clean-room implementation boundary

The R8 ZIP contains model and language resources, not a complete executable PATTS engine. Existing native code validates signatures and container metadata only. It intentionally returns false from `nativeIsReady()` and null from `nativeSynthesize()`.

A genuine independent ARM64 engine requires verified implementations/specifications for:
1. Khmer text normalization and tokenization resources.
2. Google/Phonetic-Arts custom grammar FAR/FST and compact G2P readers.
3. BLEX Format 05 reader.
4. FLINT-HMM Compression=2 / 8-bit acoustic payload decoding and HMM state/duration/inference contract.
5. The matching Vocaine MCEP waveform generator.

The acoustic payload remains opaque. The observed public legacy FLINT JNI candidate is ARM32 and reports that embedded mode supports only 16-bit compressed voices, which conflicts with this R8 8-bit model. It is not an acceptable shortcut.

## Implementation rules

- Keep the original KHM R8 assets byte-for-byte unchanged.
- Keep the approximately 38 MB legacy library excluded from the APK unless the user explicitly changes that requirement.
- Build ARM64 only for the target Samsung device.
- Do not rename ARM32 binaries to ARM64, copy proprietary implementation code, or claim compatibility based only on JNI loading.
- Keep synthesis readiness false until the exact R8 model produces validated, intelligible Khmer PCM at 22,050 Hz with network disabled.
- Add one verified decoder/pipeline stage at a time, with test vectors and unit tests before connecting it to Android JNI.

## Immediate engineering action

The first required action is to identify the exact tested APK source revision and the Java/Kotlin class that emits the PATTS-load exception. Then implement and test the ARM64 JNI boundary for the actual compatible runtime. In parallel, continue format work only where the data contract is known; do not fabricate an HMM decoder from opaque bytes.
