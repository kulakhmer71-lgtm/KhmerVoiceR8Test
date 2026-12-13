# KHM R8 Runtime Research and Integration Plan

Research date: 2026-12-13

## Current verified project state

- The Android installer accepts the KHM R8 package and reports 18 installed files.
- The package identity is km-kh-x-khm, locale km-KH, revision 8.
- The app packages libkhmer_tts_runtime.so for arm64-v8a and armeabi-v7a.
- The current JNI implementation validates expected resource files and signatures and uses OpenFst to enumerate the three FAR archives.
- Speech synthesis is intentionally unavailable. nativeIsReady() returns false and nativeSynthesize() returns null. The current native library is a validation/bootstrap layer, not a KHM R8 synthesizer.

## Findings from public-source research

1. The KHM R8 package is model data, not a complete executable decoder. The known resource set includes a Phonetic Arts HMM voice, a custom compact G2P FST, a BLEX lexicon, grammar FAR archives, and pipeline/configuration resources. These formats need compatible runtime implementations.
2. Searches for the exact custom FST type name compact_low_order_1124_shrunk_array and the BLEX header PHONETIC_ARTS lexicon Format 05 did not identify a public decoder implementation. This is a search result, not proof that no implementation exists anywhere.
3. Google's Vocaine publication describes a vocoder design, but a research paper is not a production-ready Android library or a decoder for the KHM R8 binary voice format.
4. Public Android ports of Gradium Phonon demonstrate that an independent offline Android TTS engine can be integrated, but their documented model coverage is English or a limited set of other languages, not Khmer KHM R8. They are not compatible replacements for this voice.
5. The currently documented Google AI Edge TTS model list includes Kokoro, PocketTTS and Phonon with locale lists that do not include Khmer. It therefore does not provide a drop-in Khmer R8 runtime.

## Required components before real KHM R8 synthesis

- Text normalization and tokenization matching the R8 Android grammar resources.
- Rewrite and verbalization stages using the supplied FAR resources.
- A compatible implementation of the custom G2P FST and BLEX lexicon.
- The Phonetic Arts PATTS/HMM model loader and triphone inference engine.
- The embedded Vocaine MCEP mixed-excitation vocoder.
- JNI integration that returns validated mono PCM16 at the model's native 22,050 Hz sample rate.
- Device tests using known Khmer sentences, checking non-empty PCM, duration, clipping, silence, intelligibility and cancellation.

## Safe implementation path

1. Seek an authorized, redistributable source/runtime or SDK for the exact PATTS/Phonetic Arts and Vocaine formats used by this model. Obtain written permission before integrating or redistributing proprietary components.
2. If no such runtime can be licensed, evaluate whether the binary formats can be implemented independently from documented specifications and lawful test fixtures. Do not guess undocumented binary offsets or copy proprietary binaries from another APK.
3. Keep the current readiness gate fail-closed. Do not return ready=true merely because files exist or FAR archives parse.
4. Add each independently verified stage behind tests. Only enable synthesis after the complete pipeline produces real Khmer PCM on an Android device.
5. Keep 22,050 Hz as the model output rate. Any future 48 kHz export must use a real resampler; never relabel the sample rate.

## Non-goals / safeguards

- Do not replace KHM R8 with Kokoro, Phonon, eSpeak NG, or another language model and call it the original KHM R8 voice.
- Do not synthesize silence, tones, or fabricated PCM to pass a readiness check.
- Do not redistribute Google or third-party proprietary libraries without authorization.
- Keep the original 18 model files unchanged.

## Public references reviewed

- Google Research, Vocaine: the Vocoder and Applications in Speech Synthesis: https://research.google/pubs/vocaine-the-vocoder-and-applications-in-speech-synthesis/
- Gradium-based Android TTS example (documented English Phonon model): https://github.com/enoky/AndroidTTS
- Google AI Edge Text-to-Speech model and locale documentation: https://developers.google.com/edge/mediapipe/solutions/audio/text_to_speech

## Current conclusion

The package import milestone is complete. The next blocking dependency is a compatible and legally usable KHM R8 synthesis runtime. The repository currently contains no such decoder/vocoder, and no code-only change to the installer can make the voice speak. The project should proceed by securing the runtime implementation or its documented specifications, then integrating and testing it stage by stage.
## Additional legacy-engine compatibility audit (2026-12-11)

Prior APK inspection reports in the project Library add an important lead:

- MultiVoice 0.371 has a separate Google Legacy engine route that uses Android's public TextToSpeech API and queries installed Google voice names. The exact local voice identifier previously observed in public voice catalogs is km-kh-x-khm-local. Whether the user's installed Google TTS engine exposes it remains untested.
- A recovered Google Legacy helper APK is a companion ContentProvider module signed with the same certificate as MultiVoice 0.371. It contains only a 32-bit ARM native library. The MultiVoice APK contains a 64-bit Google speech JNI library with matching JNI entry-point names, but matching exports alone do not establish compatibility with the older R8 HMM pipeline.
- The helper's signature-protected IPC means rebuilding or repackaging it under a different key is not a valid drop-in replacement. A source-level integration, authorized ARM64 helper from its developer, or permission to use the required runtime is needed.
- A separate Google TTS 3.15.16 APK inspection found Khmer voice metadata and a remote model template, but no embedded Khmer model files. This does not prove that this engine can load the original revision-8 archive.

## Updated next-step priority

1. Use the app's existing Google TTS bridge as a diagnostic only: enumerate the installed offline km-KH voices, prefer km-kh-x-khm-local when present, and report the selected voice plus actual utterance completion/error. This is not presented as native KHM R8 synthesis.
2. If the installed Google TTS exposes a local Khmer voice, test it separately as an available system-engine path while preserving the original KHM R8 model unchanged.
3. In parallel, request from the MultiVoice/Google Legacy developer either the source code, an authorized arm64-v8a legacy helper, or written integration guidance and redistribution permission. Do not copy a proprietary native library into this project merely because its JNI symbols appear compatible.
4. Only after the correct runtime has been authorized and proven compatible should it replace the current fail-closed JNI foundation.

## Diagnostic bridge change

The app's Google TTS test bridge now reports Khmer voices found through Android's public TextToSpeech API, chooses an offline km-KH voice (preferring km-kh-x-khm-local / km-kh-x-khm), and reports utterance start, completion, or error. This makes the separate Google-engine test more informative. It does not change the KHM R8 readiness gate or claim that KHM R8 can synthesize.
