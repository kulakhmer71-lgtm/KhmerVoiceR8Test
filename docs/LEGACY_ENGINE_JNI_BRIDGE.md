# Legacy Engine JNI bridge findings

Inspected the supplied APK: `សំឡេងខ្មែរ 6,5_mod(1).apk`.

## Verified from DEX and ELF exports

The APK contains `com.google.speech.tts.engine.AbstractTtsController`. Its JNI declarations are:

- `jniConstruct() -> long`
- `jniDelete(long) -> void`
- `jniInit(long, String, String) -> boolean`
- `jniSyncSetupBuffered(long, byte[], byte[]) -> long`
- `jniSyncReadBuffered(long, long) -> byte[]`
- `jniSyncFinalizeBuffered(long) -> void`

Both native libraries export the matching JNI symbol names:

- `libtts_android.so`
- `libtts_android_neon.so`

The original Java controller reads the pipeline file as UTF-8 text and calls `jniInit(handle, pipelineText, projectText)`. Buffered setup serializes two protobuf messages to byte arrays, in order, before calling `jniSyncSetupBuffered`. Buffered reads return a serialized protobuf response.

## Bridge source added

`app/src/main/java/com/google/speech/tts/engine/AbstractTtsController.java` mirrors the original JNI owner class and verified native method signatures. It is a low-level bridge only.

## Not yet verified / not yet integrated

The APK uses obfuscated protobuf message classes for the buffered request and response. The exact schema and the mapping from KHM R8 text to those protobuf messages have not yet been recovered. Therefore the bridge cannot yet generate speech by itself.

The ARM32 shared libraries must also be present in:
`app/src/main/jniLibs/armeabi-v7a/`

Do not copy or rename ARM32 ELF files into `arm64-v8a`. A real ARM64 build of the engine is required for that ABI.
