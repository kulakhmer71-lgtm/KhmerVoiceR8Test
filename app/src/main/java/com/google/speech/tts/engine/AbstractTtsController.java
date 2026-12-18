package com.google.speech.tts.engine;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Recovered legacy JNI boundary for the ARM32 Khmer Voice 6.5 reference engine.
 * The inspected 39 MB ARM64 candidate exports the same six JNI symbol names,
 * but its Java-side signatures, native field lookups, initialization contract,
 * and KHM R8 model compatibility have not been verified. Do not load it until
 * a runtime probe proves this complete contract. Protobuf encoding remains
 * separate until the original message graph is fully verified.
 */
public abstract class AbstractTtsController implements AutoCloseable {
    public static final int PIPELINE_BUFFER_INITIAL_SIZE = 32768;
    public long controllerRef_;
    public boolean isInitialized_ = false;

    private native long jniConstruct();
    private native void jniDelete(long handle);
    private native boolean jniInit(long handle, String pipeline, String projectDirectory);
    private native void jniSyncFinalizeBuffered(long sessionHandle);
    private native byte[] jniSyncReadBuffered(long handle, long sessionHandle);
    private native long jniSyncSetupBuffered(long handle, byte[] synthesisRequest,
                                             byte[] engineSpecificRequest);

    public abstract boolean loadJni();
    public abstract void logError(String origin, String message);
    public abstract void logInfo(String origin, String message);

    public synchronized boolean init(String pipelineFile, String projectDirectory) {
        try (InputStream input = new FileInputStream(pipelineFile)) {
            return init(input, projectDirectory);
        } catch (IOException error) {
            logError("tts", "Unable to read pipeline file: " + error.getMessage());
            return false;
        }
    }

    public synchronized boolean init(InputStream pipelineInput, String projectDirectory) {
        if (pipelineInput == null || projectDirectory == null) return false;
        if (!loadJni()) {
            logError("tts", "Failed to load the TTS JNI library for this process ABI");
            return false;
        }
        if (controllerRef_ != 0L) delete();
        controllerRef_ = jniConstruct();
        if (controllerRef_ == 0L) {
            logError("tts", "Native controller construction returned zero");
            return false;
        }
        try {
            isInitialized_ = jniInit(controllerRef_, readUtf8(pipelineInput), projectDirectory);
            if (!isInitialized_) logError("tts", "Native engine rejected pipeline/project");
            return isInitialized_;
        } catch (IOException | RuntimeException error) {
            logError("tts", "Pipeline initialization failed: " + error.getMessage());
            return false;
        }
    }

    public boolean isInitialized() {
        return isInitialized_;
    }

    /** The two byte arrays must be the original serialized protobuf messages. */
    public synchronized long initBufferedSession(byte[] synthesisRequest,
                                                 byte[] engineSpecificRequest) {
        if (!isInitialized_ || controllerRef_ == 0L) {
            logError("tts", "Buffered synthesis requested before initialization");
            return 0L;
        }
        if (synthesisRequest == null || engineSpecificRequest == null) {
            throw new IllegalArgumentException("Both protobuf request payloads are required");
        }
        return jniSyncSetupBuffered(controllerRef_, synthesisRequest, engineSpecificRequest);
    }

    public synchronized byte[] readBuffered(long sessionHandle) {
        if (!isInitialized_ || controllerRef_ == 0L || sessionHandle == 0L) return null;
        return jniSyncReadBuffered(controllerRef_, sessionHandle);
    }

    public synchronized void finalizeBufferedSession(long sessionHandle) {
        if (controllerRef_ != 0L && sessionHandle != 0L) {
            jniSyncFinalizeBuffered(sessionHandle);
        }
    }

    public synchronized void delete() {
        if (controllerRef_ != 0L) {
            jniDelete(controllerRef_);
            controllerRef_ = 0L;
        }
        isInitialized_ = false;
    }

    @Override public void close() {
        delete();
    }

    private static String readUtf8(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream(PIPELINE_BUFFER_INITIAL_SIZE);
        byte[] buffer = new byte[2048];
        int count;
        while ((count = input.read(buffer)) > 0) output.write(buffer, 0, count);
        return output.toString("UTF-8");
    }
}
