# Khmer KHM R8 Native Engine — implementation boundary

This branch is the single R8-only native-engine work line. It does not use HTS
Engine, a substitute voice, or an external speech service.

## Fixed model contract

- Voice: `km-kh-x-khm`
- Locale: `km-KH`
- Revision: 8
- Acoustic model: original Phonetic Arts `.voice` resource
- Front end: original KHM R8 pipeline, G2P FST, BLEX lexicon, FAR grammars
- Acoustic output target: mono PCM16 at 22,050 Hz

The original ZIP and all extracted model resources are immutable inputs.

## Native engine stages

1. **Package loader** — validate the expected R8 identity and locate each
   resource without rewriting it.
2. **Text normalization** — execute the R8 rewrite, tokenize/classify and
   verbalize grammars in their configured order.
3. **Khmer pronunciation** — use the R8 G2P FST and BLEX lexicon to obtain
   the model's phone sequence.
4. **Acoustic inference** — load the exact R8 HMM model, resolve its
   triphone/context and duration/state parameters, and generate the
   model-specific acoustic parameter stream.
5. **Waveform generation** — implement the configured Vocaine MCEP/band-AP
   excitation path and produce PCM16 at 22,050 Hz.
6. **Android adapter** — expose only verified PCM through the existing JNI
   and Android TextToSpeech service interfaces.

## Current implementation status

- Package import and R8 metadata/resource validation exist.
- The JNI foundation exists and deliberately fails closed.
- The FAR preflight magic was corrected to the OpenFst FAR magic value.
- The actual R8 grammar readers, custom G2P reader, BLEX reader, acoustic
  model decoder, and Vocaine waveform generator are **not yet implemented**.
- `nativeSynthesize()` must continue returning no audio until the real
  pipeline is implemented and verified. Do not mark the engine ready based
  only on file presence, signatures, or successful archive inspection.

## Required acceptance test

Use the agreed Khmer sentence:

> សួស្តី! ខ្ញុំជាសំឡេងខ្មែរ។ ខ្ញុំអាចអានអត្ថបទជាភាសាខ្មែរ និងបង្កើតសំឡេងសម្រាប់អ្នកស្តាប់បាន។

A release candidate passes only when the original R8 resources generate
non-empty, valid 22,050 Hz mono PCM; the output can be heard offline on
ARM64 and ARM32 Android; and a fluent Khmer listener confirms intelligible
pronunciation. Also test the resulting WAV export.

## Engineering rule

Do not substitute HTS, another language model, Google system TTS, or
synthetic placeholder audio for the R8 model. Do not infer proprietary binary
layouts from a header alone. Implement each parser only against verified
format evidence and add fixtures/tests before connecting it to synthesis.
