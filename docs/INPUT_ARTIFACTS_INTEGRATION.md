# KHM R8 and Google TTS 6.5 input integration

Target repository: `kulakhmer71-lgtm/KhmerVoiceR8Test`
Target branch: `work/khm-r8-native-engine`

## The two source artifacts

1. Original KHM R8 voice package: `khm.zip`
   - Voice: `km-kh-x-khm`
   - Locale: `km-KH`
   - Speaker: `khm`
   - Revision: 8
   - Sample rate: 22050 Hz
   - SHA-256: `e9413769bfc9674e8c0d13b013df13b9e192d7d40195d4bbc84254b550ed163f`
   - The ZIP contains the legacy HMM voice data under `km-kh-x-khm_8/hmm/`.

2. User-supplied Google TTS 6.5 APK: `សំឡេងខ្មែរ 6,5_mod(1).apk`
   - SHA-256: `1138d89de0b86b3260433b5cc64ba20ae5778c0fca7fa1970a76feaef3fcadbf`
   - Contains the legacy ARM32 libraries `libtts_android.so` and `libtts_android_neon.so` under `lib/armeabi-v7a/`.
   - This APK is a reference/source artifact for analysis. It should not be copied wholesale into the app's runtime assets.

## Integration layout to use

- Voice model files should be staged as app assets or installed into the app's private model directory with the exact legacy HMM filenames and contents preserved.
- Native engine binaries must be placed only under the matching Android ABI directory. The APK's two legacy libraries are ARM32 and must not be relabeled as ARM64.
- The Java JNI boundary is already present at:
  `app/src/main/java/com/google/speech/tts/engine/AbstractTtsController.java`
- JNI findings are documented in:
  `docs/LEGACY_ENGINE_JNI_BRIDGE.md`

## Current verification and limitations

- The KHM R8 ZIP was previously checked for ZIP integrity and its voice metadata identifies revision 8.
- The Google TTS 6.5 APK's native libraries are ARM32 only.
- The repository currently contains the JNI bridge and investigation notes. The expected model asset path has not yet been verified in the repository.
- A matching JNI method name or a successful static APK inspection does not prove that the engine can load this revision-8 HMM model.
- Do not claim synthesis is working until the native library, model loading, and actual Khmer text-to-WAV output have been tested on a compatible Android device.

## Binary-file handling

The two original files are retained as source artifacts in the user's file library. This commit records their identities and the safe integration layout; it does not embed the original APK or ZIP binary bytes in Git. The available GitHub file-write operation supports text files, so binary upload must be completed through a verified binary-capable upload route before those bytes can be said to exist in this repository.
