# KHM R8 vs public Google PATTS voice: binary comparison

Date: 2026-12-13

## Reference files

Khmer source archive: `khm.zip`, entry:
`km-kh-x-khm_8/hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice`

Public Android reference:
`IM-100K/tts/google/ko-kr-x-ism/hmm/greco_hmm_voice_ko_kr_ism_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice`

Reference repository and pinned revision:
https://github.com/kongwoojin/ef71_system_dump/tree/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100K/tts/google/ko-kr-x-ism/hmm

## Confirmed byte-level comparison

| Field | Khmer KHM R8 | Korean reference |
|---|---:|---:|
| Full voice file | 671,910 bytes | 2,201,154 bytes |
| Filename model suffix | `bin_8bit.voice` | `bin_8bit.voice` |
| Magic | `PHONETIC-ARTS3` | `PHONETIC-ARTS3` |
| Container tag | `<FLINT-HMM-VOICE>` | `<FLINT-HMM-VOICE>` |
| Compression field | 2 | 2 |
| Stored checksum text | 3197503977 | 512380492 |
| `<MODELS>` marker offset | 97,063 | 251,167 |
| Model payload length | 574,475 bytes | 1,949,615 bytes |
| `<WINDOW-COEFFS>` marker offset | 671,560 | 2,200,804 |
| `</FLINT-HMM-VOICE>` offset | 671,891 | 2,201,135 |
| First 7 model bytes | `0a 05 00 00 00 01 00` | `0a 05 00 00 00 01 00` |
| First bytes after common prefix | `13 05 13 05 13 05...` | `ea 13 ea 13 ea 13...` |
| Distinct byte values in model payload | 256 | 256 |
| Model payload Shannon entropy | 7.8893 bits/byte | 7.8321 bits/byte |

The KHM values were calculated from the original Library `khm.zip` voice entry. The Korean binary was read from the pinned public repository file through the GitHub contents API. Offsets are zero-based byte offsets in each full `.voice` file. Model payload length is the byte count between the end of `<MODELS>` and the start of `</MODELS>`.

## What is now established

1. Both actual voice filenames use the same `...mcep_swop_ap_msd_bin_8bit.voice` naming pattern. This is stronger evidence of a shared 8-bit model family than the filename observation from the previous research stage.
2. Both files use the same outer `PHONETIC-ARTS3` / `<FLINT-HMM-VOICE>` container markers and report compression value 2.
3. The first seven bytes of both `MODELS` payloads are identical.
4. Both payloads have high byte diversity and high entropy, consistent with packed/binary model data. Entropy alone cannot identify the codec or model records.
5. The next bytes diverge immediately after the common seven-byte prefix. The Korean and Khmer models are different data sets; the repeated two-byte values must not be interpreted as counts or fields until corroborated.

## What is not yet decoded

- The meaning and byte order of the seven-byte common prefix.
- The meaning of the following `13 05` (Khmer) and `ea 13` (Korean) sequences.
- The internal HMM state/tree/mixture record layout.
- Quantization scales, codebooks, and any per-stream MCEP/ME/LF0 packing.
- The exact checksum algorithm represented by the stored checksum text.
- The decoder and synthesis runtime.

The shared `bin_8bit` filename suffix and matching container structure do **not** by themselves prove that every internal field has the same layout or that one decoder can read both models without language/version-specific handling.

## Next investigation sequence

1. Obtain and inspect matching model compiler/runtime metadata for the Korean reference and compare it with KHM R8 metadata.
2. Search the binary for repeated record boundaries and candidate integer/float layouts, but treat them as hypotheses only.
3. Compare candidate boundaries against the known HMM feature declarations and stream definitions.
4. Validate any proposed field layout against at least two independent binary samples or a trusted decoder/runtime.
5. Only then implement a read-only decoder, followed by HMM parameter generation and Vocaine waveform synthesis.
6. Keep the Android service reporting unavailable until a real KHM R8 text-to-PCM-to-playback test succeeds.

## Safety against false positives

No synthesized audio was produced during this comparison. No unknown model bytes were modified. No HTS engine, substitute voice, or alternate vocoder was introduced. The original KHM R8 archive remains the source of truth.
