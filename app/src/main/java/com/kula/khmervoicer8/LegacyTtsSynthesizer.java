package com.kula.khmervoicer8;

import com.google.android.tts.local.greco3.AndroidTtsController;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

/** Experimental bridge from KHM R8 project files to the recovered ARM32 controller. */
final class LegacyTtsSynthesizer {
    private static final int EXPECTED_SAMPLE_RATE = 22050;
    private static final int MAX_RESPONSE_CHUNKS = 10000;

    private LegacyTtsSynthesizer() {}

    static byte[] synthesize(AndroidTtsController controller, File projectDirectory,
                             String text) throws IOException {
        if (controller == null || projectDirectory == null || text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Controller, project directory and text are required");
        }
        File pipeline = new File(projectDirectory, "pipeline");
        if (!pipeline.isFile() || pipeline.length() == 0) {
            throw new IOException("KHM R8 pipeline file is missing or empty");
        }
        if (!controller.isInitialized()
                && !controller.init(pipeline.getAbsolutePath(), projectDirectory.getAbsolutePath())) {
            throw new IOException("Legacy native engine rejected KHM R8 pipeline/project");
        }

        long session = controller.initBufferedSession(
                LegacySynthesisProto.textRequest(text),
                LegacySynthesisProto.engineRequest22050Hz());
        if (session == 0L) throw new IOException("Native buffered synthesis session could not start");

        ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        boolean receivedAudio = false;
        try {
            for (int i = 0; i < MAX_RESPONSE_CHUNKS; i++) {
                byte[] raw = controller.readBuffered(session);
                if (raw == null) throw new IOException("Native engine returned a null response");
                LegacySynthesisProto.Response response = LegacySynthesisProto.decodeResponse(raw);
                if (response.status == null) throw new IOException("Native response has no completion status");
                if (response.status == 0) break;
                if (response.pcm != null && response.pcm.length > 0) {
                    if (response.sampleRate == null || response.sampleRate != EXPECTED_SAMPLE_RATE) {
                        throw new IOException("Unexpected PCM sample rate: " + response.sampleRate);
                    }
                    if ((response.pcm.length & 1) != 0) throw new IOException("PCM16 chunk has odd byte length");
                    pcm.write(response.pcm);
                    receivedAudio = true;
                }
                if (i == MAX_RESPONSE_CHUNKS - 1) {
                    throw new IOException("Native engine exceeded the response chunk limit");
                }
            }
        } finally {
            controller.finalizeBufferedSession(session);
        }
        byte[] result = pcm.toByteArray();
        if (!receivedAudio || result.length == 0) {
            throw new IOException("Native engine completed without producing PCM audio");
        }
        return result;
    }
}
