# Khmer Voice R8: implementation roadmap and verified model contract

Status: engineering investigation. The Android service and JNI boundary exist, but the synthesizer is NOT implemented and must remain unavailable until real PCM is produced and verified.

## 1. Fixed target

- Voice ID: `km-kh-x-khm`
- Locale: `km-KH`
- Revision: 8
- Speaker: `khm`
- Sample rate: 22,050 Hz
- Output contract: mono signed PCM16 at 22,050 Hz, then WAV export in the app.
- Runtime goal: offline Android; no Google TTS service fallback and no fabricated/silent PCM.

## 2. What the original archive actually contains

The archive is a model/resource package, not a self-contained executable engine. It contains 18 required resources currently checked by `tools/inspect_khm_r8.py`, including:

- Phonology data/configuration and engine configuration.
- `phoneme_hmm.params`: phone units, triphone context (`context_size: 1`), phonological/syllabic features.
- `g2p_m3_syls0_stress0_km-KH.fst`: custom compact low-order OpenFst serialization.
- `compressed_lexicon_km_kh.blex`: Phonetic Arts BLEX Format 05.
- Three OpenFst FAR grammar archives: rewrite, tokenize/classify, verbalize.
- A `PHONETIC-ARTS3` / `FLINT-HMM-VOICE` acoustic model.
- `pipeline`: a text configuration describing the linguistic and acoustic stages.

The .voice header declares compression value 2, checksum 3197503977, voice type 5, sample rate 22050, frame period 109, frequency warping 0.460, and MGC gamma stage 0. Its binary payload is not yet decoded. These header values are not enough to implement a compatible decoder; the full serialization, compression, checksum coverage, parameter trees and state layout must be reverse-engineered or handled by a legally usable compatible runtime.

## 3. Verified pipeline order

The configured stream order is:

1. CopyStream (input)
2. WordUnigramSegmenterStream
3. RewriteStream
4. TokenizeAndClassifyGrmStream
5. VerbalizeGrmStream
6. BasicPronounceStream
7. AddSpecificationStream
8. NewUtteranceToPatts2ConverterStream
9. Patts2UtteranceToEventStream
10. Patts1HybridSynthesizerStream
11. CopyStream (controller events)

The resource graph binds phonology, BLEX lexicon, learned G2P FST, grammar FAR archives, tree-map configs, HMM voice and a PATTS1 hybrid synthesizer. This confirms that implementing only a generic HMM decoder or only a Vocaine waveform generator would not be sufficient.

## 4. Required implementation work

### Phase A — reproducible model inspection
- Keep the ZIP immutable and record SHA-256.
- Extend the inspector with exact pipeline/resource inventory and .voice header extraction.
- Add tests for malformed ZIPs, missing resources, incorrect identity, invalid headers and truncated binary payload.
- Do not interpret unknown binary bytes as fields without evidence from multiple samples or a documented format.

### Phase B — establish a compatible decoder path
- Determine whether a redistributable Phonetic Arts/FLINT/PATTS runtime and its complete source/API are available under a license compatible with this app.
- If not, document the binary format and implement independent readers only after field boundaries, compression and checksums are verified.
- Do not substitute HTS Engine for this .voice file without a demonstrated format conversion or decoder compatibility test.
- Do not link proprietary libraries extracted from another APK or bypass signature/licensing restrictions.

### Phase C — linguistic front end
- Implement UTF-8 Khmer normalization and segmentation.
- Implement BLEX Format 05 lookup and the custom G2P FST reader.
- Execute rewrite, tokenization/classification and verbalization grammar stages.
- Convert pronunciations to the exact feature labels and triphone contexts required by `phoneme_hmm.params`.

### Phase D — acoustic synthesis
- Decode the FLINT HMM acoustic model and its state/stream distributions.
- Implement duration/state selection and parameter generation.
- Implement the configured MCEP + band aperiodicity Vocaine excitation/vocoder path, including the configured 22.05 kHz output behavior.
- Validate deterministic, finite, non-clipped PCM and cancellation.

### Phase E — Android integration
- Keep the current `TextToSpeechService` callback contract.
- Return LANG_COUNTRY_AVAILABLE only after the real backend passes readiness checks.
- Stream PCM16 mono in aligned chunks; implement stop/cancellation.
- Add WAV export and UI playback only after the native engine produces valid audio.

### Phase F — acceptance and release
- Unit tests for every parser and conversion stage.
- Golden tests for Khmer text -> normalized tokens -> phones/features -> acoustic frames.
- Audio tests for non-empty duration, sample rate, amplitude, clipping, silence ratio and listening review by a Khmer speaker.
- Build arm64-v8a and armeabi-v7a debug/release APKs through GitHub Actions.
- Release only when an installed device can read multiple Khmer sentences offline and export playable WAV files.

## 5. Current repository truth

The current JNI implementation validates resources and inspects FAR archives, but `nativeIsReady()` deliberately returns false and `nativeSynthesize()` returns null. This is correct fail-closed behavior. A successful Gradle build proves packaging only; it does not prove speech synthesis.

## 6. Immediate next engineering milestone

The next milestone is a tested, read-only parser/report for the acoustic voice container and a complete dependency inventory of the pipeline. No claim of speech generation should be made until an actual decoder and vocoder are integrated and audio output is tested.
