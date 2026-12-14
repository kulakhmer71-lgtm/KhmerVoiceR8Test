# Automatic upload and validation of Khmer Voice assets

This repository is prepared to validate the two original files after they are uploaded:

- `incoming/khmer-voice-6.5.apk` — the user-provided Khmer Voice 6.5 APK.
- `incoming/khm-r8.zip` — the KHM R8 voice-data ZIP.

## Upload from an Android phone

1. Open the private repository: https://github.com/kulakhmer71-lgtm/KhmerVoiceR8Test
2. Select the branch `work/khm-r8-native-engine`.
3. Open the `incoming` folder.
4. Choose **Add file** → **Upload files**.
5. Select the APK and ZIP from the phone. Rename the files before uploading if necessary so their names are exactly:
   - `khmer-voice-6.5.apk`
   - `khm-r8.zip`
6. Commit the upload to `work/khm-r8-native-engine`.

If the `incoming` folder is not visible yet, open **Add file** → **Create new file**, enter `incoming/README.txt` as the filename, add a short line of text, and commit it to the same branch. Then open that folder and upload both files there.

## What happens automatically

A GitHub Actions workflow starts when files under `incoming/` change. It:

1. Checks that both files exist and that both ZIP containers are readable.
2. Checks for the expected ARM32 native libraries in the APK.
3. Checks for the KHM R8 HMM model and engine configuration in the voice ZIP.
4. Extracts the ARM32 library candidates and calculates SHA-256 hashes.
5. Publishes a downloadable artifact named `KhmerVoiceR8-validated-legacy-assets`.

Open the repository's **Actions** tab, select **Prepare legacy Khmer voice assets**, and open the newest successful run to find the artifact.

## Important technical limitation

This workflow only validates and stages the source files. It does **not** claim that the legacy engine is already compatible with KHM R8, and it does not yet connect the extracted native libraries to the app's synthesis pipeline. That requires JNI/protobuf integration and a real on-device synthesis test. The existing app can still be built independently.

Do not upload passwords, signing keys, or keystore files. Keep signing credentials in GitHub Actions Secrets.
