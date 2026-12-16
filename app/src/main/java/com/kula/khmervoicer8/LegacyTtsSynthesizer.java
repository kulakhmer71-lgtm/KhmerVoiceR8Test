package com.kula.khmervoicer8;

import com.google.android.tts.local.greco3.AndroidTtsController;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

/**
 * Buffered JNI synthesizer using the message layouts and lifecycle recovered
 * from the supplied Khmer Voice 6.5 Java/Dex implementation.
 */
final class LegacyTtsSynthesizer {
    interface StageListener {
        void onStage(String stage);
    }

    private static final int MAX_RESPONSE_CHUNKS = 256;
    private static final int MAX_PCM_BYTES = 8 * 1024 * 1024;
    private static final int EXPECTED_SAMPLE_RATE = 22050;

    private LegacyTtsSynthesizer() {}

    static byte[] synthesize(AndroidTtsController controller, File projectDirectory,
                             String text, StageListener listener) throws IOException {
        return synthesize(controller, projectDirectory, text, listener, 1.0f, 1.0f, 1.0f);
    }

    static byte[] synthesize(AndroidTtsController controller, File projectDirectory,
                             String text, StageListener listener, float speechRateFactor,
                             float pitchFactor, float gain) throws IOException {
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
            throw new IOException("Legacy controller is not initialized");
        }

        stage(listener, "Encode original 6.5 bix/biw/bjd protobuf requests");
        byte[] synthesisRequest = LegacySynthesisProto.textRequest(
                text, speechRateFactor, pitchFactor, gain);
        byte[] engineSpecificRequest = LegacySynthesisProto.engineRequest22050Hz();

        stage(listener, "JNI setup buffered synthesis session");
        long session = controller.initBufferedSession(
                synthesisRequest, engineSpecificRequest);
        if (session == 0L) {
            throw new IOException("Native engine returned an empty buffered session handle");
        }

        ByteArrayOutputStream pcmOutput = new ByteArrayOutputStream();
        boolean finalized = false;
        try {
            for (int chunk = 0; chunk < MAX_RESPONSE_CHUNKS; chunk++) {
                stage(listener, "JNI read buffered response chunk " + (chunk + 1));
                byte[] responseBytes = controller.readBuffered(session);
                if (responseBytes == null) {
                    throw new IOException("Native engine returned a null buffered response");
                }

                LegacySynthesisProto.Response response =
                        LegacySynthesisProto.decodeResponse(responseBytes);
                if (response.status == null) {
                    throw new IOException("Original bgl response is missing status field 5");
                }
                if (response.status == 0) {
                    finalized = true;
                    break;
                }
                if (response.pcm != null && response.pcm.length > 0) {
                    if (response.sampleRate == null
                            || response.sampleRate != EXPECTED_SAMPLE_RATE) {
                        throw new IOException("Unexpected/missing PCM sample rate: "
                                + response.sampleRate + " (expected 22050 Hz)");
                    }
                    if ((response.pcm.length & 1) != 0) {
                        throw new IOException("Native PCM16 payload has an odd byte count");
                    }
                    if (pcmOutput.size() + response.pcm.length > MAX_PCM_BYTES) {
                        throw new IOException("Native PCM output exceeded the 8 MiB safety limit");
                    }
                    pcmOutput.write(response.pcm, 0, response.pcm.length);
                }
            }
            if (!finalized) {
                throw new IOException("Buffered synthesis did not send terminal status 0 "
                        + "within " + MAX_RESPONSE_CHUNKS + " chunks");
            }
            byte[] pcm = pcmOutput.toByteArray();
            if (pcm.length == 0) {
                throw new IOException("Native engine completed without returning PCM audio");
            }
            stage(listener, "Verified PCM16 received: " + pcm.length + " bytes at 22050 Hz");
            return pcm;
        } finally {
            stage(listener, "JNI finalize buffered synthesis session");
            controller.finalizeBufferedSession(session);
        }
    }

    private static void stage(StageListener listener, String value) {
        if (listener != null) listener.onStage(value);
    }
}
