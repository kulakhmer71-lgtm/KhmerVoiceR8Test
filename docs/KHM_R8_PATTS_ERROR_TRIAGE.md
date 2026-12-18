# KHM R8 PATTS ARM64 Error — Triage and Clean-room Work Order

Date: 2026-12-18

## User-observed device result

`KHM R8 PATTS compatibility test failed: IllegalStateException - Could not load the ARM64 PATTS JNI library. Model present=true, JNI loaded=false, pipeline initialized=false, PCM generated=false, bytes=0.`

Interpretation:
- The installed R8 model package was found.
- The test's PATTS JNI load step failed before pipeline initialization.
- No synthesis or PCM output occurred.
- This is a runtime-loading failure, not evidence that the model archive is missing.

## Branch audit — confirmed source variants

The repository contains distinct runtime implementations; they must not be mixed:

- `work/khm-r8-native-engine`: `KhmerR8Runtime.java` imports `AndroidTtsController` from the legacy Google TTS package. Its `app/build.gradle` explicitly sets `abiFilters 'armeabi-v7a'` and version name `0.4-arm32-screenreader`. This branch is ARM32-only and is not suitable for the user's ARM64-only Samsung device.
- `test/arm64-only-khm-r8`: `KhmerR8Runtime.java` loads only `khmer_tts_runtime` using `System.loadLibrary("khmer_tts_runtime")`. Its CMake target is also named `khmer_tts_runtime`. No PATTS JNI library is loaded in this source.
- `work/arm64-pcm-validation`: same clean-room JNI library name and no PATTS loader. Its CMake target builds `libkhmer_tts_runtime.so`.

The exact error text `Could not load the ARM64 PATTS JNI library` is not present in the inspected ARM64 source. The tested APK therefore appears to come from a separate compatibility-test build/class or a different source revision. Do not change the clean-room JNI library name to a guessed PATTS name. Record the tested APK's source commit/version before attempting to reproduce that specific loader failure.

## Clean-room implementation boundary

The R8 ZIP contains model and language resources, not a complete executable PATTS engine. Existing clean-room native code validates signatures and container metadata only. It intentionally returns false from `nativeIsReady()` and null from `nativeSynthesize()`.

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

The ARM64 clean-room branch is the correct foundation for this device. First verify its Android build and packaged ABI independently of the legacy ARM32 branch. Continue format work only where the data contract is known; do not fabricate an HMM decoder from opaque bytes. The PATTS-load error and the actual R8 synthesis-engine implementation are separate issues.
