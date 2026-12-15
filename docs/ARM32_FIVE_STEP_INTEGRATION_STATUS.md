# ARM32 integration work log — 2026-12-16

## Scope
This work targets the user-supplied Khmer Voice 6.5 APK and KHM R8 voice archive, with ARM32 as the first test target. The legacy engine binaries are inspected locally and are not copied into public source paths. Redistribution rights for those binaries and decompiled classes have not been established.

## Step 1 — Java / protobuf dependency audit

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

### Dependency scope
The decompiled APK contains a large shared obfuscated class graph (1,689 `defpackage` source files). A safe integration needs a deliberately minimized dependency closure for the request, settings, response, and required extensions; blindly copying the entire decompiled APK source would import unrelated app code and is not an acceptable integration approach. The original Android service selects a voice/request object and routes it through `apd`/`apb`; text-to-token conversion is performed in `ati`/`atj` and the `ath` builder, producing `bix` with `biw` tokens. `ape` then submits this request to the native engine. This means a direct `new bix()` plus a text string is not equivalent to the original request-building pipeline. A complete compile-ready closure and exact Khmer request builder still need isolation.

### Step 1 result
JNI ownership and message flow are identified, but the minimal compile-ready Protobuf/request dependency closure has not yet been isolated. Step 1 is therefore **in progress**, not complete. The key request path is now narrowed to `GoogleTTSService` → voice dispatch (`apd`/`apb`) → text normalization/tokenization (`ati`/`atj`/`ath`) → `bix`/`biw` → `ape` → `AbstractTtsController` → `bgl`/`beh`.

## Step 2 — ARM32 native library
- The supplied APK contains `lib/armeabi-v7a/libtts_android.so` and `lib/armeabi-v7a/libtts_android_neon.so` (ELF32 ARM).
- No ARM64 TTS library is present.
- These binaries have not yet been packaged into this app. They must only be loaded in an ARM32 process and must remain private until redistribution rights are confirmed.
- The app's existing `libkhmer_tts_runtime.so` is a diagnostic stub, not the legacy synthesis engine.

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
