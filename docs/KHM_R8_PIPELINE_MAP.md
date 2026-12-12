# KHM R8 Pipeline Map (extracted from the supplied package)

This document records the actual pipeline declarations in `km-kh-x-khm_8/hmm/pipeline`. It is a source-derived map, not a claim that the implementation classes are available in this repository.

## Stream graph

```text
input (CopyStream)
  -> word_unigram_segmenter (WordUnigramSegmenterStream)
  -> rewrite_simple (RewriteStream)
  -> tokenize_and_classify_kestrel (TokenizeAndClassifyGrmStream)
  -> verbalize_kestrel (VerbalizeGrmStream)
  -> basic_pronounce (BasicPronounceStream)
  -> add_specification (AddSpecificationStream)
  -> new_utterance_to_patts2_converter (NewUtteranceToPatts2ConverterStream)
  -> patts2_utterance_to_pronounce_event (Patts2UtteranceToEventStream)
  -> hmm (Patts1HybridSynthesizerStream)
  -> controller_events (CopyStream)
```

## Resource graph and files

| Resource class | Package resource |
|---|---|
| EngineConfig | `engine_config_km_kh.pb` |
| Phonology | `phonology.pb` |
| AddSpecificationResource | `phoneme_hmm.params` |
| LexiconResource | `compressed_lexicon_km_kh.blex` |
| LearnedFstG2pMapper | `g2p_m3_syls0_stress0_km-KH.fst` |
| GrmManager / Rewrite | `rewrite_android.far` |
| GrmManager / Tokenize and classify | `tokenize_and_classify_android.far` |
| GrmManager / Verbalize | `verbalize_android.far` |
| TreeMapConfigResource | `phonology.cfg`, `compile_hmm_phoneme.cfg`, `engine_hmm_22050_vocaine-embedded_mcep.cfg` |
| HmmVoiceResource | `greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice` |
| Patts1HybridSynthesizerResource | references TreeMapConfigResource and HmmVoiceResource |

## Directly observed voice settings

- Language: `km`
- Region: `kh`
- Speaker: `khm`
- Gender metadata: `female`
- Engine sample rate: `22050` Hz
- Excitation type in engine config: `vocaine_mcep_band_ap`
- Vocaine noise cutoff: `7000.0` Hz
- Vocaine aperiodicity boost: `4.0`
- Vocaine modulation factor: `0.6`
- Vocaine unvoiced scale factor: `-6.0`
- Vocaine phase dispersion: `0.25`

## Implementation implications

A working engine must implement the declared stream classes and resource loaders, not just parse the pipeline text. At minimum the following interfaces must interoperate:

1. Text normalization and segmentation, using the lexicon and engine configuration.
2. Grammar/FAR loading and execution for rewrite, tokenize/classify, and verbalize.
3. Phonology, lexicon, and learned-FST G2P to produce phone sequences.
4. Specification/feature generation compatible with `phoneme_hmm.params` and `compile_hmm_phoneme.cfg`.
5. Tree-map/config and binary HMM voice loading.
6. PATTS hybrid synthesis and the Vocaine MCEP/band-aperiodicity waveform generator.

The current repository does not contain implementations for these Google/Phonetic-Arts classes. The presence of resource files is not sufficient to execute them.

## Compatibility research result

A GitHub code search for the exact class name `Patts1HybridSynthesizerStream` found Android firmware/system dumps containing other Google voice pipeline declarations (including Korean and Japanese). It did not surface a redistributable implementation of the class. Searching for `Vocaine vocoder source code` likewise did not identify an implementation that establishes compatibility with this package.

Google's public Vocaine paper describes the general vocoder approach, but a paper is not a substitute for the exact binary model reader, acoustic parameter layout, and synthesis implementation required by this voice.

## Next decision gate

Do not wire in HTS Engine, WORLD, Phonon, Kokoro, or another unrelated voice engine and label it KHM R8. First obtain a compatible, redistributable implementation/specification or complete a clean-room implementation with sufficient format documentation and test vectors. Keep the app's readiness check false until it generates and validates real PCM from Khmer input.
