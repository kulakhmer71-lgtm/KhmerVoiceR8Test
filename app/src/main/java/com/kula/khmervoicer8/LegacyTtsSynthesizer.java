package com.kula.khmervoicer8;

import com.google.android.tts.local.greco3.AndroidTtsController;
import java.io.File;
import java.io.IOException;

/**
 * Safety gate for the experimental KHM R8 / legacy controller bridge.
 *
 * The buffered JNI entry points have been identified, but the concrete Java
 * protobuf request/response message types and their serialization have not
 * been verified against the supplied legacy APK. Never send guessed wire
 * payloads to a native engine: malformed requests can hang or crash JNI.
 *
 * Keep this gate closed until a clean-room, schema-verified adapter is ready.
 */
final class LegacyTtsSynthesizer {
    interface StageListener {
        void onStage(String stage);
    }

    private LegacyTtsSynthesizer() {}

    static byte[] synthesize(AndroidTtsController controller, File projectDirectory,
                             String text, StageListener listener) throws IOException {
        if (controller == null || projectDirectory == null || text == null
                || text.trim().isEmpty()) {
            throw new IllegalArgumentException(
                    "Controller, project directory and non-empty text are required");
        }

        File pipeline = new File(projectDirectory, "pipeline");
        if (!pipeline.isFile() || pipeline.length() == 0) {
            throw new IOException("KHM R8 pipeline file is missing or empty");
        }
        if (!controller.isInitialized()) {
            throw new IOException(
                    "Legacy controller is not initialized; no synthesis request was sent");
        }

        stage(listener, "Safety check: buffered JNI protocol is not verified");
        throw new IOException(
                "Safe stop: the legacy buffered JNI protobuf request/response schema "
                + "is not yet verified. The previous probe used guessed message bytes, "
                + "which caused the native read stage to fail. JNI setup/read is disabled "
                + "until the exact message types and lifecycle are confirmed. "
                + "No PCM audio was generated.");
    }

    private static void stage(StageListener listener, String value) {
        if (listener != null) listener.onStage(value);
    }
}
