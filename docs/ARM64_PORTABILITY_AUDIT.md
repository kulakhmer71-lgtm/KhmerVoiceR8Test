# ARM64 portability audit: Khmer 6.5 / ARM32 reference

Date: 2026-12-17
Target branch: `test/arm64-only-khm-r8`
Reference branch inspected: `work/khm-r8-native-engine`

## Scope and safety

This audit is limited to the KhmerVoiceR8Test repository. The ARM64 branch is
the only target for changes. The reference branch is treated as a source of
behavioral and interface clues, not as a source from which to copy proprietary
Google implementation code or ARM32 native binaries.

## Confirmed branch facts

- `work/khm-r8-native-engine` is explicitly ARM32-only in
  `app/build.gradle` (`abiFilters 'armeabi-v7a'`).
- Its `KhmerR8Runtime.java` imports
  `com.google.android.tts.local.greco3.AndroidTtsController` and calls
  `LegacyTtsSynthesizer`; it is coupled to the old Google runtime and must
  not be copied into the ARM64 clean-room runtime.
- The reference branch's Google native libraries are ARM32-only according to
  the APK inspection recorded in `KHM_R8_RUNTIME_FINDINGS.md`. They cannot
  be loaded into an ARM64 process.
- `VoicePackageInstaller.java` and `KhmerVoiceTtsService.java` are byte-for-byte
  identical on the reference and ARM64 branches. No port is needed for these
  files.
- The ARM64 branch already has a pure-Java `KhmerR8PausePolicy`; it does not
  depend on Android JNI or CPU ABI.
- The ARM64 branch's `KhmerR8Runtime.java` is deliberately clean-room and
  does not import the legacy controller. Keep that boundary.

## Portability classification

### Safe to reuse as behavior/specification

- Sentence-oriented synthesis and ordered PCM delivery as a design pattern.
- A synthesis lock and generation counter so stop/cancel cannot be undone by
  queued work.
- The bounded utterance buffer and explicit PCM16 size checks.
- Locale-independent Java text handling and punctuation pause policy.
- Voice package installation, metadata validation, and Android TTS service
  behavior already shared byte-for-byte by both branches.

These are patterns to implement or retain in the clean-room ARM64 code. They
are not permission to copy proprietary implementation code.

### Do not copy into ARM64

- `libtts_android.so` or `libtts_android_neon.so` from the ARM32 APK.
- `AndroidTtsController`, its JNI bindings, or Google protobuf session
  classes from the supplied proprietary APK.
- The reference branch's `KhmerR8Runtime.java` legacy implementation.
- Any ARM32 `.so`, ABI-specific linker flags, or Gradle ABI filters.

### Still unresolved; cannot be fixed by Java-only porting

- The exact KHM R8 Phonetic Arts HMM payload decoder.
- The custom Google/Phonetic-Arts OpenFst types used by the three FAR files.
- The compatible Vocaine acoustic-parameter-to-PCM vocoder.
- A verified independent implementation or separately licensed runtime for
  these components.

## Integration order

1. Keep the ARM64-only ABI filter and the original KHM R8 archive unchanged.
2. Retain the current clean-room JNI boundary and never mark it ready merely
   because assets or a FAR header can be read.
3. Port only generic orchestration behavior (cancellation, sentence ordering,
   bounded PCM buffering) into the clean-room runtime, with unit tests.
4. Resolve FAR custom FST readers and the actual FLINT-HMM/Vocaine decoder
   independently; no guessed protobuf payloads or fabricated PCM.
5. Enable Android TTS synthesis only after non-empty PCM16 is produced from
   the actual KHM R8 model and audible Khmer is confirmed on-device.

## Result of this first audit

The useful cross-architecture Java service and package installer are already
shared and identical; copying them again would add risk without benefit.
The meaningful reusable contribution from the ARM32 reference is behavioral
orchestration, not its old native engine. No ARM32 native binary or legacy
Google runtime code has been added to the ARM64 branch.
