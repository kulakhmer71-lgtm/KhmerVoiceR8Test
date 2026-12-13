# Khmer R8 Phonology and Resource Audit

Date: 2026-12-13
Input: original user-provided `khm.zip` (read-only)
Voice: `km-kh-x-khm`, revision 8, locale `km-KH`

## Directly observed from the archive

### 1. Pipeline stream order

The `hmm/pipeline` file explicitly wires these streams in order:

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

The file wires the output of each stream to the next; this is not an inferred generic TTS architecture.

### 2. Khmer phonology inventory

The readable `phonology.cfg` declares language `km-KH`, language code `km`, and accent `KH`.

The declared phone inventory includes consonants:
`p t c k gl ph th ch kh b d m n nj ng r w l j h s z g f`

It includes vowel/related units:
`i ii I II u uu e ee ax axx E EE o oo O OO a aa A AA iax Iax uax ae aax ao oa ie ea Eax`

It also declares:
- Short and long vowel groups.
- Diphthong group.
- Voiced and unvoiced groups.
- Place and manner groupings.
- Stress values `0`, `1`, and `2`.
- Word/phone type groups, including a Khmer function item `គ្នា`.
- Khmer spelling and word-ID regular expressions.

These are model-side labels and definitions. They do not, by themselves, provide a complete Khmer grapheme-to-phone algorithm.

### 3. HMM feature context

The readable `phoneme_hmm.params` states:

- `unit_type: PHONE`
- `context_size: 1` (previous/current/next phone context, described in the file as triphones)
- `is_supra_segmental: false`

The feature definitions include phoneme features such as vowel, voicing, closed-syllable, schwa, place of articulation, position, length, height, and manner. Syllable stress and word type are also represented, alongside custom phone-position, phrasing, and sonorant-pollution features.

This defines feature inputs expected by the HMM resource. It does not expose the acoustic model's complete binary state/transition/parameter layout.

### 4. HMM runtime settings

The readable runtime configuration explicitly selects:

- `synthesis_method "embedded_hmm"`
- `hmms.excitation_type "vocaine_mcep_band_ap"`
- `engine_sample_rate 22050`
- `hmms.no_vocoder false`
- `hmms.num_rls_delay_frame 15`
- `hmms.postfilter_coef 0.8`
- `hmms.uv_threshold 0.5`
- Vocaine noise cutoff 7000 Hz
- Vocaine aperiodicity boost 4.0
- Vocaine modulation factor 0.6
- Vocaine unvoiced scale factor -6.0
- Vocaine phase dispersion 0.25
- Adaptive dynamic-range compression
- Low-shelf equalizer enabled

The configuration documents tunable runtime values but does not implement the algorithms.

### 5. Binary lexicon and G2P limits

The BLEX file starts with:
`PHONETIC_ARTS lexicon\nFormat 05\n`
and is 660,708 bytes in the supplied archive. The payload after the header is compressed/binary; printable byte strings are not a reliable way to recover entries or pronunciation records.

The G2P FST is 409,243 bytes and begins with the serialized type name:
`compact_low_order_1124_shrunk_array`
followed by an arc type string `standard`. The file also contains a temporary build path string. This is a specialized FST serialization; recognizing an OpenFst-family magic/header does not prove that a stock OpenFst build can load this custom type.

The protobuf resources are present, but no matching .proto schemas were found in the ZIP. Their raw bytes alone are insufficient to safely infer every field and semantic.

## What can be implemented safely now

- Add regression checks for archive identity, expected resource paths, file signatures, and text configuration invariants.
- Add a structured report of declared phones, stress values, context size, runtime sample rate, and synthesis method.
- Keep model data untouched and preserve archive hashes.
- Keep Android synthesis readiness disabled until a compatible complete backend is available.

## What is not justified yet

The archive does not provide enough documented information to implement a correct decoder by guessing:
- BLEX binary index/record parsing.
- The specialized compact G2P FST implementation.
- FAR grammar execution and its dependencies.
- The Phonetic Arts PATTS2-to-event conversion.
- FLINT embedded-HMM model parsing/inference.
- Vocaine MCEP/band-aperiodicity waveform generation.

No output waveform can be truthfully generated from these observations alone.

## Next technical milestone

Obtain an authorized compatible runtime, source code, or full format/API specifications. Then implement a narrow conformance test that loads the exact supplied package and synthesizes one short Khmer sentence at 22050 Hz. Only after waveform validation and listening tests should the Android service report the R8 voice as ready.
