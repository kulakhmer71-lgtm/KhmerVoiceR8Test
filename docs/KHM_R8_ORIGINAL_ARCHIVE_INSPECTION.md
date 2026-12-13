# KHM R8 Archive Inspection — Findings from Original khm.zip

Date: 2026-12-13
Scope: read-only inspection of the user's uploaded original `khm.zip`.

## Archive integrity and identity

- ZIP size: 3,877,550 bytes.
- SHA-256: `e9413769bfc9674e8c0d13b013df13b9e192d7d40195d4bbc84254b550ed163f`.
- ZIP integrity test: passed.
- Entries: 20 total (18 files and 2 directories).
- Root directory: `km-kh-x-khm_8/`.
- Metadata identifies voice `km-kh-x-khm`, locale `km-KH`, revision 8, speaker `khm`.

## Directly observed acoustic voice header

The acoustic file is:

`hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice`

- Size: 671,910 bytes.
- Header begins with `PHONETIC-ARTS3`.
- The readable header contains `<FLINT-HMM-VOICE>`.
- Compression marker: `2`.
- Voice type: `5`.
- Sample rate: `22050`.
- Frame period: `109`.
- Frequency warping: `0.460`.
- MGC gamma stage: `0`.

This confirms the asset is a Phonetic Arts FLINT HMM voice container. It is not a generic PCM/audio file and cannot be played as speech by itself.

## Directly observed runtime resource graph

The `hmm/project_hq` manifest names these runtime components and resources:

- `hmm_voice` uses `HmmVoiceResource` and the acoustic `.voice` file.
- `hybrid_synthesizer` uses `Patts1HybridSynthesizerResource`, references the HMM voice and tree-map configuration, and sets `use_linguistic_builder: false`.
- `learned_fst_g2p_mapper` uses `LearnedFstG2pMapper` with the custom G2P FST.
- `combined_lexicon` uses the compressed lexicon resource.
- Text processing includes rewrite, tokenize/classify, verbalize, serialization, word segmentation, and phonology resources.
- The project declares the pipeline `flatstart_greco_hmm_phone_km_kh_khm_22050_android.pipeline`.
- The synthesis configuration names `vocaine_mcep_band_ap` as the excitation type and configures Vocaine parameters.

The project description identifies an Android HMM voice, speaker `khm`, 22,050 Hz, female, and normal quality.

## Other format observations

- The three grammar archives begin with the OpenFst FAR magic bytes and contain embedded FST data.
- The G2P file begins with an OpenFst-style FST magic followed by the serialized type string `compact_low_order_1124_shrunk_array`. This is a specialized compact FST type; standard OpenFst readers may not support it unless that type implementation is available.
- The BLEX file begins with `PHONETIC_ARTS lexicon\nFormat 05\n`. The header alone does not specify the remaining binary record/index layout.
- The package includes both text configuration files and protobuf binary resources.

## Engineering conclusion

The strongest blocker is now specifically identified: the project manifest points to `Patts1HybridSynthesizerResource` and the voice file is explicitly a `FLINT-HMM-VOICE`. The synthesis configuration also specifies Vocaine excitation. Therefore, adding a generic HMM decoder or simply parsing the archive is not enough to reproduce the original R8 synthesis path.

The archive does not contain the implementation of those runtime components. The present evidence does not establish the complete binary layout or inference semantics needed to independently implement a compatible decoder and vocoder. Do not guess those details, fabricate PCM, or claim the voice works.

## Safe next actions

1. Preserve all original package files byte-for-byte.
2. Continue read-only inspection of FAR embedded FST metadata and documented protobuf/config fields.
3. Identify whether a redistributable, compatible FLINT/PATTS and Vocaine runtime or complete public format specification can be obtained with authorization.
4. If no compatible runtime/specification is available, report the blocker clearly rather than claiming an R8-compatible replacement.
5. Keep Android TTS readiness fail-closed until real R8-derived PCM is generated and tested on devices.
