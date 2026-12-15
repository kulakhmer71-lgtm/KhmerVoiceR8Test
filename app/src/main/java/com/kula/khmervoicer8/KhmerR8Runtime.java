package com.kula.khmervoicer8;

import android.content.Context;
import java.io.File;

/**
 * Safe KHM R8 resource checker.
 *
 * The recovered Khmer Voice 6.5 ARM32 JNI controller is experimental and has
 * not passed a real device synthesis test. Do not construct or call it from the
 * main app process: a native crash cannot be caught by Java exception handlers.
 * Keep the UI responsive and report the engine as unavailable until the JNI
 * request/response ABI and R8 model compatibility are verified.
 */
final class KhmerR8Runtime {
    static final String VOICE_ID = "km-kh-x-khm";
    static final String VOICE_FOLDER = "km-kh-x-khm_8";

    private static final String NOT_READY =
            "KHM R8 voice data is present, but the experimental Khmer Voice 6.5 "
            + "native synthesis bridge is disabled to prevent an app crash. "
            + "Real Khmer PCM synthesis is not yet verified.";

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
            return new Status(false, false, false,
                    "KHM R8 model invalid or incomplete: " + problem);
        }
        // Deliberately do not load the recovered ARM32 JNI library or invoke
        // jniConstruct/jniInit/jniSyncSetupBuffered from the app process.
        return new Status(true, false, false, NOT_READY);
    }

    static synchronized boolean isAvailable(Context context) {
        return false;
    }

    static synchronized byte[] synthesize(String text, Context context) {
        // Synthesis stays disabled until the native bridge is verified.
        return null;
    }

    static synchronized String lastError() {
        return NOT_READY;
    }

    static synchronized void stop() {
        // No native synthesis session is started in this safe diagnostic build.
    }

    static synchronized void close() {
        // No native controller is created in this safe diagnostic build.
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
