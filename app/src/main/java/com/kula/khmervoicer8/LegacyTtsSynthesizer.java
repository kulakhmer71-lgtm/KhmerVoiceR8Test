package com.kula.khmervoicer8;

import com.google.android.tts.local.greco3.AndroidTtsController;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

/**
 * Experimental bridge from KHM R8 project files to the recovered ARM32 controller.
 * Each native boundary is reported separately so an isolated-process crash leaves
 * an actionable last-stage marker in the main app.
 */
final class LegacyTtsSynthesizer {
    private static final int EXPECTED_SAMPLE_RATE = 22050;
    private static final int MAX_RESPONSE_CHUNKS = 256;
    private static final int MAX_PCM_BYTES = 8 * 1024 * 1024;

    interface StageListener {
        void onStage(String stage);
    }

    private LegacyTtsSynthesizer() {}

    static byte[] synthesize(AndroidTtsController controller, File projectDirectory,
                             String text, StageListener listener) throws IOException {
        if (controller == null || projectDirectory == null || text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Controller, project directory and text are required");
        }
        File pipeline = new File(projectDirectory, "pipeline");
        if (!pipeline.isFile() || pipeline.length() == 0) {
            throw new IOException("KHM R8 pipeline file is missing or empty");
        }
        if (!controller.isInitialized()) {
            stage(listener, "JNI init: initialize pipeline");
            if (!controller.init(pipeline.getAbsolutePath(), projectDirectory.getAbsolutePath())) {
                throw new IOException("Legacy native engine rejected KHM R8 pipeline/project");
            }
        }

        stage(listener, "JNI setup: create buffered synthesis session");
        long session = controller.initBufferedSession(
                LegacySynthesisProto.textRequest(text),
                LegacySynthesisProto.engineRequest22050Hz());
        if (session == 0L) throw new IOException("Native buffered synthesis session could not start");

        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        boolean receivedAudio = false;
        boolean finalized = false;
        try {
            for (int i = 0; i < MAX_RESPONSE_CHUNKS; i++) {
                stage(listener, "JNI read: request response chunk " + (i + 1));
                byte[] raw = controller.readBuffered(session);
                if (raw == null) throw new IOException("Native engine returned a null response");

                stage(listener, "Java decode: parse response chunk " + (i + 1));
                LegacySynthesisProto.Response response = LegacySynthesisProto.decodeResponse(raw);
                if (response.status == null) throw new IOException("Native response has no completion status");
                if (response.status == 0) break;
                if (response.pcm != null && response.pcm.length > 0) {
                    if (response.sampleRate == null || response.sampleRate != EXPECTED_SAMPLE_RATE) {
                        throw new IOException("Unexpected PCM sample rate: " + response.sampleRate);
                    }
                    if ((response.pcm.length & 1) != 0) {
                        throw new IOException("PCM16 chunk has odd byte length");
                    }
                    if (response.pcm.length > MAX_PCM_BYTES - pcm.size()) {
                        throw new IOException("PCM response exceeded the 8 MiB safety limit");
                    }
                    pcm.write(response.pcm);
                    receivedAudio = true;
                }
            }
            if (!receivedAudio || pcm.size() == 0) {
                throw new IOException("Native engine completed without producing PCM audio");
            }
        } finally {
            stage(listener, "JNI finalize: close buffered synthesis session");
            controller.finalizeBufferedSession(session);
            finalized = true;
        }

        if (!finalized) throw new IOException("Native buffered synthesis session was not finalized");
        stage(listener, "PCM validation: verify 22050 Hz PCM16 payload");
        byte[] result = pcm.toByteArray();
        if (result.length == 0 || (result.length & 1) != 0) {
            throw new IOException("Native engine returned invalid PCM16 output");
        }
        return result;
    }

    private static void stage(StageListener listener, String value) {
        if (listener != null) listener.onStage(value);
    }
}
