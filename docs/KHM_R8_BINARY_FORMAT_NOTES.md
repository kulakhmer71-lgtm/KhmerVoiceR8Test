# KHM R8 Binary Format Notes and Next Engineering Gates

Date: 2026-12-13

## Scope and evidence

These observations were made by reading the supplied `khm.zip` directly. They describe visible headers and text configuration. They are not a decoder specification and do not establish that the binary model can yet be synthesized.

## Voice model header

The file
`hmm/greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice`
is 671,910 bytes and begins with the ASCII signature:

```text
PHONETIC-ARTS3
<FLINT-HMM-VOICE>
<COMPRESSION>
2
</COMPRESSION>
<CHECKSUM>
3197503977
</CHECKSUM>
<DSP>
<VOICE-TYPE>
5
</VOICE-TYPE>
<SAMPLE-RATE>
22050
</SAMPLE-RATE>
<FRAME-PERIOD>
109
</FRAME-PERIOD>
<FREQ-WARPING>
0.460
</FREQ-WARPING>
<MGC-GAMMA-STAGE>
0
</MGC-GAMMA-STAGE>
</DSP>
```

After this readable header, the file transitions into binary data. The header identifies a Phonetic Arts FLINT HMM voice and exposes compression, checksum, DSP voice type, sample rate, frame period, frequency warping, and MGC gamma stage. It does not document the complete binary record layout, codebooks, state topology, or parameter decoding rules. Do not parse the remaining bytes using guessed offsets.

## Other directly observed package formats

- `*.far` files begin with bytes `5c f3 b2 7e` and include serialized FST-related structures. The magic alone is not a complete FAR reader specification.
- `*.fst` begins with bytes `d6 fd b2 7e`; its header text includes `compact_low_order_1124_shrunk_array`. A compatible FST reader and symbol-table handling are still required.
- `compressed_lexicon_km_kh.blex` begins with `PHONETIC_ARTS lexicon\nFormat 05\n`. The compressed entry encoding is not decoded by the current Android code.
- `phoneme_hmm.params` declares `unit_type: PHONE`, `context_size: 1` (triphones), and feature definitions for phonological context. It is an input/configuration description, not the trained acoustic model itself.
- `phonology.cfg` declares language `km-KH`, language code `km`, Khmer-specific phonotactic rules, and the phone inventory used by the voice.
- `engine_hmm_22050_vocaine-embedded_mcep.cfg` selects `synthesis_method "embedded_hmm"`, `excitation_type "vocaine_mcep_band_ap"`, and engine sample rate 22050 Hz.

## Engineering interpretation

The voice file is not a self-contained executable. A compatible implementation must correctly interpret at least:

1. The Phonetic Arts FLINT-HMM voice header and compressed binary model payload.
2. The HMM state/phone topology, parameter streams, duration and acoustic output.
3. The feature/context mapping described by `phoneme_hmm.params` and the compilation configuration.
4. The linguistic front end: Khmer normalization, segmentation, FAR grammar execution, lexicon, and G2P FST.
5. The Vocaine MCEP/band-aperiodicity waveform synthesis path and streaming behavior.

The Vocaine research paper describes a general AM-FM vocoder model. It is useful background, but it is not the production Phonetic Arts source code, not the KHM R8 binary format specification, and not proof that a generic vocoder can decode this voice. See https://research.google/pubs/vocaine-the-vocoder-and-applications-in-speech-synthesis/ .

## Next engineering gates (in order)

### Gate A — format reconnaissance
- Preserve the original ZIP and its SHA-256 manifest unchanged.
- Build read-only inspection tools that report signatures, textual header fields, file lengths, and checksums.
- Identify exact record boundaries and compression behavior from documented sources or independently validated test vectors.
- Never write back to or normalize the original voice assets.

### Gate B — linguistic front end
- Investigate FAR, FST, and BLEX readers independently.
- Add unit tests for Khmer input, tokenization, rewrite, verbalization, G2P, and phone sequence output.
- Use expected outputs from a lawful reference implementation or test vectors; do not invent expected pronunciations.

### Gate C — acoustic backend
- Obtain a legally usable compatible FLINT/PATTS implementation and Vocaine implementation/specification, or complete a clean-room implementation from sufficient documented format details.
- Verify model loading and parameter decoding before attempting waveform generation.
- Keep JNI readiness false until the complete backend is present.

### Gate D — real device validation
- Synthesize a fixed Khmer test corpus on Android.
- Validate PCM format, duration, clipping, non-silence, and intelligibility with a Khmer listener.
- Only then report `km-KH` as available and enable export/playback.

## Current app behavior

The current JNI layer validates required files and known signatures only. `nativeIsReady()` intentionally returns false and `nativeSynthesize()` returns null. This is the correct safe behavior until Gates B–D are completed. A successful Gradle build or ZIP import must not be described as successful speech synthesis.
