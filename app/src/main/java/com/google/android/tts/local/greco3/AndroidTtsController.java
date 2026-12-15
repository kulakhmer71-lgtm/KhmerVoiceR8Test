package com.google.android.tts.local.greco3;

import android.content.Context;
import android.os.Build;
import android.util.Log;
import com.google.speech.tts.engine.AbstractTtsController;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.Arrays;

/**
 * Android implementation of the legacy controller's library/logging hooks.
 * Chooses the NEON variant only on 32-bit ARM CPUs that advertise NEON.
 */
public final class AndroidTtsController extends AbstractTtsController {
    private static final String TAG = "AndroidTtsController";
    private final Context context;
    private boolean loaded;

    public AndroidTtsController(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public synchronized boolean loadJni() {
        if (loaded) return true;
        String abi = Build.CPU_ABI;
        if (!"armeabi-v7a".equals(abi)) {
            logError("tts", "Legacy engine supports ARM32 only; runtime ABI is " + abi);
            return false;
        }
        String library = hasNeon() ? "tts_android_neon" : "tts_android";
        try {
            System.loadLibrary(library);
            loaded = true;
            logInfo("tts", "Loaded " + library);
            return true;
        } catch (LinkageError | SecurityException error) {
            logError("tts", "Unable to load " + library + ": " + error.getMessage());
            return false;
        }
    }

    private boolean hasNeon() {
        try (BufferedReader reader = new BufferedReader(new FileReader("/proc/cpuinfo"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int colon = line.indexOf(':');
                if (colon > 0 && "Features".equals(line.substring(0, colon).trim())) {
                    return Arrays.asList(line.substring(colon + 1).trim().split("\\s+"))
                            .contains("neon");
                }
            }
        } catch (IOException ignored) {
            // Baseline ARM32 library is the safe fallback.
        }
        return false;
    }

    @Override public void logError(String origin, String message) {
        Log.e(TAG + "-" + origin, message);
    }

    @Override public void logInfo(String origin, String message) {
        Log.i(TAG + "-" + origin, message);
    }
}
