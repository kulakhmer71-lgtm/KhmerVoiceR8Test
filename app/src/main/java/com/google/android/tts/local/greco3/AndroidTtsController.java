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
 * Android selects the matching ABI library from jniLibs for this process.
 */
public final class AndroidTtsController extends AbstractTtsController {
    private static final String TAG = "AndroidTtsController";
    private final Context context;
    // JNI field contract recovered from the original Khmer Voice 6.5 engine.
    // Native initialization looks up this exact instance field by name and type.
    public final AssetManager mAssetManager;
    // Retain the descriptive alias for Java callers; JNI resolves mAssetManager.
    public final AssetManager assetManager;
    private boolean loaded;

    public AndroidTtsController(Context context) {
        this.context = context.getApplicationContext();
        this.mAssetManager = this.context.getAssets();
        this.assetManager = this.mAssetManager;
    }

    @Override public synchronized boolean loadJni() {
        if (loaded) return true;

        final boolean is64Bit = Process.is64Bit();
        final String library;
        if (is64Bit) {
            // The inspected ~39 MB ARM64 candidate exports the six expected
            // AbstractTtsController JNI symbol names. Symbol presence alone
            // does not prove JNI signatures, field contracts, initialization,
            // or KHM R8 model compatibility. Keep it disabled until those
            // runtime behaviors and real Khmer PCM output are verified.
            boolean hasArm64Abi = false;
            for (String abi : Build.SUPPORTED_64_BIT_ABIS) {
                if ("arm64-v8a".equals(abi)) {
                    hasArm64Abi = true;
                    break;
                }
            }
            if (!hasArm64Abi) {
                logError("tts", "64-bit process does not advertise arm64-v8a support.");
            } else {
                logError("tts", "ARM64 candidate JNI names are present, but runtime and KHM R8 compatibility are unverified; refusing to load.");
            }
            return false;
        } else {
            boolean hasArm32Abi = false;
            for (String abi : Build.SUPPORTED_32_BIT_ABIS) {
                if ("armeabi-v7a".equals(abi)) {
                    hasArm32Abi = true;
                    break;
                }
            }
            if (!hasArm32Abi) {
                logError("tts", "32-bit process does not advertise armeabi-v7a support.");
                return false;
            }
            library = hasNeon() ? "tts_android_neon" : "tts_android";
        }

        try {
            System.loadLibrary(library);
            loaded = true;
            logInfo("tts", "Loaded " + library + " in "
                    + (is64Bit ? "64-bit arm64-v8a" : "32-bit armeabi-v7a")
                    + " process");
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
