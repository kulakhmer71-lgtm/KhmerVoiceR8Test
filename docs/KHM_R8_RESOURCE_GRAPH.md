# KHM R8 Resource Graph and Runtime Integration Plan

Date: 2026-12-13

## Evidence boundary

This map is derived from the supplied `khm.zip`, specifically its `hmm/pipeline`, `phoneme_hmm.params`, `compile_hmm_phoneme.cfg`, and `engine_hmm_22050_vocaine-embedded_mcep.cfg`. It records declared resource wiring; it is not an implementation of the proprietary runtime.

## Declared processing stream

The pipeline declares these stream stages in order:

1. `CopyStream`
2. `WordUnigramSegmenterStream`
3. `RewriteStream`
4. `TokenizeAndClassifyGrmStream`
5. `VerbalizeGrmStream`
6. `BasicPronounceStream`
7. `AddSpecificationStream`
8. `NewUtteranceToPatts2ConverterStream`
9. `Patts2UtteranceToEventStream`
10. `Patts1HybridSynthesizerStream`
11. `CopyStream` for controller events

The pipeline therefore is not simply a direct lookup of text in the `.voice` file. It declares linguistic normalization and pronunciation stages before the PATTS acoustic synthesizer.

## Resource-to-file mapping

| Resource / class | Package input or dependency | Role declared by configuration |
|---|---|---|
| `phonology` / `PhonologyResource` | `phonology.pb`, `phonology.cfg` | Khmer phone inventory and phonological definitions |
| `engine_config` / `EngineConfigResource` | `engine_config_km_kh.pb` | Engine settings |
| `add_specification` / `AddSpecificationResource` | `phoneme_hmm.params`, phonology | Parametric synthesis feature specification |
| `combined_lexicon` / `LexiconResource` | `compressed_lexicon_km_kh.blex` | Lexicon |
| `learned_fst_g2p_mapper` | `g2p_m3_syls0_stress0_km-KH.fst` | Grapheme-to-phone mapping |
| `rewrite_grm_fst` / `GrmManager` | `rewrite_android.far` | Rewrite grammar |
| `serialization_spec` / `SerializeSpec` | `km_verbalize_spec.pb` | Verbalization serialization spec |
| `tokenize_and_classify_grm_fst` / `GrmManager` | `tokenize_and_classify_android.far` | Tokenization/classification grammar |
| `treemap_config` / `TreeMapConfigResource` | `phonology.cfg`, `compile_hmm_phoneme.cfg`, `engine_hmm_22050_vocaine-embedded_mcep.cfg` | HMM label and runtime configuration |
| `hmm_voice` / `HmmVoiceResource` | `*.voice`, treemap config | Trained HMM voice model |
| `hybrid_synthesizer` / `Patts1HybridSynthesizerResource` | HMM voice and treemap config | Acoustic synthesis resource |
| `utf8_utils` / `Utf8UtilsResource` | phonology | UTF-8/language utilities |
| `verbalize_grm_fst` / `GrmManager` | `verbalize_android.far` | Verbalization grammar |

## Acoustic configuration directly observed

- Synthesis method: `embedded_hmm`
- Excitation: `vocaine_mcep_band_ap`
- Engine sample rate: 22,050 Hz
- HMM unit: phone
- HMM context size: 1 (previous/current/next phone context, i.e. triphone features)
- `hmm_voice` is consumed by `Patts1HybridSynthesizerResource`; the file is not itself an executable decoder.

## Implementation implications

The highest-value next technical work is to isolate the linguistic readers from the acoustic decoder:

1. Find lawful, compatible implementations/specifications for FAR, FST, and BLEX and validate them independently.
2. Establish deterministic Khmer test vectors for segmentation, rewrite, verbalization, and G2P from an authorized reference implementation. Do not invent expected pronunciations.
3. Only after phone sequences are verified, investigate the PATTS/FLINT HMM voice payload and Vocaine parameter generation.
4. Keep Android JNI readiness false until a complete implementation produces real, validated PCM.

## Current project status

The app currently imports and validates the R8 package and checks known file signatures. Its native layer intentionally returns not-ready and no synthesized bytes. A successful Android build or package import is not evidence of Khmer speech output.
