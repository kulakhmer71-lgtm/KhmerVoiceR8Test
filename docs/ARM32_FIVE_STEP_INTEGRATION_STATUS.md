# ARM32 integration work log — 2026-12-16

## Scope
This work targets the user-supplied Khmer Voice 6.5 APK and KHM R8 voice archive, with ARM32 as the first test target. The legacy engine binaries are inspected locally and are not copied into public source paths. Redistribution rights for those binaries and decompiled classes have not been established.

## Step 1 — Java / protobuf dependency audit — COMPLETE (inspection only)

### Confirmed
- The APK's Java sources contain 1,689 classes in the obfuscated `defpackage` namespace.
- The original native JNI owner is `com.google.speech.tts.engine.AbstractTtsController`.
- Its JNI methods are instance methods, not static methods. The native signatures are:
  - `jniConstruct()`
  - `jniDelete(long)`
  - `jniInit(long, String, String)`
  - `jniSyncSetupBuffered(long, byte[], byte[])`
  - `jniSyncReadBuffered(long, long)`
  - `jniSyncFinalizeBuffered(long)`
- The original controller serializes `bix` and `bfw` protobuf-nano messages through `bco.a(...)`; it parses `bgl` responses and wraps session handles in `bdy`.
- The original synthesis driver `defpackage.ape` creates a `bfw` engine-settings message, sets 22,050 Hz, requests buffered synthesis, repeatedly reads `bgl`, and forwards `beh.a` PCM bytes to Android's `SynthesisCallback`. It rejects output whose sample rate is not 22,050 Hz.
- `AndroidTtsController` is a concrete subclass which implements JNI loading and logging. It is not sufficient by itself to synthesize; the request builder and the Protobuf-nano message graph are also needed.

### Critical integration mismatch found
The app's current `AbstractTtsController.java` is a static-method shim, whereas the recovered original is an abstract class with instance native methods, controller state, initialization and Protobuf serialization methods. It is not a faithful Java integration boundary yet. Do not assume that the current shim plus the .so can perform synthesis.

### Minimal plain-text request contract now identified
- The normal plain-text path is `ati` → `atj.b(text, null)` → `ath` → `atg`.
- `atj.a(text, null)` creates a `biw` token of text type (field 1 / `q`); `ath` places it in a `bix` request and `atg` supplies the corresponding default span metadata.
- `ape.a(...)` submits `atg.a` (`bix`) with the engine-specific `bfw` settings. The confirmed settings are `bfw.a=true`, `bfw.b=512`, and extension `bhb` containing `bha` → `bjc.a=22050.0f`.
- The controller serializes `bix` and `bfw` using `bco.a(...)`; it parses native response bytes into `bgl`, whose PCM payload is `beh.a` and sample rate is `beh.b`.
- Therefore the minimal *plain text* request contract is known: `biw`, `bix`, `ath`/`atg` (or equivalent plain-text construction), `bfw`, `bhb`/`bha`/`bjc`, Protobuf-nano base/runtime, `bgl`/`beh`, and the controller/session wrapper. SSML and rich `TtsSpan` requests require additional classes and are explicitly out of scope for the first Khmer text test.

### Dependency scope
The decompiled APK contains a large shared obfuscated class graph (1,689 `defpackage` source files). A safe integration needs a deliberately minimized dependency closure for the request, settings, response, and required extensions; blindly copying the entire decompiled APK source would import unrelated app code and is not an acceptable integration approach. The original Android service selects a voice/request object and routes it through `apd`/`apb`; the minimal plain-text contract above is now identified, but it has not yet been ported or compiled in this app.

### Step 1 result
JNI ownership and message flow are identified, but the minimal compile-ready Protobuf/request dependency closure has not yet been isolated. Step 1 audit is **complete**: the plain-text Java/Protobuf request and response contract has been identified from the original APK. This is an inspection milestone only; the recovered classes have not yet been ported, compiled, or invoked in the new app. The path is `GoogleTTSService` → voice dispatch (`apd`/`apb`) → text normalization (`ati`/`atj`/`ath`) → `bix`/`biw` → `ape` → `AbstractTtsController` → `bgl`/`beh`.

## Step 2 — ARM32 native library — IN PROGRESS
- The supplied APK contains `lib/armeabi-v7a/libtts_android.so` and `lib/armeabi-v7a/libtts_android_neon.so` (ELF32 ARM); no ARM64 TTS library is present.
- Added a Gradle `-Parm32Only=true` option so the dedicated test package can contain only `armeabi-v7a`, without changing the existing dual-ABI diagnostic build.
- Added `.github/workflows/android-arm32-legacy-package.yml`. It extracts the two native libraries from the private, user-supplied APK during CI, verifies their paths, packages them under `jniLibs/armeabi-v7a`, builds an ARM32-only APK, and checks that no ARM64 library is present.
- First CI attempt reached the verification step but failed because the workflow compared a 40-character Git SHA-1 value against a SHA-256 checksum. That incorrect comparison was removed. A successful build with both libraries in the APK is still pending.
- These binaries must only be loaded in an ARM32 process and must remain private until redistribution rights are confirmed. The app's existing `libkhmer_tts_runtime.so` remains a diagnostic stub, not the legacy synthesis engine.

## Step 3 — KHM R8 model connection
- The KHM R8 archive has the expected 18 required resources and the acoustic voice header reports 22,050 Hz.
- The custom G2P and BLEX signatures are recognized.
- The current OpenFst FAR reader rejects all three Android grammar FAR files. The legacy engine may use a compatible internal reader, but this has not been proven by running the engine.
- No end-to-end engine initialization against the KHM R8 model has been performed.

## Step 4 — Real Khmer PCM test
Not yet possible: no valid engine initialization and buffered synthesis request has been executed against the R8 model. No PCM or audible Khmer sample has been produced. The app must not fabricate PCM or claim readiness.

## Step 5 — ARM32 APK
The existing workflow builds a diagnostic dual-ABI APK. It does not yet package or invoke the recovered ARM32 legacy engine. A separate ARM32 build is not a speech-capable release until Steps 1–4 pass.

## Acceptance gates
1. Correct original JNI controller class and instance signatures.
2. Exact request/settings protobuf messages serialize successfully.
3. Legacy ARM32 engine loads in a 32-bit process and accepts the R8 pipeline/project.
4. Buffered read returns non-empty PCM at 22,050 Hz for Khmer text.
5. Audio is playable and intelligible; only then produce and label the ARM32 APK as a speech test build.
