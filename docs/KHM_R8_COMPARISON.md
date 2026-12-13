# KHM R8 comparison notes (2026-12-13)

## Scope

This note compares the original Khmer `km-kh-x-khm_8` package with a publicly visible Google Android PATTS/HMM package from the Korean `ko-kr-x-ism` system dump. The Korean package is used only as a structural reference. It is not a replacement voice and its phonology/G2P data must not be copied into Khmer Voice R8.

## Confirmed comparison

| Property | Khmer KHM R8 | Public Korean reference | Assessment |
|---|---|---|---|
| Engine family | FLINT-HMM / Phonetic Arts | Embedded HMM / Phonetic Arts | Same broad engine family |
| Runtime synthesis method | `embedded_hmm` | `embedded_hmm` | Match |
| Excitation | `vocaine_mcep_band_ap` | `vocaine_mcep_band_ap` | Match |
| Sample rate | 22050 Hz | 22050 Hz | Match |
| Vocaine noise cutoff | 7000 Hz | 7000 Hz | Match |
| Aperiodicity boost | 4.0 | 4.0 | Match |
| Modulation factor | 0.6 | 0.6 | Match |
| Unvoiced scale | -6.0 | -6.0 | Match |
| Phase dispersion | 0.25 | 0.25 | Match |
| HMM units | PHONE | PHONE | Match |
| Context size | 1 (triphone) | 1 (triphone) | Match |
| Supra-segmental | false | false | Match |
| Acoustic voice size | 671,910 bytes | 2,201,154 bytes | Different model payloads; size alone does not reveal encoding |

The public reference files inspected were:
- `engine_hmm_22050_vocaine-embedded_mcep.cfg`
- `phoneme_hmm.params`
- `phonology.cfg`
- `compile_hmm_phoneme.cfg`
- `greco_hmm_voice_ko_kr_ism_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice` (directory listing confirms filename and size; binary contents were not decoded).

Reference repository path:
`https://github.com/kongwoojin/ef71_system_dump/tree/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100K/tts/google/ko-kr-x-ism/hmm`

## What this comparison proves

1. KHM R8's runtime configuration is consistent with the same embedded HMM + Vocaine family documented in the public Android reference.
2. The triphone context declaration is independently corroborated by a public `phoneme_hmm.params` file.
3. The public reference exposes useful companion artifacts: compile-time phoneme configuration, phoneme HMM feature declarations, phonology definitions, G2P FST, BLEX lexicon, runtime config, and a binary `.voice` model.
4. The Korean `phonology.cfg`, G2P, and lexicon are language-specific and are not valid Khmer resources.

## What this comparison does NOT prove

- It does not prove that the Khmer and Korean binary `.voice` payloads use identical record layouts, quantization, codebooks, endianness, or HMM tree encoding.
- The `8bit` suffix in the Korean filename is not evidence that KHM R8 uses the same 8-bit encoding.
- The Korean binary model has not been downloaded or decoded in this workflow; its directory entry only exposes its name and byte size.
- This does not provide the proprietary PATTS runtime or a working Vocaine implementation.

## Next engineering steps

1. Obtain a byte-readable copy of the public Korean reference model and inspect its outer header and section boundaries.
2. Compare the Korean model's outer container against KHM R8 before examining any internal numeric fields.
3. Locate matching versioned compile/runtime configuration and model metadata for the same Korean voice.
4. Only implement a decoder when a field layout is corroborated by the binary plus independent metadata or multiple model samples.
5. Keep Khmer language processing separate: use only KHM R8's own G2P, BLEX, phonology and pipeline data.
6. Keep the Android backend fail-closed until the original KHM R8 acoustic model can be decoded and converted to PCM. Do not report TTS readiness or export a purported speech WAV before a real end-to-end synthesis test.

## Build status

GitHub Actions run 160 completed successfully on branch `work/khm-r8-native-engine`. This validates the inspector tests, Android lint/unit tests, debug APK build, native ABI packaging, and artifact upload. It is a successful development/validation build, not a functioning Khmer speech synthesizer.
