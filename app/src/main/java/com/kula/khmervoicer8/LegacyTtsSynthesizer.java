package com.kula.khmervoicer8;

import com.google.android.tts.local.greco3.AndroidTtsController;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

/**
 * Buffered JNI synthesizer following the original Khmer Voice 6.5 response
 * lifecycle: read each response and forward its PCM before reading the next.
 */
final class LegacyTtsSynthesizer {
    interface StageListener {
        void onStage(String stage);
    }

    interface PcmConsumer {
        boolean onPcm(byte[] pcm);
    }

    interface CancelCheck {
        boolean isCancelled();
    }

    private static final int MAX_RESPONSE_CHUNKS = 4096;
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
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        boolean completed = synthesizeStreaming(controller, projectDirectory, text, listener,
                speechRateFactor, pitchFactor, gain, () -> false, pcm -> {
                    if (output.size() + pcm.length > MAX_PCM_BYTES) {
                        throw new IllegalStateException("Native PCM output exceeded 8 MiB safety limit");
                    }
                    output.write(pcm, 0, pcm.length);
                    return true;
                });
        if (!completed) throw new IOException("Buffered synthesis was stopped before completion");
        byte[] result = output.toByteArray();
        if (result.length == 0) {
            throw new IOException("Native engine completed without returning PCM audio");
        }
        return result;
    }

    /**
     * Stream each original bgl/beh PCM response directly to Android, matching
     * the original ape loop. An intermediate response without audio is valid:
     * the original engine continues reading until status field 5 becomes zero.
     */
    static boolean synthesizeStreaming(AndroidTtsController controller, File projectDirectory,
            String text, StageListener listener, float speechRateFactor, float pitchFactor,
            float gain, CancelCheck cancelCheck, PcmConsumer consumer) throws IOException {
        if (controller == null || projectDirectory == null || text == null
                || text.trim().isEmpty() || consumer == null) {
            throw new IllegalArgumentException(
                    "Controller, project directory, non-empty text and PCM consumer are required");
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
        long session = controller.initBufferedSession(synthesisRequest, engineSpecificRequest);
        if (session == 0L) {
            throw new IOException("Native engine returned an empty buffered session handle");
        }

        boolean terminalStatusReceived = false;
        try {
            for (int chunk = 0; chunk < MAX_RESPONSE_CHUNKS; chunk++) {
                if (cancelCheck != null && cancelCheck.isCancelled()) return false;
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
                    terminalStatusReceived = true;
                    break;
                }

                // Khmer Voice 6.5 permits non-terminal control/model responses
                // without PCM. Do not abort the rest of this utterance for them.
                if (response.pcm == null || response.pcm.length == 0) continue;
                if (response.sampleRate == null
                        || response.sampleRate != EXPECTED_SAMPLE_RATE) {
                    throw new IOException("Unexpected/missing PCM sample rate: "
                            + response.sampleRate + " (expected 22050 Hz)");
                }
                if ((response.pcm.length & 1) != 0) {
                    throw new IOException("Native PCM16 payload has an odd byte count");
                }
                stage(listener, "Forward PCM response chunk: " + response.pcm.length + " bytes");
                if (!consumer.onPcm(response.pcm)) return false;
            }
            if (!terminalStatusReceived) {
                throw new IOException("Buffered synthesis did not send terminal status 0 within "
                        + MAX_RESPONSE_CHUNKS + " chunks");
            }
            return true;
        } finally {
            stage(listener, "JNI finalize buffered synthesis session");
            controller.finalizeBufferedSession(session);
        }
    }

    private static void stage(StageListener listener, String value) {
        if (listener != null) listener.onStage(value);
    }
}
