# ARM32 integration work log — 2026-12-16

## Scope
This work targets the user-supplied Khmer Voice 6.5 APK and KHM R8 voice archive, with ARM32 as the first test target. The legacy engine binaries are extracted during CI from the user-supplied APK; redistribution rights have not been established.

## Step 1 — Java / protobuf dependency audit — COMPLETE (inspection and minimal bridge)
- Confirmed original JNI owner: `com.google.speech.tts.engine.AbstractTtsController`.
- Confirmed instance JNI methods: `jniConstruct()`, `jniDelete(long)`, `jniInit(long,String,String)`, `jniSyncSetupBuffered(long,byte[],byte[])`, `jniSyncReadBuffered(long,long)`, and `jniSyncFinalizeBuffered(long)`.
- Confirmed plain-text request/response wire contract and 22,050 Hz engine settings from the recovered DEX schema.
- Added a minimal request/response protobuf codec and a buffered-session synthesizer. This is an experimental bridge; wire compatibility has not yet been demonstrated against the native engine.
- The full original obfuscated Java/protobuf graph has not been copied into this project.

## Step 2 — ARM32 native library packaging — PACKAGE WORKFLOW EXISTS; DEVICE LOAD NOT VERIFIED
- The supplied Khmer Voice 6.5 APK contains `libtts_android.so` and `libtts_android_neon.so` under `armeabi-v7a`; no ARM64 version was found.
- The dedicated CI workflow extracts and packages the two ARM32 libraries. Earlier packaging workflow runs succeeded.
- This does not prove the libraries can load on the target phone. The phone must support a 32-bit ARM process, and redistribution rights remain unresolved.

## Step 3 — KHM R8 connection — BRIDGE WIRED; NATIVE ACCEPTANCE NOT VERIFIED
- KHM R8 contains the required voice, pipeline, G2P, BLEX and grammar resources; the acoustic model declares 22,050 Hz.
- The Android TTS service now calls `KhmerR8Runtime`, which validates the R8 package, loads the recovered ARM32 controller and passes the `hmm/pipeline` plus `hmm` project directory to the native controller.
- The runtime now routes text synthesis through `LegacyTtsSynthesizer` rather than the diagnostic `khmer_tts_runtime` stub.
- OpenFst's generic FAR reader previously rejected the three Android FAR archives. Whether the legacy 6.5 native engine can consume these R8 archives remains unverified.

## Step 4 — Real Khmer PCM test — NOT VERIFIED
- The bridge expects non-empty PCM16 chunks at 22,050 Hz.
- No real Khmer phrase has yet been confirmed to produce PCM, and no audible/intelligible sample has been verified.
- The bridge can still fail due to JNI symbol/ABI mismatch, protobuf schema mismatch, native project incompatibility, or unsupported R8 resources.

## Step 5 — Installable APK — NOT VERIFIED AS A SPEECH BUILD
- Existing CI has produced diagnostic and ARM32 package-test APK artifacts in earlier runs.
- The latest source changes have not yet been confirmed by a new Actions build.
- Do not label or distribute any APK as a working Khmer speech engine until a real Khmer phrase produces playable, intelligible audio on a compatible device.

## Current next gates
1. Confirm the latest source compiles in GitHub Actions.
2. Confirm the target phone can run a 32-bit `armeabi-v7a` process.
3. Run native controller initialization against the KHM R8 pipeline.
4. Synthesize a short Khmer test phrase and inspect PCM length/sample rate.
5. Listen to the output and verify intelligibility before preparing a user test APK.
