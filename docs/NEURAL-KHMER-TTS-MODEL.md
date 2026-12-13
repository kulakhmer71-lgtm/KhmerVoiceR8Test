# Khmer neural TTS model attribution

Khmer Voice includes an optional on-device inference path for the published
`sengtha/khmer-tts-female-v2` VITS ONNX model.

- Model: https://huggingface.co/sengtha/khmer-tts-female-v2
- Runtime format: ONNX, grapheme-token input, mono float PCM output
- Output sample rate: 22,050 Hz
- Model file: `khmer_tts_v3.onnx` (approximately 115 MB)
- Model SHA-256: `4a7dbd45b74892c83d95bf742d380725c977db481f0163701b519c568d206a12`
- Model license: Creative Commons Attribution-ShareAlike 4.0 International (CC BY-SA 4.0)

The model was trained using the DDD-Cambodia read-speech corpus. The model
publisher requires attribution to DDD-Cambodia and requires derivatives of the
voice/model to be shared under CC BY-SA 4.0. The model weights are downloaded
by the app at the user's request; they are not bundled in the APK.

This neural voice is a separate Khmer speech engine. It is **not** the Google
`km-kh-x-khm` revision 8 voice and does not decode the R8 `.voice` asset.
The R8 resource inspector and the unfinished R8-native backend remain separate.

The ONNX Runtime Android library is distributed under the MIT License:
https://github.com/microsoft/onnxruntime
