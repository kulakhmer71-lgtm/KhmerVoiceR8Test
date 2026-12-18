# KHM R8 ARM64 Compatibility Gate

Audit date: 2026-12-18
Repository branch: `work/khm-r8-native-engine`
Baseline commit: `5dcf6d466fcaef3678d1b3b37e6915ab51098202`

## Decision

**Do not integrate the inspected ARM64 candidate into the production APK yet.**
The candidate's exported JNI class does not match the JNI bridge currently used
by this application. More importantly, the source APK from which it was
extracted has a modern VoiceLM loading path that is distinct from the old
Google Legacy HMM helper. Compatibility with the supplied KHM R8 HMM pipeline
has not been demonstrated.

## Evidence checked

1. The candidate archive contains an ELF64 AArch64 shared library
   (`libtts_android.so`, approximately 39.7 MB). Its SONAME is
   `libgoogle_speech_sbg_tts_jni.so`, which differs from the archive filename.
   The SONAME difference is a packaging/load-name item to investigate, not
   proof of incompatibility by itself.
2. The candidate exports JNI entry-point names associated with
   `com.google.speech.tts.engine.AbstractTtsController`, including
   `jniConstruct`, `jniDelete`, `jniInit`,
   `jniSyncSetupBuffered`, `jniSyncReadBuffered`, and
   `jniSyncFinalizeBuffered`.
3. The prior MultiVoice 0.371 APK audit found that its DEX uses a modern
   Google VoiceLM loader which looks for `backend_pipeline.textproto`,
   `pipeline.pb`, and a `speaker: "khm"` declaration. The original KHM R8
   archive is a legacy HMM package and does not contain those modern VoiceLM
   resources.
4. The same audit found no old LegacyKhmer IPC client classes/package strings
   in the inspected MultiVoice 0.371 DEX. Therefore the presence of the ARM64
   Google JNI library in that APK does not establish that MultiVoice 0.371
   invokes the old HMM helper or supports the old KHM R8 pipeline.
5. The old Google Legacy helper inspected separately contains only an
   ARM32 `libtts_android.so` and uses a signature-protected IPC provider.
   Modifying/repacking that helper breaks its original signature trust; the
   original signing key is not available in this project.
6. The current application instead loads
   `libkhmer_tts_runtime.so` and declares JNI methods on
   `com.kula.khmervoicer8.KhmerR8Runtime`:
   `nativeIsReady(String)`, `nativeBackendStatus()`,
   `nativeSynthesize(String, String)`, and `nativeStop()`.
7. The current C++ implementation is a diagnostic/resource-validation layer.
   It deliberately returns `JNI_FALSE` from `nativeIsReady` and `nullptr`
   from `nativeSynthesize`. This is correct fail-closed behavior.
8. The app Gradle configuration builds only `arm64-v8a` and uses the project's
   CMake target `khmer_tts_runtime`. The candidate library is not currently
   wired into that runtime.
9. Exported short JNI symbol names alone do not establish Java method
   descriptors, field lookups, initialization parameters, protobuf wire
   compatibility, or successful loading of the KHM R8 pipeline.
10. The supplied Khmer Voice 6.5 runtime previously inspected is ARM32 only.
    It cannot be loaded directly into this ARM64-only app process. Renaming or
    repackaging an ARM32 ELF does not convert it to ARM64.

## Required gates before APK integration

- **Gate A — identify the runtime:** determine whether the ARM64 candidate
  actually implements the legacy PATTS/HMM pipeline or only the newer VoiceLM
  path. Do not infer this from JNI names or binary size.
- **Gate B — interface:** obtain an authorized controller/API contract and
  verify exact Java native method descriptors, initialization inputs, and
  request/response message schemas. Do not guess serialized protobuf data.
- **Gate C — model loading:** verify that the candidate is legally usable and
  technically compatible with the exact `km-kh-x-khm` revision-8 pipeline.
- **Gate D — runtime smoke test:** in an isolated test process, load the
  ARM64 runtime, initialize it with the original R8 pipeline and assets, and
  capture explicit initialization/read errors. A successful library load is
  not a synthesis pass.
- **Gate E — real audio:** synthesize fixed Khmer test phrases and verify
  non-empty PCM16 mono at 22,050 Hz, plausible duration, non-silence, and
  intelligible Khmer speech with a Khmer listener on the target Android device.
- **Gate F — app integration:** only after Gates A–E pass, connect the tested
  backend to `KhmerR8Runtime`, retain cancellation/error handling, and build
  the installable APK.

## Licensing and packaging boundary

The inspected candidate and legacy Google runtime are proprietary components.
Do not copy or redistribute them into this project unless redistribution and
use rights are established. A static inspection report is not permission to
package a binary. Prefer an authorized redistributable runtime or a clean-room
implementation from documented interfaces and formats.

## Current verified status

- ARM64 candidate architecture and exported JNI entry-point names: inspected.
- MultiVoice 0.371 modern VoiceLM loader vs old Legacy HMM helper: distinguished
  by prior DEX/resource audit.
- Direct compatibility with the app's current JNI bridge: **not established**.
- Compatibility with original KHM R8 revision 8: **not established**.
- Runtime initialization with R8: **not tested / not verified**.
- Real Khmer PCM generation: **not verified**.
- Working speech APK: **not ready**.

Keep the app reporting the engine unavailable until real KHM R8 speech passes
the on-device acceptance test.