# KHM R8 PATTS Runtime Source Availability

Date: 2026-12-13

## Finding

The public Chromium documentation identifies PATTS as Google's internal speech synthesis engine and says it is based on the same engine shipped with Android. Its source-build instructions explicitly state that the build instructions are for Googlers only and direct readers to internal Google resources.

Public reference:
- Chromium documentation: https://chromium.googlesource.com/chromium/src/%2B/f808e464d4c7d0f3b2856e62e7882eb6ceae0c97/docs/accessibility/patts.md
- A second Chromium documentation revision says the same: https://chromium.googlesource.com/chromium/src/%2B/6cfcb9841e0629a8479a116db688d0f62c046873/docs/accessibility/os/patts.md

## What this means for this project

- This is strong evidence that a complete, redistributable PATTS implementation is not available through those public build instructions.
- It does not prove that no licensed SDK, source release, or permission can ever be obtained. The correct route for an exact KHM R8-compatible engine is to request the relevant source/runtime, build instructions, and redistribution permission from Google or the rights holder.
- Do not extract and transplant proprietary native libraries from MultiVoice or Google TTS APKs. A binary copied from another app is not a verified standalone decoder and may be subject to licensing and redistribution restrictions.
- Do not assume an unrelated open-source TTS engine or vocoder can load the KHM R8 FLINT-HMM voice file.

## Next actions

1. Continue testing the independently identifiable OpenFst FAR archives with the pinned OpenFst reader.
2. Keep the custom compact G2P FST and BLEX lexicon as separate format-research tasks; stock OpenFst FAR support does not imply support for either format.
3. Ask Google or the relevant rights holder for the PATTS/FLINT runtime or a documented compatible decoder, including permission to distribute it in an Android app.
4. Keep JNI readiness false and Android's Khmer language status unavailable until real KHM R8 PCM output has been produced and validated.

## Status

The app currently validates the KHM R8 package and performs diagnostic FAR inspection. It does not yet synthesize Khmer speech from KHM R8. A successful APK build is not evidence of a working speech backend.
