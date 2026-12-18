# KHM R8 ARM64 Backend Blocker — Evidence and Next Gate

Audit date: 2026-12-18
Target branch: `work/khm-r8-native-engine`
Target device ABI: `arm64-v8a`

## Verified repository state

- `KhmerR8Runtime` loads `libkhmer_tts_runtime.so` and calls `nativeIsReady()` / `nativeSynthesize()`.
- The current C++ implementation validates the R8 asset package, deliberately returns `JNI_FALSE` from `nativeIsReady()`, and returns `nullptr` from `nativeSynthesize()`. It cannot produce PCM.
- `LegacyTtsSynthesizer` contains a Java buffered-session scaffold, but the active runtime does not instantiate or call it.
- The recovered 6.5 Java/protobuf code is not proof that its request fields or JNI contract match an ARM64 binary.
- The 6.5 APK native libraries previously inspected are ARM32-only. They cannot be loaded into this ARM64-only app process.
- The separate 39.7 MB ARM64 candidate has matching-looking JNI export names, but symbol names alone do not prove binary/API compatibility, R8 pipeline compatibility, or that it is the old PATTS HMM engine.

## Independent source evidence

Chromium's PATTS documentation identifies PATTS as Google's internal speech synthesis engine and says source-build instructions are for Googlers only:
https://chromium.googlesource.com/chromium/src/+/refs/heads/lkgr-ios-internal/docs/accessibility/patts.md

This supports the conclusion that an authorized public source implementation of the exact legacy backend has not been established by the current investigation. It does not prove that no authorized binary exists elsewhere.

## Decision

Do not wire the ARM64 candidate into the active service yet. Do not route experimental protobuf buffers into it. Do not copy or rename ARM32 libraries into an ARM64 directory. Do not report the app as ready or fabricate PCM.

## Required evidence to pass the next gate

At least one of the following is required:

1. An authorized ARM64 build of the legacy PATTS/Phonetic Arts HMM + Vocaine runtime known to support the KHM R8 `pipeline` and asset format; or
2. An authorized reference implementation/source and exact protocol/schema descriptors sufficient to implement and validate a clean-room ARM64 backend.

Then run an isolated ARM64 test against the exact R8 package and require:
- successful JNI load and initialization;
- real non-empty, non-silent PCM16 mono at 22,050 Hz;
- multiple Khmer test phrases rendered without crashes;
- playback verification on the target Samsung device;
- confirmation that binary and voice redistribution are permitted.

## Current result

**Blocked — no verified compatible ARM64 legacy HMM backend and no real PCM output.** The diagnostic APK may build, but it is not a working Khmer TTS APK.

The only useful next input from outside the repository is an authorized ARM64 legacy engine package/reference implementation, or the exact provenance and license for the existing ARM64 candidate so it can be tested without assuming compatibility.
