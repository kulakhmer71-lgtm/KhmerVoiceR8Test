package com.kula.khmervoicer8;

import java.io.File;
import java.util.Locale;

/**
 * Khmer R8 runtime bootstrap and model-package validator.
 *
 * The KHM R8 .zvoice is model data; it is not an executable synthesizer.
 * A native backend must implement the JNI contract below before this class
 * reports the Khmer engine as available. We deliberately do not fall back to
 * fabricated PCM or claim that merely loading an unrelated .so is sufficient.
 */
final class KhmerR8Runtime {
    static final String VOICE_ID = "km-kh-x-khm";
    static final String VOICE_FOLDER = "km-kh-x-khm_8";
    private static final String NATIVE_LIBRARY = "khmer_tts_runtime";
    private static volatile boolean loadAttempted;
    private static volatile boolean nativeLoaded;
    private static volatile String nativeLoadError = "Not checked";

    private KhmerR8Runtime() {}

    static final class Status {
        final boolean modelPresent;
        final boolean nativeLoaded;
        final boolean ready;
        final String detail;

        Status(boolean modelPresent, boolean nativeLoaded, boolean ready, String detail) {
            this.modelPresent = modelPresent;
            this.nativeLoaded = nativeLoaded;
            this.ready = ready;
            this.detail = detail;
        }
    }

    static Status inspect(File appFilesDir) {
        File voice = new File(new File(appFilesDir, "voice"), VOICE_FOLDER);
        String modelProblem = validateModel(voice);
        boolean modelPresent = modelProblem == null;
        loadNativeOnce();
        boolean backendReady = false;
        String backendStatus = "Native backend has not confirmed readiness.";
        if (modelPresent && nativeLoaded) {
            try {
                backendReady = nativeIsReady(voice.getAbsolutePath());
                backendStatus = nativeBackendStatus();
            } catch (UnsatisfiedLinkError | RuntimeException error) {
                nativeLoadError = "Native backend does not implement the Khmer R8 JNI contract: "
                        + error.getClass().getSimpleName();
                backendStatus = nativeLoadError;
            }
        }
        boolean ready = modelPresent && nativeLoaded && backendReady;
        String detail;
        if (!modelPresent) {
            detail = "KHM R8 model invalid or incomplete: " + modelProblem;
        } else if (!nativeLoaded) {
            detail = "KHM R8 model found; native synthesis backend is not installed: "
                    + nativeLoadError;
        } else if (!backendReady) {
            detail = backendStatus;
        } else {
            detail = "Native backend reports ready. Real speech output still requires device testing.";
        }
        return new Status(modelPresent, nativeLoaded, ready, detail);
    }

    static synchronized boolean isAvailable(File appFilesDir) {
        return inspect(appFilesDir).ready;
    }

    private static String validateModel(File voice) {
        if (!voice.isDirectory()) return "voice directory missing";
        File metadata = new File(voice, "voice_metadata");
        if (!VoicePackageInstaller.isKhmR8Metadata(metadata)) {
            return "voice_metadata is not km-kh-x-khm revision 8 (km-KH)";
        }
        File hmm = new File(voice, "hmm");
        if (!hmm.isDirectory()) return "hmm model directory missing";
        File[] files = hmm.listFiles();
        if (files == null || files.length == 0) return "hmm model directory is empty";
        boolean hasPipeline = false;
        for (File file : files) {
            if (file.isFile() && file.length() > 0
                    && file.getName().toLowerCase(Locale.ROOT).equals("pipeline")) {
                hasPipeline = true;
                break;
            }
        }
        if (!hasPipeline) return "HMM pipeline resource missing";
        return null;
    }

    private static void loadNativeOnce() {
        if (loadAttempted) return;
        synchronized (KhmerR8Runtime.class) {
            if (loadAttempted) return;
            try {
                System.loadLibrary(NATIVE_LIBRARY);
                nativeLoaded = true;
                nativeLoadError = "";
            } catch (UnsatisfiedLinkError | SecurityException error) {
                nativeLoaded = false;
                nativeLoadError = error.getClass().getSimpleName() + ": " + error.getMessage();
            } finally {
                loadAttempted = true;
            }
        }
    }

    static byte[] synthesize(String text, File voiceDirectory) {
        if (text == null || text.trim().isEmpty() || !nativeLoaded) return null;
        if (validateModel(voiceDirectory) != null) return null;
        try {
            return nativeSynthesize(text, voiceDirectory.getAbsolutePath());
        } catch (UnsatisfiedLinkError | RuntimeException error) {
            return null;
        }
    }

    static void stop() {
        if (nativeLoaded) {
            try { nativeStop(); } catch (UnsatisfiedLinkError ignored) {}
        }
    }

    private static native boolean nativeIsReady(String voiceDirectory);
    private static native String nativeBackendStatus();
    private static native byte[] nativeSynthesize(String text, String voiceDirectory);
    private static native void nativeStop();
}
