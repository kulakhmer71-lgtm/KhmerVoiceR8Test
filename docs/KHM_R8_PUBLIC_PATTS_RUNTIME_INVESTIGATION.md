# Public PATTS Runtime Investigation for Khmer Voice R8

Date: 2026-12-13

## Goal

Determine whether the original Google Khmer R8 model can be run in the Android app using a publicly available, compatible PATTS runtime. The project target remains the unmodified `km-kh-x-khm` revision 8 archive. No substitute voice is accepted.

## New public evidence found

1. Chromium's PATTS documentation says PATTS is Google's internally developed speech engine and is based on the same engine shipped on Android. It explicitly says that building PATTS from source is for Googlers only and points to an internal build guide:
   - https://chromium.googlesource.com/chromium/src/+/f808e464d4c7d0f3b2856e62e7882eb6ceae0c97/docs/accessibility/patts.md

2. The public ChromiumOS assets repository contains PATTS deployment assets. Chromium documentation identifies the asset directory as:
   - `src/platform/assets/speech_synthesis/patts`
   - The published deployment instructions refer to zipped Native Client executables (`.nexe.zip`), not Android NDK shared libraries.

3. A public ChromiumOS change records files named:
   - `tts_service_arm.nexe.zip`
   - `tts_service_x86_32.nexe.zip`
   - `tts_service_x86_64.nexe.zip`
   and reports the ARM NEXE as a ChromeOS Native Client build. This is evidence of a publicly distributed ChromeOS runtime artifact, not a documented Android JNI/NDK SDK:
   - https://chromium.googlesource.com/chromiumos/platform/assets/+/7836b621cf8093a46ec67e5ba5b1bbb5a07e2efd

4. Chromium's ChromeVox instructions run these NEXE files inside Chrome/ChromeOS Native Client. Google's current Native Client documentation says NaCl is deprecated, with ChromeOS 138 marking end of life:
   - https://developer.chrome.com/docs/native-client

5. A public request to release Google's TTS engine source code records that the source was not public and quotes the PATTS documentation's Googlers-only build restriction:
   - https://github.com/GoogleChrome/developer.chrome.com/issues/2295

## Compatibility assessment

The discovered `tts_service_arm.nexe` is not an Android `.so` library and is not a documented Android runtime interface. Its documented execution environment is the ChromeOS/Chrome Native Client sandbox. It cannot be linked directly into this app's Android JNI target or loaded with `System.loadLibrary`.

The public information does not establish that the PATTS assets repository contains a Khmer R8 model identical to the supplied `khm.zip`, nor does it provide a supported API to load this app's private R8 archive.

The discovery is useful because it confirms the existence and packaging of PATTS deployment artifacts, but it does not solve Android integration.

## Decision

- Do not copy a NEXE into the Android APK and label it an Android runtime.
- Do not attempt to extract or reverse engineer the executable.
- Do not assume ChromeOS PATTS assets include or match the supplied Khmer R8 model.
- Keep the current Android native backend unavailable until a compatible, authorized Android runtime/API or sufficient licensed format specifications are obtained.
- Keep the existing exact-voice Google Android TTS diagnostic separate; it uses a voice already installed in the device's Google TTS engine and does not load the imported ZIP.

## Next implementation gate

To proceed with the original model, obtain one of:

1. Authorized PATTS/FLINT-HMM Android runtime source or SDK plus redistribution terms; or
2. Complete authorized format specifications and implementation rights for the FLINT-HMM acoustic voice, custom G2P FST, BLEX lexicon, PATTS pipeline/events, and Vocaine waveform generation.

Only then implement and test actual Khmer text-to-PCM output at the model's 22,050 Hz sample rate on ARM64 and ARM32.
