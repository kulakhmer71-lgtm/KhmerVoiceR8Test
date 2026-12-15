# KHM R8 × Khmer Voice 6.5: ARM32 integration findings

Date: 2026-12-16
Sources: user-supplied `incoming/khmer-voice-6.5.apk`, `incoming/khm-r8.zip`, and the successful read-only inspection artifact.

## Strong compatibility evidence

The KHM R8 `hmm/pipeline` names the following stream classes:

- `WordUnigramSegmenterStream`
- `RewriteStream`
- `TokenizeAndClassifyGrmStream`
- `VerbalizeGrmStream`
- `BasicPronounceStream`
- `AddSpecificationStream`
- `NewUtteranceToPatts2ConverterStream`
- `Patts2UtteranceToEventStream`
- `Patts1HybridSynthesizerStream`

The supplied Khmer Voice 6.5 ARM32 `libtts_android.so` contains registrations and implementation strings for all of these pipeline stream classes, including the PATTS2 conversion and PATTS1 HMM synthesizer. Its JNI exports exactly match the recovered `AbstractTtsController` methods.

The R8 `hmm/project_hq` declares a Khmer HMM voice, 22,050 Hz sample rate, its acoustic voice file, G2P FST, BLEX lexicon, phonology, and grammar archives. The R8 pipeline and the 6.5 library therefore have a strong structural match. This is materially stronger than merely finding a generic HMM synthesizer in the APK.

## What the evidence does not prove yet

The structural match does not prove that the library successfully loads every R8 resource or emits intelligible Khmer PCM. The next runtime test must:

1. Load the ARM32 `libtts_android.so` in a 32-bit Android process.
2. Initialize the native controller with the exact R8 `hmm/pipeline` text and the R8 `hmm/` project directory.
3. Build the original protobuf request messages (`bix` / `bfw`) using the message definitions recovered from the supplied APK's DEX.
4. Run a short Khmer phrase through the buffered JNI session.
5. Confirm successful end-of-stream, non-empty PCM, 22,050 Hz sample rate, 16-bit mono output, and listenable Khmer speech.
6. Record native logs and output diagnostics; never report success based only on controller initialization.

The current app's `AbstractTtsController` JNI boundary is in place, but the app's `KhmerR8Runtime` still uses the diagnostic native stub. The original ARM32 library has not yet been run against the R8 package end-to-end.

## ARM64 feasibility

The two native libraries in the supplied APK are ELF32 ARM EABI5. They cannot be converted into ELF64 AArch64 by changing ABI folder names, relinking, or running a binary converter. The binary contains 32-bit machine code and 32-bit ABI assumptions.

A genuine ARM64 build is possible only if one of the following is obtained:

- The original native source code and all required dependencies/build configuration, then compile for `arm64-v8a`.
- An official compatible ARM64 build from the engine owner.
- A separately implemented ARM64 runtime that reproduces the required engine behavior and passes the same R8 tests.

Disassembly/decompilation of the ARM32 binary can help understand interfaces and algorithms, but it does not reconstruct the complete original C++ source, build system, or proprietary dependencies. It is not a dependable route to a production-quality ARM64 port.

## Safe next action

Keep the ARM32 candidate isolated in a dedicated test build and do not bundle it into the normal dual-ABI release yet. The normal app must not select an ARM64 process and then attempt to load an ARM32-only library. Once the device-level ARM32 test passes, decide whether to ship an ARM32-compatible build while ARM64 is developed separately.

## Current result

- Pipeline structure match: **strong evidence found**.
- JNI controller signature match: **confirmed**.
- ARM32 library loaded on an Android device: **not yet tested**.
- R8 pipeline initialization: **not yet tested end-to-end**.
- Real Khmer PCM: **not yet produced or heard**.
- Genuine ARM64 runtime: **not present in the supplied APK**.
