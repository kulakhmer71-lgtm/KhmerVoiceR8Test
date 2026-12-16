# Legacy Engine JNI bridge findings

## Original APK source inspection

The original file `incoming/khmer-voice-6.5.apk` was decompiled with JADX in GitHub Actions. The following Java/Dex classes establish the original buffered synthesis contract:

- `com.google.speech.tts.engine.AbstractTtsController`
- `defpackage.bix` and `defpackage.biw` for the synthesis text request
- `defpackage.bfw` for engine-specific request settings
- `defpackage.bgl` and `defpackage.beh` for buffered response and PCM data
- `defpackage.ape` for the actual synthesis loop
- `defpackage.atj`, `defpackage.ath`, and `defpackage.atg` for construction of plain-text synthesis input

## Verified JNI declarations and lifecycle

The original controller declares these native methods:

- `jniConstruct() -> long`
- `jniDelete(long) -> void`
- `jniInit(long, String, String) -> boolean`
- `jniSyncSetupBuffered(long, byte[], byte[]) -> long`
- `jniSyncReadBuffered(long, long) -> byte[]`
- `jniSyncFinalizeBuffered(long) -> void`

The original Java controller serializes a `bix` message and a `bfw` message, passes both byte arrays to `jniSyncSetupBuffered`, repeatedly calls `jniSyncReadBuffered`, parses each `bgl` response, and calls `jniSyncFinalizeBuffered` after the read loop.

## Verified request message structure

Plain text is built as one `biw` item in a `bix` request:

- `bix` field 1: repeated `biw` items
- `biw` field 1: UTF-8 plain text

The original `ape` synthesis path builds `bfw` as follows:

- field 2 = `true`
- field 3 = `512`
- extension tag `1178638122`: `bhb` field 1 -> `bha` field 1 -> `bjc` field 15 = float `22050.0`

## Verified response message structure

The original `ape` loop reads `bgl.c` and terminates when its value is zero. In the serialized `bgl` message, that field is **field 5**, not field 1.

- `bgl` field 5: continuation/status integer; zero means terminal response
- `bgl` field 4: `beh` audio message
- `beh` field 1: PCM bytes
- `beh` field 2: sample rate, expected to be 22050 Hz

The original code only forwards PCM from non-terminal responses and validates the audio sample rate before calling Android's synthesis callback.

## Project implementation

`LegacySynthesisProto.java` implements the recovered wire structure. `LegacyTtsSynthesizer.java` now:

1. Encodes the two verified request messages.
2. Calls buffered JNI setup once.
3. Reads and decodes bounded response chunks.
4. Stops only when the original status field 5 is zero.
5. Collects non-terminal PCM16 chunks at 22050 Hz.
6. Always finalizes the native buffered session in a `finally` block.

The code includes limits for chunk count and PCM size, and rejects null responses, missing status, odd PCM16 byte counts, wrong sample rate, and empty output.

## Important verification boundary

This is source-level protocol recovery and host-side codec testing. It does not yet prove that the native library can initialize the KHM R8 model, that its response matches the recovered parser on the device, or that the produced audio is intelligible Khmer. The next required check is a successful ARM32 build followed by an isolated on-device probe. Do not claim real KHM R8 speech until non-empty PCM and audible Khmer playback are confirmed.
