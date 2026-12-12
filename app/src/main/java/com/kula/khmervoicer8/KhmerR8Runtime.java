package com.kula.khmervoicer8;

import java.io.File;

/**
 * Narrow adapter for a future compatible Khmer R8 synthesis runtime.
 * No proprietary Google library is bundled or loaded by this project.
 */
final class KhmerR8Runtime {
    private static boolean loadAttempted;
    private static boolean loaded;

    private KhmerR8Runtime() {}

    static synchronized boolean isAvailable(File appFilesDir) {
        if (!loadAttempted) {
            loadAttempted = true;
            try {
                System.loadLibrary("khmer_tts_runtime");
                loaded = true;
            } catch (UnsatisfiedLinkError | SecurityException unavailable) {
                loaded = false;
            }
        }
        File voice = new File(appFilesDir, "voice/km-kh-x-khm_8");
        return loaded && voice.isDirectory() && new File(voice, "voice_metadata").isFile();
    }

    static byte[] synthesize(String text, File voiceDirectory) {
        if (!loaded || text == null || text.trim().isEmpty()) return null;
        return nativeSynthesize(text, voiceDirectory.getAbsolutePath());
    }

    static void stop() {
        if (loaded) nativeStop();
    }

    private static native byte[] nativeSynthesize(String text, String voiceDirectory);
    private static native void nativeStop();
}
