# KHM R8 package verification

The user's original `khm.zip` was inspected directly before recording this manifest.

- ZIP integrity: passed (no corrupt entry reported).
- Archive size: 3,877,550 bytes.
- Entries: 20 total (18 files and 2 directory entries).
- Voice identity: `km-kh-x-khm`, speaker `khm`, locale `km-KH`, revision 8.
- Sample rate: 22,050 Hz.
- Archive SHA-256: `e9413769bfc9674e8c0d13b013df13b9e192d7d40195d4bbc84254b550ed163f`.

The exact per-file sizes and SHA-256 digests are recorded in
`app/src/main/assets/khm-r8-package-manifest.json`. The manifest is a
verification record; it is **not** a copy of the acoustic model data.

## Current app integration

The Android app's `VoicePackageInstaller` already accepts the original ZIP
and safely extracts it into app-private storage under
`files/voice/km-kh-x-khm_8/`. It validates the top-level protobuf metadata
for revision 8, voice ID, and locale before activating the package.

The ZIP itself is not embedded in the APK by this commit. The current app
workflow remains: select the user's original `khm.zip` through the import
button, or download the package from the configured source. Embedding the
binary archive requires a binary upload path to the repository; the available
GitHub file-write interface here accepts UTF-8 text, not raw binary files.

## Runtime limitation

Installing the model data does not implement the proprietary Phonetic Arts
HMM decoder or Vocaine vocoder. The current native backend still reports
not-ready and does not generate PCM audio. Do not mark offline KHM R8 speech
as working until a compatible, legally distributable synthesis backend is
implemented and tested on Android.
