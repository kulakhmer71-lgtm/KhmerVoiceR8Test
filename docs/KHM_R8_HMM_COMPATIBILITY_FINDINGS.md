# KHM R8 HMM compatibility findings

Date: 2026-12-13

## Decision

The KHM R8 acoustic resource is an HMM-based Phonetic Arts / FLINT voice.
It is therefore correct to describe the source model as HMM. That does not
mean that an arbitrary HMM speech synthesizer can load it.

The model is configured for:
- phone units with triphone context;
- embedded HMM synthesis;
- MCEP acoustic parameters;
- Vocaine band-aperiodicity mixed excitation;
- 22,050 Hz output.

## Why a generic HMM library is not a drop-in decoder

An HMM toolkit normally supplies inference primitives (state transitions,
emission distributions, duration handling, parameter generation, etc.).
It does not automatically understand a vendor-specific voice container,
decision-tree maps, model quantization, feature ordering, or vocoder
conventions.

The KHM R8 package contains a FLINT-HMM voice payload and companion
configuration files. Its exact binary layout and the runtime's parameter
interpretation are not yet established. A generic HMM library cannot safely
guess these details. In particular, a recognizer HMM decoder is not by itself
a text-to-speech synthesizer.

## Required adapter boundary

The R8-only implementation must provide these independently testable layers:

1. `R8VoiceContainerReader`: parse and validate the original FLINT-HMM
   container, compression, model dimensions, state/mixture records, and
   numeric encodings from a verified specification.
2. `R8ContextResolver`: map the R8 phone/triphone and phonological feature
   context to the model's state sequences using the matching tree-map files.
3. `R8DurationAndParameterGenerator`: produce frame durations and the exact
   acoustic parameter streams expected by this voice.
4. `R8VocaineBandApSynthesizer`: turn the model's MCEP and band-AP tracks
   into 22,050 Hz mono PCM using a compatible implementation.
5. `KhmerR8Runtime`: orchestrate the original Khmer front-end resources and
   expose verified PCM through the existing JNI interface.

Each layer must have fixtures from the original package, bounds checks,
malformed-input tests, and reproducible expected outputs before integration.

## What is and is not proven

Proven from the supplied package inspection:
- the voice identifies itself as a Phonetic Arts FLINT-HMM resource;
- the package declares the HMM/Vocaine synthesis configuration;
- the phone/triphone context and 22,050 Hz target are recorded in the
  companion configuration.

Not yet proven:
- the complete FLINT-HMM binary schema;
- the exact decision-tree and duration-model execution contract;
- the acoustic feature vector layout and quantization details;
- the compatible Vocaine band-AP synthesis algorithm and parameter mapping;
- whether a redistributable implementation/specification is available.

## Implementation guardrail

Do not link an unrelated HMM recognizer, a generic HTS voice loader, or a
different vocoder and label its output as KHM R8. Do not enable
`nativeIsReady()` until the original R8 assets produce non-empty PCM and
the agreed Khmer test sentence has been listened to and verified.

## Public technical background

Google's low-resource TTS research describes HMM-based parametric synthesis
as one approach and separately discusses vocoders, including Vocaine. The
Vocaine publication describes a particular AM-FM vocoder; it does not publish
the KHM R8 FLINT voice-container specification or provide a drop-in Android
runtime. These references support the architecture distinction, not a claim
that the proprietary KHM R8 model is already decodable.

- https://research.google/blog/text-to-speech-for-low-resource-languages-episode-2-building-a-parametric-voice/
- https://research.google/pubs/vocaine-the-vocoder-and-applications-in-speech-synthesis/
