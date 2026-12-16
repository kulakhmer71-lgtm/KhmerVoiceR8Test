# KHM R8 and Google TTS 6.5 runtime findings

This document records inspection results from the user-provided Google TTS 6.5 APK
and the KHM R8 voice archive. It describes observed interfaces and file formats;
it does not reproduce Google implementation code.

## Google TTS 6.5 APK

- Inspected APK size: 21,524,341 bytes.
- SHA-256: `1b72ed64e55d8c0d9ecd68d2c3057fa9c89addc89e40971ed8d9995846a623ed`.
- Native library present: `lib/armeabi-v7a/libtts_android.so` and
  `lib/armeabi-v7a/libtts_android_neon.so`.
- No ARM64 native library was found in this APK.
- The APK's bundled voices are English LSTM voices; the Khmer KHM R8 model is
  a separate downloadable voice package.

### JNI boundary observed

The native library exports methods for
`com.google.speech.tts.engine.AbstractTtsController`:

- `jniConstruct`
- `jniInit`
- `jniDelete`
- `jniSyncSetupBuffered`
- `jniSyncReadBuffered`
- `jniSyncFinalizeBuffered`

The Java controller interface inspected in the APK uses a native handle,
passes pipeline text during initialization, and exposes buffered synthesis
request/response operations. The exact protobuf request and response schema
still needs to be identified before a compatible independent controller can
be implemented.

### Native runtime capabilities observed

Strings and exported symbols in `libtts_android.so` show that it contains
Google speech TTS pipeline infrastructure, including:

- synchronous and local pipeline runners;
- PATTS2 utterance conversion and event handling;
- `Patts1HybridSynthesizerStream`;
- `HmmVoiceResource` and the HMM synthesis path;
- HMM PDF pools and parameter-to-speech conversion;
- Vocaine vocoder prerequisite and DSP components.

This is strong evidence that the 6.5 native runtime contains the HMM synthesis
components expected by the KHM R8 pipeline. It is not evidence that the binary
may be redistributed or embedded in this project.

## KHM R8 package findings

The inspected archive contains 20 entries and approximately 6.83 MB of
uncompressed data. The voice is identified as:

- Voice ID: `km-kh-x-khm`
- Locale: `km-KH`
- Speaker: `khm`
- Voice family: legacy HMM
- Output sample rate: 22,050 Hz

Important resources:

| Resource | Observed purpose / format |
| --- | --- |
| `pipeline` | Text pipeline definition and resource graph |
| `greco_hmm_voice_...voice` | Phonetic Arts HMM voice model; starts with `PHONETIC-ARTS3` |
| `g2p_...fst` | OpenFst compact low-order FST |
| `rewrite_android.far` | OpenFst FAR archive |
| `tokenize_and_classify_android.far` | OpenFst FAR archive |
| `verbalize_android.far` | OpenFst FAR archive |
| `compressed_lexicon_km_kh.blex` | Phonetic Arts compressed lexicon, Format 05 |
| `phonology.pb` | Khmer phonology data |
| `phoneme_hmm.params` | HMM linguistic feature definitions |
| `engine_hmm_22050_vocaine-embedded_mcep.cfg` | Embedded HMM / Vocaine synthesis settings |

The pipeline explicitly references streams and resources such as
`WordUnigramSegmenterStream`, `RewriteStream`,
`TokenizeAndClassifyGrmStream`, `VerbalizeGrmStream`,
`BasicPronounceStream`, `AddSpecificationStream`,
`Patts1HybridSynthesizerStream`, and `HmmVoiceResource`.

## Engineering implications

1. The KHM R8 archive is a complete collection of voice and linguistic assets,
   not a standalone executable synthesizer.
2. The OpenFst files cover only some linguistic resources. They do not decode
   the Phonetic Arts HMM voice file or implement the Vocaine vocoder.
3. A compatible runtime must implement the pipeline components, model loading,
   HMM inference, duration/acoustic parameter generation, vocoding, and PCM
   output at the configured sample rate.
4. The current C++ JNI library in this repository is an independent diagnostic
   foundation. It validates expected resources and deliberately reports the
   engine unavailable until a real decoder exists.
5. Do not copy or package Google's proprietary native library or Java code in
   this project unless the project obtains the necessary redistribution rights.
   A clean-room implementation or a separately licensed runtime is required.

## Next technical milestones

- Identify the exact buffered JNI request/response protobuf schema and
  controller lifecycle from the supplied APK.
- Determine whether a separately licensed or open implementation can read
  the Phonetic Arts HMM voice and Vocaine parameter format.
- If no compatible runtime is available, scope a clean-room decoder as a
  separate project with test vectors before connecting it to Android TTS.
- Add real PCM synthesis tests; only then change the engine readiness result
  from unavailable to available.


## Additional DEX string inspection (2026-12-13)

A second inspection of the supplied APK's `classes.dex` confirmed additional
controller diagnostics and protocol clues:

- The DEX contains the MIME/protocol label
  `application/vnd.google.proto; proto=speech.SynthesisEngineSpecificRequest`.
- It contains controller failure messages for loading pipeline definitions,
  initializing buffered synthesis, invalid response data, and malformed
  protocol buffers.
- It contains the Java-side method names
  `initBufferedSession`, `readBuffered`, and `finalizeBufferedSession`,
  alongside the JNI buffered methods.
- These strings establish that the controller uses a protobuf-based
  engine-specific request and a buffered local synthesis session. They do
  **not** identify the concrete request/response message fields or the binary
  schema required by the JNI calls. No protobuf schema has been verified yet.

This means the buffered JNI entry points are not enough by themselves to build
an interoperable controller. The next investigation must recover the Java
call sequence and identify the concrete message classes passed to
`jniSyncSetupBuffered` and returned by `jniSyncReadBuffered`. Until that is
verified, the project must not guess protobuf layouts or pass fabricated
buffers to the native library.

## CI verification

GitHub Actions run `49026870014` for commit
`eb6015827f96e2ad1e4d5b5427a24b483c4db2a5` completed successfully. The
`build` job completed Android SDK setup, NDK/CMake installation, Gradle
configuration, native ABI debug APK build, and artifact upload. This verifies
the current project builds for its configured ABIs; it does not verify Khmer
speech synthesis.


## Compatibility decision: generic HTS engines are not a drop-in runtime (2026-12-13)

A check of the public HTS Engine API documentation and source confirms that
HTS Engine loads HTS voice files (commonly distributed as `.htsvoice`) and
expects HTS model structures such as duration PDFs/trees, parameter-stream
PDFs/trees, windows, and GV models. The KHM R8 archive inspected above instead
contains a Phonetic Arts model whose `.voice` begins with
`PHONETIC-ARTS3`, plus Phonetic Arts lexicon and a Google-specific pipeline.
The formats and runtime contracts have not been shown to be compatible.

Consequences:

- Do not feed the KHM R8 `.voice` file to HTS Engine and claim support.
- Do not rename the file or convert its extension; that does not convert its
  binary model format.
- HTS Engine may be useful only if a separately trained/exported HTS Khmer
  voice is obtained. That would be a different voice/model, not the supplied
  KHM R8 voice.
- Keep the current native backend unavailable until a compatible decoder,
  duration/acoustic inference, and vocoder are demonstrated against the
  actual KHM R8 assets.

The current public Google AI Edge TTS model catalogue also does not list Khmer
among the supported locales for its published Kokoro, PocketTTS, and Phonon
bundles. Those models are therefore not a verified substitute for the
requested KHM R8 voice.

This is a compatibility assessment, not a statement that no independent
implementation is possible. It records that neither generic HTS Engine nor
the currently documented Google AI Edge model bundles can presently be
treated as a working KHM R8 decoder.


## Alternative Khmer TTS models investigated (2026-12-13)

These are possible fallback or research candidates if the exact KHM R8 runtime
cannot be implemented. None of them is the Google KHM R8 voice, and none is
being substituted into the app without approval.

### Meta MMS Khmer TTS

- Model: `facebook/mms-tts-khm`
- Architecture: VITS, end-to-end waveform generation.
- Published model card reports 36.3 million parameters.
- Transformers usage is documented; the checkpoint is not an Android-ready
  APK or an ONNX/TFLite package.
- License shown on the model card: CC-BY-NC 4.0 (non-commercial).
- This is the smallest published Khmer model found in this search and may be
  a candidate for a technical mobile-port experiment, subject to license
  compatibility and conversion/runtime testing.
- It has a different voice/model from Google KHM R8.

### VoxPocket v6.3 Khmer + English

- Model: `muyleanging/VoxPocket-v6`
- Model card describes a 0.89B-parameter model, based on VoxCPM 1.5.
- License shown: Apache-2.0, with model-specific attribution and voice-use
  conditions described by its author.
- It requires the VoxCPM runtime and model weights; the published instructions
  are Python-based. It is not presently a lightweight Android-native engine.
- It is a stronger research candidate for Khmer quality, but its size and
  runtime make it unsuitable as the first fast Android integration target.

### F5-TTS Khmer

- Model: `REaksaa/F5-TTS-Khmer`
- Model card describes approximately 345M parameters, 24 kHz output, and a
  Khmer G2P frontend.
- The model card shows MIT, but deployment/runtime details still need review.
- It is not a direct KHM R8 decoder and has no verified Android-native package.

### Recommended engineering decision

1. Preserve KHM R8 as the primary target. Do not replace its assets or claim
   another model is the same Google voice.
2. Keep the current JNI readiness result false until actual synthesis tests pass.
3. For the shortest independent proof-of-concept path, evaluate MMS Khmer VITS
   conversion to ONNX and test CPU inference on Android. This is an optional
   alternate voice and is blocked on the non-commercial license review.
4. If the user requires the exact KHM R8 voice only, skip alternate-model
   integration and continue reverse-engineering the permitted interface or
   pursue a licensed compatible runtime.

Sources reviewed:
- Meta MMS Khmer model card: https://huggingface.co/facebook/mms-tts-khm
- VoxPocket model card: https://huggingface.co/muyleanging/VoxPocket-v6
- F5-TTS Khmer model card: https://huggingface.co/REaksaa/F5-TTS-Khmer
- HTS Engine API: https://hts-engine.sourceforge.net/

## Project scope freeze: exact KHM R8 only (2026-12-13)

The project owner has explicitly confirmed that development must continue with
the supplied Google legacy Khmer KHM R8 voice only. Do not integrate, substitute,
or prioritize MMS, F5-TTS, VoxPocket, HTS-trained voices, or any other voice
model in this project. The alternative-model notes above are historical
research only and are not an approved implementation path.

### Required implementation order

1. Continue reverse-engineering the supplied legacy TTS runtime interface
   without copying or redistributing proprietary Google binaries or code.
2. Recover and document the actual Java controller lifecycle and the exact
   protobuf classes/serialization used by the buffered synthesis methods.
3. Determine the lawful, technically compatible route to execute the KHM R8
   pipeline, including the Phonetic Arts HMM voice decoder and Vocaine vocoder.
4. Implement a clean-room or separately licensed compatible runtime, with
   small reproducible test vectors for Khmer text, intermediate parameters,
   and PCM output.
5. Connect the verified runtime to the existing Android TTS service.
6. Keep native readiness false and return no synthetic PCM until real KHM R8
   speech is generated and checked on-device.

### Acceptance criteria

- The installed model identity remains `km-kh-x-khm`, revision 8, locale
  `km-KH`, 22,050 Hz.
- Speech is generated from the actual supplied KHM R8 model assets.
- The output contains audible Khmer speech, not silence, tones, placeholder
  samples, or output from another installed TTS engine.
- The Android TTS service reports Khmer available only after the real backend
  passes synthesis and device tests.
- Existing system Google TTS is not overwritten or modified.

## Additional Google TTS 3.11.12 archive comparison (2026-12-13)

The separately uploaded 288,196,830-byte Google TTS 3.11.12 all-voices APK
was inspected locally. It contains a Khmer voice directory
`assets/voices/km-kh-x-khm/`, but its top-level protobuf metadata identifies
**revision 5**, not the requested revision 8:

- Revision 5 APK metadata: field 3 = 5; voice ID field 9 =
  `km-kh-x-khm`; locale field 14 = `km-KH`.
- Supplied R8 archive metadata: field 3 = 8; voice ID field 9 =
  `km-kh-x-khm`; locale field 14 = `km-KH`.

Both archives contain 18 corresponding voice files. Ten are byte-identical;
eight differ: the HMM `.voice`, G2P FST, compressed lexicon, rewrite FAR,
tokenize/classify FAR, verbalize FAR, pipeline, and top-level metadata.
Therefore the 3.11.12 bundled Khmer data is the same voice family but is not
the user's KHM R8 package and must not be substituted for it.

The 3.11.12 APK's native TTS libraries are present only under
`lib/armeabi-v7a/` (32-bit ARM). The APK also exposes the same
`AbstractTtsController` JNI lifecycle and the native protobuf descriptor
names `SynthesisEngineSpecificRequest` and
`SynthesisEngineSpecificResponse`. Its embedded engine-specific wrapper
references `patts_request` / `patts_response`; the PATTS request descriptor
contains `tts_input` and `request_params`, and request parameters include
`buffered_mode` and `generate_diagnostics`. This is a useful protocol clue,
but does not yet recover the complete serialized request/response schema or
the Java-side controller call sequence.

This APK is being used only as a static research reference. Its proprietary
runtime is not copied into this project.

## Strict KHM R8 package identity validation

The installer previously checked only that metadata existed, which could
accept an older KHM package placed under the R8 folder name. The installer now
parses the top-level protobuf wire fields and requires all three exact values:
revision field 3 = 8, voice ID field 9 = `km-kh-x-khm`, and locale field 14 =
`km-KH`. The runtime's model inspection uses the same validator. A revision 5
package is rejected before activation or synthesis readiness checks.


## Java controller lifecycle recovered from DEX (2026-12-13)

A manual DEX class-data and Dalvik instruction inspection recovered the
non-native control flow in `com.google.speech.tts.engine.AbstractTtsController`.
This is more specific than the earlier string-only observation:

1. `init(InputStream, String)` first calls `loadJni()`. If loading fails,
   it logs `Failed to load JNI` and returns failure.
2. It then calls `jniConstruct()` to create a native controller handle.
3. The pipeline definition is read from the supplied `InputStream` as UTF-8
   text by `readFileToString`.
4. The resulting pipeline text and the second initialization string are passed
   to `jniInit(handle, pipelineText, initString)`. A false result is logged
   as `Failed to load pipeline definitions!`.
5. `initBufferedSession(requestObject, responseObject)` serializes both
   Java message objects to byte arrays, then calls
   `jniSyncSetupBuffered(handle, requestBytes, responseBytes)`. The returned
   native long is wrapped in a buffered-session object. A zero/invalid session
   is logged as `Failed to init buffered synthesis!`.
6. `readBuffered(session)` passes the controller handle and session handle
   to `jniSyncReadBuffered(handle, sessionHandle)`. The returned byte array
   is parsed into a Java response message. A parse failure is logged as
   `Bad protocol buffer from TTS engine`.
7. `finalizeBufferedSession(session)` calls
   `jniSyncFinalizeBuffered(sessionHandle)`; controller deletion separately
   calls `jniDelete(handle)`.

The DEX method descriptors show that the buffered setup accepts two
obfuscated Java message types (`Laoc;` and `Lalf;` in this APK build), while
the read path parses bytes into another message type (`Lalu;`). These are
obfuscation-era class descriptors, not verified semantic protobuf names.
The native library contains descriptors for
`.speech.SynthesisEngineSpecificRequest`,
`.speech.SynthesisEngineSpecificResponse`,
`.speech.patts.PattsRequest`, and
`.speech.patts.PattsResponse`, but the exact mapping from the Java
obfuscated classes to these message types and their serialized field numbers
has not yet been proven.

### What this establishes, and what it does not

- The controller lifecycle and byte-array boundaries are now recovered from
  Java bytecode rather than inferred only from strings.
- The pipeline text is an explicit initialization input; it is not simply
  discovered by the native library from the model directory.
- Buffered synthesis uses two serialized setup messages and a separately
  returned serialized response.
- This does **not** yet provide the full protobuf field schema, prove that a
  clean-room implementation can interoperate with Google's native runtime,
  or provide the Phonetic Arts HMM decoder and Vocaine vocoder.
- Do not fabricate request buffers or change native readiness based on this
  partial protocol recovery.


## American English support using the same Google TTS 6.5 synthesizer (2026-12-16)

The user's supplied APK `សំឡេងខ្មែរ 6,5_mod(1).apk` was re-inspected from the Library.
Its SHA-256 is `1138d89de0b86b3260433b5cc64ba20ae5778c0fca7fa1970a76feaef3fcadbf`.
It contains the ARM32 Google TTS native libraries:

- `lib/armeabi-v7a/libtts_android.so`
- `lib/armeabi-v7a/libtts_android_neon.so`

It also contains a complete US English voice package `assets/voices/en-us-x-sfg/`.
The English model is not just a short dictionary. It includes:

- `compressed_lexicon_en_us.blex` (3,735,596 bytes)
- `g2p_m3_syls0_stress0_en-US.fst` (554,536 bytes)
- `phonology.cfg`, declaring `accent "US"` and `language "en-US"`
- `disambiguation_rules_us.pb`, `default_normalizations.pb`,
  `normalization_overrides.pb`, `regexp_rewrite.pb`
- English tokenization, verbalization, affix and pronunciation FAR resources
- embedded LSTM duration and speech models, with a 22,050 Hz output pipeline

The English pipeline uses the same Google TTS native library/controller family,
but it loads an English-specific pipeline and English acoustic/linguistic voice
resources. The Khmer KHM R8 voice remains a separate Khmer HMM model with its
own Khmer pipeline, G2P, lexicon and acoustic model.

### Correct single-engine architecture

The intended design can still use **one synthesizer runtime**, not a second TTS
engine:

- Khmer text -> the existing KHM R8 voice data and Khmer pipeline.
- English text -> the US English `en-us-x-sfg` voice data and English pipeline.
- Mixed text -> split into language spans and submit each span to that same
  synthesizer runtime, preserving order and pauses.

The English voice data is a language-specific model package, not a new
synthesizer engine. This is the technically appropriate route for natural
American-English pronunciation, stress, vowel/consonant handling, spelling,
numbers, punctuation, and common text normalization. A Khmer-only G2P
transliteration table cannot provide equivalent English pronunciation.

### Current blockers and safety checks

- The current app's `EnglishUsPronunciation.prepare()` rewrites English into
  Khmer-script approximations. It is only a temporary proof of concept and
  must not be treated as the final American-English path.
- The current repository's `khmer_tts_runtime.cpp` is still a diagnostic JNI
  stub: `nativeIsReady()` returns false and `nativeSynthesize()` returns null.
  Therefore no current APK can synthesize either language through this backend.
- The supplied APK's controller and native libraries are proprietary Google
  components. Do not copy or redistribute them into the new APK without
  confirmed redistribution rights. Continue documenting the interface and
  implement only a permitted/compatible integration route.
- Before enabling the voice switch, recover the exact controller initialization
  and buffered request/response protocol, then prove real audio output for both
  the supplied KHM R8 model and the US English model. Keep readiness false
  until both tests pass.

This finding confirms that the user's requirement of one underlying
synthesizer is technically distinct from requiring one identical acoustic
voice model for both languages. A single runtime can use language-specific
voice data while preserving the KHM R8 Khmer voice unchanged.
