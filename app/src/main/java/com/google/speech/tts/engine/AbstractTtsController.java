package com.google.speech.tts.engine;

/**
 * JNI compatibility boundary recovered from the user-provided
 * "សំឡេងខ្មែរ 6,5" APK's classes.dex.
 *
 * This class intentionally mirrors the original JNI owner name and exact
 * native signatures so the original ARM32 libtts_android*.so exports resolve.
 * It accepts serialized protobuf payloads; it does not invent their schema.
 *
 * The original APK's protobuf message types are obfuscated in DEX. Callers
 * must provide the exact serialized SynthesisRequest and
 * SynthesisEngineSpecificRequest messages before synthesis can be used.
 */
public final class AbstractTtsController implements AutoCloseable {
    private static final String LIBRARY = "tts_android";

    static {
        System.loadLibrary(LIBRARY);
    }

    private long nativeHandle;
    private boolean initialized;

    public AbstractTtsController() {
        nativeHandle = jniConstruct();
        if (nativeHandle == 0L) {
            throw new IllegalStateException("Legacy TTS native controller construction failed");
        }
    }

    /**
     * The original controller reads the pipeline and project files as UTF-8
     * text before passing their contents to jniInit(handle, pipeline, project).
     */
    public synchronized boolean initialize(String pipelineText, String projectText) {
        ensureOpen();
        if (pipelineText == null || projectText == null) {
            throw new IllegalArgumentException("Pipeline and project text are required");
        }
        initialized = jniInit(nativeHandle, pipelineText, projectText);
        return initialized;
    }

    /**
     * Both arguments must be serialized protobuf messages in the exact order
     * used by the original controller: SynthesisRequest, then
     * SynthesisEngineSpecificRequest.
     *
     * @return native buffered-session handle, or 0 when initialization fails.
     */
    public synchronized long setupBuffered(byte[] synthesisRequest,
                                            byte[] engineSpecificRequest) {
        ensureInitialized();
        if (synthesisRequest == null || engineSpecificRequest == null) {
            throw new IllegalArgumentException("Both serialized protobuf messages are required");
        }
        return jniSyncSetupBuffered(nativeHandle, synthesisRequest, engineSpecificRequest);
    }

    /** Returns serialized response protobuf bytes for the given native session. */
    public synchronized byte[] readBuffered(long sessionHandle) {
        ensureInitialized();
        if (sessionHandle == 0L) throw new IllegalArgumentException("Invalid session handle");
        return jniSyncReadBuffered(nativeHandle, sessionHandle);
    }

    public synchronized void finalizeBuffered(long sessionHandle) {
        ensureOpen();
        if (sessionHandle != 0L) jniSyncFinalizeBuffered(sessionHandle);
    }

    @Override
    public synchronized void close() {
        if (nativeHandle != 0L) {
            jniDelete(nativeHandle);
            nativeHandle = 0L;
            initialized = false;
        }
    }

    private void ensureOpen() {
        if (nativeHandle == 0L) throw new IllegalStateException("Controller is closed");
    }

    private void ensureInitialized() {
        ensureOpen();
        if (!initialized) throw new IllegalStateException("Controller is not initialized");
    }

    // Exact signatures recovered from AbstractTtsController in classes.dex.
    private static native long jniConstruct();
    private static native void jniDelete(long handle);
    private static native boolean jniInit(long handle, String pipelineText, String projectText);
    private static native long jniSyncSetupBuffered(long handle,
                                                    byte[] synthesisRequest,
                                                    byte[] engineSpecificRequest);
    private static native byte[] jniSyncReadBuffered(long handle, long sessionHandle);
    private static native void jniSyncFinalizeBuffered(long sessionHandle);
}
