package com.google.android.tts.local.greco3;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Build;
import android.os.Process;
import android.util.Log;
import com.google.speech.tts.engine.AbstractTtsController;
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.Arrays;

/**
 * Android implementation of the legacy controller's library/logging hooks.
 * Loads the original Khmer Voice 6.5 ARM32 library only in a 32-bit ARM process.
 */
public final class AndroidTtsController extends AbstractTtsController {
    private static final String TAG = "AndroidTtsController";
    private final Context context;
    // JNI field contract recovered from the original Khmer Voice 6.5 engine.
    // Native initialization looks up this exact instance field by name and type.
    public final AssetManager mAssetManager;
    private boolean loaded;

    public AndroidTtsController(Context context) {
        this.context = context.getApplicationContext();
        this.mAssetManager = this.context.getAssets();
    }

    @Override public synchronized boolean loadJni() {
        if (loaded) return true;
        if (Process.is64Bit()) {
            logError("tts", "Legacy Khmer Voice 6.5 engine is ARM32-only; current app process is 64-bit.");
            return false;
        }
        boolean hasArm32Abi = false;
        for (String abi : Build.SUPPORTED_32_BIT_ABIS) {
            if ("armeabi-v7a".equals(abi)) {
                hasArm32Abi = true;
                break;
            }
        }
        if (!hasArm32Abi) {
            logError("tts", "This Android system does not advertise armeabi-v7a 32-bit support.");
            return false;
        }

        String library = hasNeon() ? "tts_android_neon" : "tts_android";
        try {
            System.loadLibrary(library);
            loaded = true;
            logInfo("tts", "Loaded " + library + " in 32-bit ARM process");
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
