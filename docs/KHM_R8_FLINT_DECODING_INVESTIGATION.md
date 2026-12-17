# KHM R8 FLINT-HMM decoding investigation

## Evidence established

The original voice resource is a Phonetic Arts FLINT-HMM container. Its readable
header declares Compression=2, checksum=3197503977, voice type 5, 22050 Hz,
frame period 109, frequency warping 0.460, and MGC gamma stage 0. The verified
container reader extracts a 574,474-byte MODELS payload and preserves it
byte-for-byte. The bytes before MODELS have a 6-byte prefix: little-endian u32
96717 followed by little-endian u16 208. The 208-byte bounded table, printable
label blob, and remaining numeric tail are separated by the read-only
pre-MODELS inspector; their semantic meanings are not yet established.

## Architectural conclusion

The package config selects `embedded_hmm`, MCEP acoustic parameters, and
`vocaine_mcep_band_ap`. The pipeline uses Phonetic-Arts-specific resources:
`HmmVoiceResource`, `TreeMapConfigResource`, `LearnedFstG2pMapper`,
`Patts1HybridSynthesizerResource`, and `Patts1HybridSynthesizerStream`.
This is not a generic HTS voice file. HTS provides useful HMM-TTS reference
algorithms, but its model loader cannot be assumed to parse this container.

The Vocaine publication describes an AM-FM vocoder, pitch-synchronous synthesis,
and streamed acoustic-parameter input. It does not specify the proprietary
Phonetic Arts FLINT compression, model record schema, tree-map serialization,
or KHM R8's embedded-HMM representation.

## New investigation tool

`tools/probe_flint_model_encodings.py` checks the known sections for standard
zlib, raw-deflate at verified section starts, gzip, bzip2, and xz streams.
It also tests CRC32 and Adler32 against the declared checksum over the complete
file and individually verified sections. Decompression is output-size bounded.
A positive result identifies only a standard stream at a specific offset; a
negative result does not imply corruption and does not identify the vendor
codec. The tool never modifies the original asset.

## Remaining unknowns — do not guess

1. Whether Compression=2 is a Phonetic Arts-specific packing method or a
   container-level mode with an undocumented record schema.
2. Whether the checksum covers the complete file, the model payload, or
   another byte range, and which checksum algorithm is used.
3. The model's state/mixture topology, context-dependent tree references,
   stream dimensions, quantization codebooks, and parameter ordering.
4. The exact MCEP + band-aperiodicity parameter layout expected by Vocaine.
5. The matching runtime implementation and its legal redistribution terms.

## Correct next step

Run the bounded codec/checksum probe against the untouched original voice in
GitHub Actions and retain its JSON report as a build artifact. If it identifies
a standard codec, add a separate decoder with byte-exact fixtures. If it does
not, obtain the matching Phonetic Arts runtime or a documented format/spec and
test vectors. Do not route these bytes through HTS or another recognizer, and
do not enable native readiness until the original model produces verified
22,050 Hz PCM that a Khmer listener confirms.


## CI integration

The ARM64-only GitHub Actions workflow runs the bounded codec/checksum probe and its unit tests against the original archived KHM R8 voice before the APK build. The JSON report is retained in the workflow artifact for review.
