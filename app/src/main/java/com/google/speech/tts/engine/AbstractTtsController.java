package com.google.speech.tts.engine;

import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * JNI boundary kept ABI-compatible with the controller recovered from the
 * supplied Khmer Voice 6.5 APK. In particular, jniInit takes a Java String
 * containing UTF-8 pipeline text, not a byte[].
 */
public abstract class AbstractTtsController implements AutoCloseable {
    public static final String LOG_ORIGIN = "tts";
    public static final int PIPELINE_BUFFER_INITIAL_SIZE = 32768;
    public long controllerRef_;
    public boolean isInitialized_ = false;

    private native long jniConstruct();
    private native void jniDelete(long handle);
    private native boolean jniInit(long handle, String pipelineText, String projectDirectory);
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
            logError(LOG_ORIGIN, "Unable to read pipeline file: " + error.getMessage());
            return false;
        }
    }

    public synchronized boolean init(InputStream pipelineInput, String projectDirectory) {
        if (pipelineInput == null || projectDirectory == null) return false;
        if (!loadJni()) {
            logError(LOG_ORIGIN, "Failed to load the TTS JNI library for this process ABI");
            return false;
        }
        if (controllerRef_ != 0L) delete();
        controllerRef_ = jniConstruct();
        if (controllerRef_ == 0L) {
            logError(LOG_ORIGIN, "Native controller construction returned zero");
            return false;
        }
        try {
            String pipelineText = readFileToString(pipelineInput);
            isInitialized_ = jniInit(controllerRef_, pipelineText, projectDirectory);
            if (!isInitialized_) {
                logError(LOG_ORIGIN, "Native engine rejected pipeline/project");
                delete();
            }
            return isInitialized_;
        } catch (IOException | RuntimeException | LinkageError error) {
            logError(LOG_ORIGIN, "Pipeline initialization failed: " + error.getMessage());
            delete();
            return false;
        }
    }

    public boolean isInitialized() {
        return isInitialized_;
    }

    /** Serialized protobuf payloads expected by the original JNI session API. */
    public synchronized long initBufferedSession(byte[] synthesisRequest,
                                                  byte[] engineSpecificRequest) {
        if (!isInitialized_ || controllerRef_ == 0L) {
            logError(LOG_ORIGIN, "Buffered synthesis requested before initialization");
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

    private static String readFileToString(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream(PIPELINE_BUFFER_INITIAL_SIZE);
        byte[] buffer = new byte[2048];
        int count;
        while ((count = input.read(buffer)) > 0) output.write(buffer, 0, count);
        return new String(output.toByteArray(), "UTF-8");
    }
}
