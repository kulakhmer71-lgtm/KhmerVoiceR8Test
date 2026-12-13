# Request for Authorized Khmer R8 Runtime / SDK Access

**Project:** Khmer Voice R8 (Android, ARM32 + ARM64)  
**Voice package:** `km-kh-x-khm`, locale `km-KH`, revision 8  
**Model archive:** original Google Khmer R8 `.zvoice` / `khm.zip`

## Purpose

We are developing an Android application that can use the original Khmer R8 voice package offline. We have the original model resources and have verified the archive structure, but we do not have the compatible PATTS / Phonetic Arts runtime needed to execute the model.

We are requesting an authorized, documented way to integrate this exact voice with our application. We do not want to replace the voice with another TTS model.

## Runtime and technical materials requested

Could the appropriate rights holder or maintainer advise whether any of the following can be provided under an applicable license or access agreement?

1. **Compatible synthesis runtime** — PATTS / Phonetic Arts FLINT-HMM decoder and its required native dependencies, or an officially supported SDK/API that loads this exact R8 voice package.
2. **Vocoder implementation** — the compatible Vocaine runtime, including the implementation/API and required model-feature contract.
3. **Resource format specifications** — documented schemas or source readers for:
   - `PHONETIC-ARTS3` / FLINT-HMM acoustic voice resources;
   - the custom OpenFst G2P type `compact_low_order_1124_shrunk_array`;
   - Phonetic Arts BLEX Format 05 lexicon;
   - PATTS pipeline/event resources and the associated protobuf messages.
4. **Build and integration guidance** — supported Android NDK/ABI versions, required compiler settings, initialization and synthesis APIs, cancellation/threading rules, and memory requirements.
5. **Distribution permissions** — whether the runtime and any required support files may be redistributed in a third-party Android APK, and under what license/notice requirements.

## Known model configuration

The supplied package identifies:
- Voice ID: `km-kh-x-khm`
- Locale: `km-KH`
- Revision: `8`
- Acoustic sample rate: `22050 Hz`
- Pipeline: text normalization/tokenization, verbalization, pronunciation/G2P, PATTS event conversion, HMM synthesis and Vocaine-based waveform generation.
- HMM configuration: phone units with context size 1 (triphone); embedded HMM excitation configuration references `vocaine_mcep_band_ap`.

The package contains model/configuration resources, including the acoustic `.voice`, G2P FST, BLEX lexicon, grammar FAR files, phonology and pipeline configuration. It does not contain a documented standalone decoder/vocoder SDK.

## Compatibility and validation target

We would validate the integration using:
- the unmodified original Khmer R8 archive;
- real Khmer text-to-PCM synthesis, with no placeholder audio or system-voice fallback;
- PCM format and sample-rate checks;
- listening tests by Khmer speakers;
- Android ARM64 and ARM32 build/device tests;
- clear attribution and license compliance.

## Important constraints

We will preserve the original voice archive unchanged. We will not extract or redistribute proprietary runtime binaries from a user's device, bypass platform protections, or claim compatibility based on guessed binary formats. If access is restricted, please advise the correct authorized request channel or licensing process.

Thank you for your guidance.
