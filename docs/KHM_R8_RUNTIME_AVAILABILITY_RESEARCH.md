# Khmer R8 Runtime Availability Research

Date: 2026-12-13
Target: original Google Khmer R8 package only

## Findings from public documentation

### PATTS availability

The Chromium documentation titled **The Chrome OS PATTS speech synthesis engine** states that PATTS is an internally developed Google speech synthesis engine, based on the engine shipped with Android. Its "Building from source" section explicitly says the build instructions are for Googlers only and points to an internal Google resource.

Public references:
- https://chromium.googlesource.com/chromium/src/+/64.0.3282.137/docs/accessibility/patts.md
- https://chromium.googlesource.com/chromium/src/+/52e9e85f278ce62849f53533f51b80cb05a74b07/docs/accessibility/os/patts.md

This is evidence that the documented PATTS source/build path is not a public third-party build recipe. It does not prove that no authorized license, SDK, or separate source release exists; none was identified in this research pass.

### Vocaine research publication

Google Research publicly lists the paper **Vocaine the Vocoder and Applications in Speech Synthesis** (Yannis Agiomyrgiannakis, ICASSP 2015). Its abstract describes an AM-FM speech model, quadratic phase splines, and a fast cosine generator.

Public reference:
- https://research.google/pubs/vocaine-the-vocoder-and-applications-in-speech-synthesis/

The publication is useful background, but the paper listing is not an implementation/API/ABI specification and does not establish that the production Vocaine implementation required by this R8 voice is publicly available under a license suitable for redistribution.

### Public modern TTS SDKs are not R8 decoders

Google AI Edge currently documents a MediaPipe Text-to-Speech API with separately packaged LiteRT-LM models. Its published model list and supported locales do not include Khmer. It uses a different model format and synthesis architecture, so it cannot decode the supplied FLINT-HMM/Phonetic Arts resources.

Public reference:
- https://developers.google.com/edge/mediapipe/solutions/audio/text_to_speech

This project does not adopt those models because the project target remains the original Khmer R8 voice.

## Engineering conclusion

The public material located in this pass explains the PATTS engine's provenance and Vocaine's research concepts, but it does not provide the complete compatible runtime, redistributable implementation, or binary format specifications needed to execute this R8 voice.

Therefore:
- Do not copy proprietary binaries from an installed Android system or bypass platform protections.
- Do not reverse engineer protected executable code or access controls.
- Do not write guessed parsers for BLEX, the custom FST, FLINT-HMM, PATTS events, or Vocaine internals and label the result compatible.
- Keep the original voice archive intact.
- Keep Android R8 synthesis disabled until the required runtime or sufficient authorized specifications are obtained.

## Next lawful engineering path

Request from the relevant rights holder or maintainer:
1. Permission and source/SDK access for the compatible PATTS/FLINT runtime.
2. The Vocaine runtime implementation or an explicitly compatible licensed alternative.
3. Schemas/specifications for the specialized G2P FST, BLEX, FAR grammar resources, and protobuf messages.
4. Redistribution terms for Android ARM32 and ARM64.

If the complete runtime cannot be licensed or obtained, the project can still improve package validation, diagnostics, UI, export infrastructure, and integration scaffolding, but cannot honestly claim that the original R8 voice is synthesizing speech.
