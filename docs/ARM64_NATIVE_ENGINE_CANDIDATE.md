# ARM64 native engine candidate investigation

## Decision: research-only; do not package or load

The archive `incoming/KHM-R8-ARM64-Native-Candidate.zip` contains an ARM64 ELF library (~39.7 MB) and a README. It is retained only as an isolated research input. It is not copied into `app/src/main/jniLibs`, is not part of the APK build inputs, and must not be treated as a working KHM R8 engine.

## Verified ELF findings

- ELF class: ELF64, machine: AArch64, Android API 26.
- Embedded library filename: `libtts_android.so`.
- ELF SONAME: `libgoogle_speech_sbg_tts_jni.so` (does not match the archive filename).
- The library exports JNI functions for `com.google.speech.tts.engine.AbstractTtsController`, including `jniConstruct`, `jniDelete`, `jniInit`, `jniInitWithOverride`, `jniSyncSetupBuffered`, `jniSyncFinalizeBuffered`, and `jniSyncRun`.
- It does **not** export `AbstractTtsController_jniSyncReadBuffered`. A read-buffer method with a similar name belongs to a different Java owner, `com.google.android.apps.speech.tts.googletts.local.greco3.AndroidComposerImpl`. That is not interchangeable with the recovered controller method.

## Compatibility decision

The recovered legacy `AbstractTtsController` bridge expects the complete method set, including `jniSyncReadBuffered(long,long)`. The candidate therefore does not match the bridge's JNI contract. Its SONAME mismatch is an additional packaging/loading concern. Matching architecture or some symbol names does not establish protobuf, pipeline, project-directory, model, or PCM compatibility.

**Do not bundle or load this 39 MB candidate in the KHM R8 APK.** Do not rename its library, alias JNI methods, or claim it is compatible based on ELF inspection alone. Keep it in `incoming/` solely for offline analysis until its actual Java owner/controller and complete synthesis protocol are recovered and proven against KHM R8.

## Safe build policy

- The APK build stages only `incoming/khm-r8.zip` as a voice-data asset.
- The ARM32 Khmer Voice 6.5 libraries remain reference material and are not loadable inside this ARM64-only app process.
- ARM64 native synthesis remains **not integrated** until a compatible ARM64 implementation passes an end-to-end test: initialize with KHM R8, synthesize real Khmer text, and produce valid playable PCM/WAV.
