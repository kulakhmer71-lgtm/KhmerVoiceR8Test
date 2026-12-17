package com.google.speech.tts.engine;

import java.io.File;

/**
 * JNI boundary matching the original Khmer Voice 6.5 native library.
 * The legacy jniInit implementation calls GetStringUTFChars for both path
 * arguments, so the Java descriptor must remain (long, String, String).
 */
public abstract class AbstractTtsController implements AutoCloseable {
    public static final int PIPELINE_BUFFER_INITIAL_SIZE = 32768;
    public long controllerRef_;
    public boolean isInitialized_ = false;

    private native long jniConstruct();
    private native void jniDelete(long handle);
    private native boolean jniInit(long handle, String pipelineFile, String projectDirectory);
    private native void jniSyncFinalizeBuffered(long sessionHandle);
    private native byte[] jniSyncReadBuffered(long handle, long sessionHandle);
    private native long jniSyncSetupBuffered(long handle, byte[] synthesisRequest,
                                             byte[] engineSpecificRequest);

    public abstract boolean loadJni();
    public abstract void logError(String origin, String message);
    public abstract void logInfo(String origin, String message);

    public synchronized boolean init(String pipelineFile, String projectDirectory) {
        if (pipelineFile == null || projectDirectory == null) return false;
        File pipeline = new File(pipelineFile);
        if (!pipeline.isFile() || pipeline.length() == 0) {
            logError("tts", "Pipeline file is missing or empty: " + pipelineFile);
            return false;
        }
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
            // Pass the file path, not its bytes: the original native method
            // uses GetStringUTFChars on this argument.
            isInitialized_ = jniInit(controllerRef_, pipelineFile, projectDirectory);
            if (!isInitialized_) logError("tts", "Native engine rejected pipeline/project");
            return isInitialized_;
        } catch (RuntimeException | LinkageError error) {
            logError("tts", "Pipeline initialization failed: " + error.getMessage());
            return false;
        }
    }

    public boolean isInitialized() {
        return isInitialized_;
    }

    /** The two byte arrays are the original serialized protobuf requests. */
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
}
