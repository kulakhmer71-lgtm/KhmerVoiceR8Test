# KHM Voice Analysis Tools

Developer-only analysis utilities for inspecting the original KHM R8 FST/FAR and HMM voice assets.

Place the supplied archive here as:

`KHM-Voice-Analysis-Tools.zip`

Keep these scripts under `tools/voice-analysis/`; do **not** place them under `app/src/main/assets/`, `app/src/main/jniLibs/`, or any Android runtime folder. They are Python inspection tools, not Android runtime libraries and not part of the APK.

The scripts are read-only with respect to their input APK/ZIP/model files. Run them only on a working copy of the KHM R8 assets and save reports outside the source archive. They inspect headers, metadata, hashes and protobuf wire framing; they do not decode the proprietary HMM payload or synthesize PCM.

See `README_KM.md` inside the ZIP for usage and limitations.
