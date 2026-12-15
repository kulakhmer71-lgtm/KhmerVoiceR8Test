package com.kula.khmervoicer8;

import android.content.Context;
import com.google.android.tts.local.greco3.AndroidTtsController;
import java.io.File;

/**
 * KHM R8 bootstrap for the recovered Khmer Voice 6.5 ARM32 engine.
 *
 * The R8 archive supplies voice/model resources; the legacy controller supplies
 * the synthesis runtime. Readiness here means that the model is valid and the
 * legacy controller accepted the R8 pipeline. Actual PCM output is checked
 * separately on every synthesis request.
 */
final class KhmerR8Runtime {
    static final String VOICE_ID = "km-kh-x-khm";
    static final String VOICE_FOLDER = "km-kh-x-khm_8";
    private static AndroidTtsController controller;
    private static File voiceDirectory;
    private static boolean initialized;
    private static String lastError = "Not initialized";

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

    static synchronized Status inspect(Context context) {
        File voice = new File(new File(context.getFilesDir(), "voice"), VOICE_FOLDER);
        String problem = validateModel(voice);
        if (problem != null) {
            initialized = false;
            lastError = problem;
            return new Status(false, false, false, "KHM R8 model invalid or incomplete: " + problem);
        }
        try {
            if (controller == null) controller = new AndroidTtsController(context);
            if (!controller.loadJni()) {
                initialized = false;
                lastError = "Khmer Voice 6.5 native library unavailable; this engine requires a 32-bit ARM process.";
                return new Status(true, false, false, lastError);
            }
            File hmm = new File(voice, "hmm");
            File pipeline = new File(hmm, "pipeline");
            if (!controller.isInitialized()
                    && !controller.init(pipeline.getAbsolutePath(), hmm.getAbsolutePath())) {
                initialized = false;
                lastError = "Khmer Voice 6.5 rejected the KHM R8 pipeline/project directory.";
                return new Status(true, true, false, lastError);
            }
            voiceDirectory = voice;
            initialized = true;
            lastError = "KHM R8 pipeline accepted by the legacy ARM32 controller; real Khmer PCM still requires a phrase test.";
            return new Status(true, true, true, lastError);
        } catch (RuntimeException | LinkageError error) {
            initialized = false;
            lastError = error.getClass().getSimpleName() + ": " + error.getMessage();
            return new Status(true, false, false, "Legacy engine initialization failed: " + lastError);
        }
    }

    static synchronized boolean isAvailable(Context context) {
        return inspect(context).ready;
    }

    static synchronized byte[] synthesize(String text, Context context) {
        if (text == null || text.trim().isEmpty()) return null;
        Status status = inspect(context);
        if (!status.ready || controller == null || voiceDirectory == null) return null;
        try {
            return LegacyTtsSynthesizer.synthesize(
                    controller, new File(voiceDirectory, "hmm"), text);
        } catch (Exception | LinkageError error) {
            lastError = "Khmer synthesis failed: " + error.getClass().getSimpleName()
                    + ": " + error.getMessage();
            return null;
        }
    }

    static synchronized String lastError() {
        return lastError;
    }

    static synchronized void stop() {
        // The recovered JNI API exposes buffered-session finalization but no
        // independently verified cancellation entry point. Do not call a
        // guessed native symbol; the synthesizer finalizes its active session.
    }

    static synchronized void close() {
        if (controller != null) {
            controller.close();
            controller = null;
        }
        initialized = false;
        voiceDirectory = null;
    }

    private static String validateModel(File voice) {
        if (!voice.isDirectory()) return "voice directory missing";
        if (!VoicePackageInstaller.isKhmR8Metadata(new File(voice, "voice_metadata"))) {
            return "voice_metadata is not km-kh-x-khm revision 8 (km-KH)";
        }
        File hmm = new File(voice, "hmm");
        if (!hmm.isDirectory()) return "hmm model directory missing";
        String[] required = {
            "voice_metadata", "project_hq", "pipeline", "phonology.pb", "phonology.cfg",
            "engine_config_km_kh.pb", "phoneme_hmm.params", "compile_hmm_phoneme.cfg",
            "engine_hmm_22050_vocaine-embedded_mcep.cfg",
            "greco_hmm_voice_km_kh_khm_android_22050_phoneme_mcep_swop_ap_msd_bin_8bit.voice",
            "g2p_m3_syls0_stress0_km-KH.fst", "compressed_lexicon_km_kh.blex",
            "rewrite_android.far", "tokenize_and_classify_android.far",
            "verbalize_android.far", "km_verbalize_spec.pb", "textnorm_params.pb"
        };
        for (String name : required) {
            File file = new File(hmm, name);
            if (!file.isFile() || file.length() == 0) return "missing or empty hmm/" + name;
        }
        return null;
    }
}
