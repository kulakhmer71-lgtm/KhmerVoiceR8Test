# Android Signed Release APK

This repository keeps the debug build separate from the signed release build.

## Required GitHub Actions Secrets

Configure these four secrets in the private repository under **Settings → Secrets and variables → Actions**:

- `KEYSTORE_BASE64`: Base64-encoded contents of the existing `my-release-key.jks` keystore.
- `KEYSTORE_PASSWORD`: Keystore password.
- `KEY_ALIAS`: Existing key alias (expected: `my-release-key`).
- `KEY_PASSWORD`: Password for that key alias.

Never commit the JKS file, passwords, or decoded keystore to Git. The root `.gitignore` excludes common signing files.

## Run a signed release build

1. Open the repository's **Actions** tab.
2. Select **Android Signed Release APK**.
3. Choose **Run workflow** on branch `main`.
4. Wait for lint, unit tests, release assembly, signature verification, and both native ABI checks to pass.
5. Download the artifact named `KhmerVoiceR8Test-signed-release-apk`.

A push of a version tag matching `v*` also starts this workflow.

## Security and verification

The workflow restores the JKS file from `KEYSTORE_BASE64` only on the GitHub runner, checks that the required signing secrets are present, builds `assembleRelease`, verifies the APK with Android `apksigner`, checks for both `arm64-v8a` and `armeabi-v7a` native libraries, uploads the signed APK, and removes the temporary keystore even if a later step fails.

The debug workflow remains separate and does not require signing secrets.

## Important status note

A successful signed APK build proves packaging and signing only. It does not prove that the KHM R8 speech model can synthesize Khmer audio. The native synthesis backend must still be implemented and tested with real PCM output on an Android device.
