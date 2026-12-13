# Parallel Khmer TTS Engine — Feasibility and Integration Gate

Date: 2026-12-13

## Important separation

This is a parallel experimental engine path. It is NOT a decoder for the Google KHM R8 .voice file and must never be labelled as the original km-kh-x-khm voice. Keep the original KHM R8 package unchanged and keep its JNI readiness check fail-closed.

## Verified candidate: Meta MMS Khmer TTS

- Model: facebook/mms-tts-khm
- Architecture: VITS; the published model card documents waveform generation through Transformers.
- Model config: one speaker, 16,000 Hz output, vocabulary size 74.
- Published checkpoint: approximately 145 MB safetensors; model listing indicates 36.3M parameters.
- License: CC-BY-NC 4.0. This is non-commercial only; verify attribution and all license terms before redistribution or use in a commercial product.
- Reference: https://huggingface.co/facebook/mms-tts-khm

This is a practical candidate for a separate offline Khmer TTS prototype, but Android execution is not yet proven. The PyTorch checkpoint is not an Android APK or a ready-made ONNX/TFLite runtime.

## Candidate data for future fine-tuning

### OpenSLR SLR42
- High-quality transcribed Khmer speech, multi-speaker, male-speaker archive listed at approximately 866 MB.
- License: CC-BY-SA 4.0.
- Requires attribution and share-alike compliance.
- Source: https://openslr.org/42/

### VoxPocket Khmer TTS Data
- Dataset card reports 1,041 hours of Khmer, 126 hours Khmer-English, and 89 hours English.
- CC-BY-SA 4.0 overall, but access is manually approved and certain source subsets are research-only / have unclear upstream terms and must be excluded from commercial use.
- The full data is large (38 audio shards, approximately 4 GB each); it is not suitable for an Android-phone build workflow.
- Source: https://huggingface.co/datasets/muyleanging/VoxPocket-TTS-Khmer-Data

## Proposed architecture for the parallel engine

1. Khmer text normalizer and tokenizer.
2. MMS-compatible Khmer tokenization.
3. VITS inference graph.
4. ONNX export/conversion experiment on cloud CI or a GPU environment.
5. Android ONNX Runtime integration, with model loaded from app-private storage.
6. PCM validation and playback/export tests on ARM64 and ARM32.
7. Keep model identity, license, voice label, and sample rate visible in the app.

## Required engineering gates

- Reproduce Python reference inference from the exact published checkpoint first.
- Compare exported ONNX outputs against reference inference with numerical tolerances.
- Measure Android RAM, latency, APK/model size, and thermal behavior on an actual device.
- Validate Khmer text coverage, pronunciation, clipping, silence, and intelligibility with a native Khmer listener.
- Do not advertise offline support until inference succeeds with network disabled.
- Do not claim KHM R8 compatibility; this is a different model and voice.
- Do not change the KHM R8 service's ready status or replace its assets.

## Decision

The cleanest path to an independently working Khmer voice without PATTS source is to prototype MMS as a separate engine while continuing format research on KHM R8. The MMS model's CC-BY-NC 4.0 license is a material restriction. No model binary has been copied into the app and no APK has been changed to use MMS.