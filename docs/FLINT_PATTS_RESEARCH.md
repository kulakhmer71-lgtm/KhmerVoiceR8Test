# FLINT / PATTS R8 research notes

## Confirmed architecture

The KHM R8 package is a collection of model and linguistic resources, not a standalone synthesizer executable. Its pipeline names the following processing stages:

1. Text normalization / tokenization and verbalization.
2. Pronunciation generation from phonology, lexicon, and G2P resources.
3. Conversion into the PATTS2 utterance/event representation.
4. A `Patts1HybridSynthesizerStream` backed by `Patts1HybridSynthesizerResource`.
5. A `HmmVoiceResource` that loads the `.voice` model together with a treemap configuration.

The R8 configuration selects `embedded_hmm`, `vocaine_mcep_band_ap`, and 22050 Hz output. These settings identify the intended synthesis path; they do not define the complete decoder or vocoder implementation.

## Independent corroboration

A publicly available Android system dump contains another Google legacy Phonetic Arts voice package (Korean, not Khmer) with the same core resource architecture and stream classes:

- Pipeline: https://github.com/kongwoojin/ef71_system_dump/blob/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100K/tts/google/ko-kr-x-ism/hmm/pipeline
- Embedded HMM / Vocaine configuration: https://github.com/kongwoojin/ef71_system_dump/blob/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100K/tts/google/ko-kr-x-ism/hmm/engine_hmm_22050_vocaine-embedded_mcep.cfg
- HMM feature configuration: https://github.com/kongwoojin/ef71_system_dump/blob/57c453f6d58e169066b42a11d1fd3437d66d3e50/IM-100K/tts/google/ko-kr-x-ism/hmm/phoneme_hmm.params

This comparison corroborates the resource graph and feature configuration family. It does **not** provide a compatible runtime, decoder source, Khmer model data, or permission to substitute the Korean voice.

## What this means for this project

- Keep the original Khmer R8 archive and its model files unchanged.
- Do not treat the textual FLINT header as the acoustic model decoder.
- Do not treat a generic OpenFst FAR reader as a decoder for the custom compact G2P serialization.
- The current native code validates resource presence and selected headers only. It intentionally returns not-ready and produces no PCM.
- The remaining implementation work is the compatible FLINT-HMM payload decoder, triphone/state inference and parameter generation, custom G2P/BLEX handling, PATTS-compatible linguistic processing, and Vocaine band-aperiodicity waveform generation.

## Acceptance gate

Do not mark synthesis ready until all of the following are true:

1. The original KHM R8 payload is decoded without altering the archive.
2. The original model drives the HMM parameter-generation path.
3. The configured Vocaine excitation path produces non-empty, finite 22050 Hz PCM.
4. A WAV generated from the Khmer acceptance sentence can be played and independently listened to.
5. Android ARM32 and ARM64 builds pass and the service reports ready only when the real backend is present.

A successful APK build or a valid resource header is not evidence of successful speech synthesis.
