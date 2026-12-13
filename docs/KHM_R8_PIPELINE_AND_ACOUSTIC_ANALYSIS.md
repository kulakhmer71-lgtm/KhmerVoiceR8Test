# Khmer R8 Pipeline and Acoustic Analysis

Date: 2026-12-13
Source archive: user-provided `khm.zip`
Voice ID: `km-kh-x-khm`
Locale: `km-KH`
Revision: 8

## Scope and integrity

This is a read-only analysis of the original archive. The voice payload has not been modified, repacked, or converted. The archive passed Python ZIP integrity validation (`testzip() == None`) and contains 20 ZIP entries (18 files and 2 directories). The archive SHA-256 observed in the inspection session was:

`e9413769bfc9674e8c0d13b013df13b9e192d7d40195d4bbc84254b550ed163f`

The acoustic voice file is 671,910 bytes and begins with the Phonetic Arts markers `PHONETIC-ARTS3` and `<FLINT-HMM-VOICE>`. Its header identifies compression 2, voice type 5, sample rate 22050 Hz, frame period 109, and frequency warping 0.460. It is a model resource, not a WAV/PCM recording.

## Confirmed pipeline from hmm/pipeline

The configured processing order is:

1. `CopyStream` input
2. `WordUnigramSegmenterStream`
3. `RewriteStream`
4. `TokenizeAndClassifyGrmStream`
5. `VerbalizeGrmStream`
6. `BasicPronounceStream`
7. `AddSpecificationStream`
8. `NewUtteranceToPatts2ConverterStream`
9. `Patts2UtteranceToEventStream`
10. `Patts1HybridSynthesizerStream`
11. `CopyStream` controller events

This confirms that the voice ZIP is not a self-contained phoneme-to-waveform engine. It expects the matching linguistic pipeline, pronunciation resources, PATTS utterance/event conversion, HMM synthesis implementation, and vocoder.

## Confirmed resource graph

The pipeline references these resources:

- EngineConfig from `engine_config_km_kh.pb`
- Phonology from `phonology.pb`, with readable companion definitions in `phonology.cfg`
- AddSpecificationResource from `phoneme_hmm.params`
- LexiconResource from `compressed_lexicon_km_kh.blex`
- LearnedFstG2pMapper from `g2p_m3_syls0_stress0_km-KH.fst`
- Rewrite grammar manager and Rewrite algorithm from `rewrite_android.far`
- Tokenize/classify grammar manager and algorithm from `tokenize_and_classify_android.far`
- Verbalize grammar manager and algorithm from `verbalize_android.far`, plus `km_verbalize_spec.pb`
- TreeMapConfigResource from `phonology.cfg`, `compile_hmm_phoneme.cfg`, and `engine_hmm_22050_vocaine-embedded_mcep.cfg`
- HmmVoiceResource from the FLINT-HMM voice payload
- Patts1HybridSynthesizerResource joining the tree-map and HMM voice

The pipeline explicitly sets `use_linguistic_builder: false` on the hybrid synthesizer resource; the required linguistic stages are separate upstream streams.

## Acoustic configuration observations

The runtime configuration declares:

- `synthesis_method "embedded_hmm"`
- `hmms.excitation_type "vocaine_mcep_band_ap"`
- engine sample rate 22050 Hz
- `hmms.no_vocoder false`
- Vocaine noise cutoff 7000 Hz
- Vocaine aperiodicity boost 4.0
- Vocaine modulation factor 0.6
- Vocaine unvoiced scale factor -6.0
- Vocaine phase dispersion 0.25
- adaptive dynamic-range compression
- low-shelf equalizer enabled

The compile configuration says `unit_type "phone"` and `hmm_quinphone_context false`. The embedded phoneme HMM feature definition uses `unit_type: PHONE` and `context_size: 1` (triphone context), with phonological, syllable, word, and custom feature families.

These values are useful compatibility requirements, but they are not a decoder implementation.

## Architecture implication

A compatible implementation must reproduce the complete data path, not just load the ZIP:

Khmer UTF-8 text
→ segmentation / rewrite / tokenization / verbalization
→ pronunciation using the BLEX lexicon and specialized G2P FST
→ phonological feature/specification generation
→ PATTS2 utterance/event representation
→ triphone HMM state/duration and acoustic-parameter generation
→ Vocaine MCEP + band-aperiodicity waveform synthesis
→ 22050 Hz PCM output.

The exact binary schemas for the specialized G2P FST and BLEX lexicon remain unresolved. The grammar FARs also require compatible FST types, symbol tables, and grammar runtime behavior. Standard OpenFst support for generic FST/FAR containers does not by itself establish support for the voice's specialized serialized FST type.

## Engineering gates before enabling synthesis

1. **Format gate:** identify documented, lawful readers for BLEX, the specialized G2P FST, FAR grammar resources, protobuf messages, and FLINT-HMM voice payload.
2. **Linguistic gate:** produce reproducible Khmer normalization, tokenization, verbalization, and phone sequences that match the package's own phonology and lexicon.
3. **Acoustic gate:** parse the HMM model and generate valid frame-level duration, MCEP, F0, and band-aperiodicity tracks.
4. **Vocoder gate:** implement or obtain an authorized compatible Vocaine implementation for the declared excitation type.
5. **Audio gate:** generate a valid 22050 Hz mono PCM/WAV sample, validate duration/clipping/non-silence, and listen to it before declaring the engine operational.

Until all gates pass, Android native readiness must remain false and synthesis must fail closed. Do not emit silence, tones, or Google system TTS output under the label of the R8 voice.

## Next implementation decision

Do not write a speculative decoder against guessed binary layouts. First seek an authorized runtime, source release, or sufficiently complete format specification for the Phonetic Arts FLINT/PATTS HMM and Vocaine components. In parallel, build non-invasive archive conformance tests and a resource dependency inventory. Any optional non-R8 voice engine must remain separate and requires explicit user approval; this project currently targets the original Khmer R8 voice only.
