# ARM64 native engine candidate investigation

## Source APKs inspected

- `សំឡេងខ្មែរ 6,5_mod(1).apk`
  - SHA-256: `1138d89de0b86b3260433b5cc64ba20ae5778c0fca7fa1970a76feaef3fcadbf`
  - Contains ARM32 libraries `libtts_android.so` and `libtts_android_neon.so` under `lib/armeabi-v7a/`.
- `MultiVoice-0.371.apk`
  - SHA-256: `db8a7c8b0ee08c603ffe0b25d4bfd5da64fae13bef31dbd1216b50aebf7379b4`
  - Contains `lib/arm64-v8a/libgoogle_speech_sbg_tts_jni.so`, an ELF64 AArch64 Android shared library.

## ARM64 JNI findings

The ARM64 library exports all six JNI methods used by the recovered `com.google.speech.tts.engine.AbstractTtsController` bridge:

- `jniConstruct`
- `jniDelete`
- `jniInit`
- `jniSyncSetupBuffered`
- `jniSyncReadBuffered`
- `jniSyncFinalizeBuffered`

It also exports additional methods, including `jniInitWithOverride` and `jniSyncRun`.

For the candidate overlay, the ARM64 library was copied under the expected load name:
`app/src/main/jniLibs/arm64-v8a/libtts_android.so`.

## Important limitations

Matching JNI symbol names and ABI architecture are necessary but do not prove full compatibility. The exact protobuf request/response schema, pipeline/project configuration, model compatibility with KHM R8, and runtime synthesis behavior remain unverified.

Do not mark the engine integration complete until an end-to-end Android test initializes the engine with KHM R8, synthesizes Khmer text, and produces a valid playable WAV file.