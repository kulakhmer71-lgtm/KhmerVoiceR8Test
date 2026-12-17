package com.kula.khmervoicer8;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.util.Locale;

/**
 * Clean-room KHM R8 native runtime bridge.
 *
 * IMPORTANT: This class deliberately does not reference the old Khmer Voice
 * 6.5 AndroidTtsController or its protobuf session protocol. KHM R8 uses a
 * different FLINT-HMM/Phonetic Arts asset pipeline. The native backend remains
 * unavailable until its model decoder, G2P/grammar readers and vocoder pass
 * real-asset and PCM tests.
 */
final class KhmerR8Runtime {
    static final String VOICE_ID = "km-kh-x-khm";
    static final String VOICE_FOLDER = "km-kh-x-khm_8";
    private static final String TAG = "KhmerR8Runtime";

    private static volatile String lastError =
            "KHM R8 clean-room native backend has not been initialized.";
    private static volatile boolean nativeLoaded;

    static {
        try {
            System.loadLibrary("khmer_tts_runtime");
            nativeLoaded = true;
        } catch (UnsatisfiedLinkError error) {
            nativeLoaded = false;
            lastError = "KHM R8 native runtime library unavailable: " + error.getMessage();
            Log.e(TAG, lastError, error);
        }
    }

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

    static Status inspect(Context context) {
        File voice = voiceDirectory(context);
        String problem = validateModel(voice);
        if (problem != null) {
            return new Status(false, nativeLoaded, false,
                    "KHM R8 model invalid or incomplete: " + problem);
        }
        if (!nativeLoaded) return new Status(true, false, false, lastError);
        String backend = inspectNative(voice);
        return new Status(true, true, false, backend);
    }

    static boolean hasValidModelFiles(Context context) {
        return validateModel(voiceDirectory(context)) == null;
    }

    static Locale voiceLocale(Context context) {
        return Locale.forLanguageTag("km-KH");
    }

    static String voiceId(Context context) {
        File metadata = new File(voiceDirectory(context), "voice_metadata");
        String id = VoicePackageInstaller.readVoiceId(metadata);
        return id == null ? VOICE_ID : id;
    }

    static boolean isAvailable(Context context) {
        File voice = voiceDirectory(context);
        String problem = validateModel(voice);
        if (problem != null) {
            lastError = "KHM R8 model invalid: " + problem;
            return false;
        }
        if (!nativeLoaded) return false;
        try {
            boolean ready = nativeIsReady(voice.getAbsolutePath());
            if (!ready) lastError = nativeBackendStatus();
            else lastError = "";
            return ready;
        } catch (UnsatisfiedLinkError error) {
            lastError = "KHM R8 native backend call failed: " + error.getMessage();
            Log.e(TAG, lastError, error);
            return false;
        }
    }

    interface PcmConsumer {
        boolean onPcm(byte[] pcm);
    }

    /**
     * Calls only the clean-room JNI backend. No legacy 6.5 controller,
     * protobuf request, or legacy PCM response handling is permitted here.
     */
    static boolean synthesizeStreaming(String text, Context context,
            float speechRateFactor, float pitchFactor, PcmConsumer consumer) {
        if (text == null || text.trim().isEmpty() || consumer == null) return false;
        if (!isAvailable(context)) return false;
        byte[] pcm = synthesize(text, context);
        if (pcm == null || pcm.length == 0 || (pcm.length & 1) != 0) {
            lastError = "KHM R8 native backend returned no valid PCM16 audio.";
            return false;
        }
        final int chunkSize = 4096;
        for (int offset = 0; offset < pcm.length; offset += chunkSize) {
            int count = Math.min(chunkSize, pcm.length - offset);
            byte[] chunk = new byte[count];
            System.arraycopy(pcm, offset, chunk, 0, count);
            if (!consumer.onPcm(chunk)) return false;
        }
        return true;
    }

    static byte[] synthesize(String text, Context context) {
        if (text == null || text.trim().isEmpty() || !isAvailable(context)) return null;
        try {
            byte[] pcm = nativeSynthesize(text, voiceDirectory(context).getAbsolutePath());
            if (pcm == null || pcm.length == 0 || (pcm.length & 1) != 0) {
                lastError = "KHM R8 backend generated no valid PCM16 output.";
                return null;
            }
            lastError = "";
            return pcm;
        } catch (UnsatisfiedLinkError error) {
            lastError = "KHM R8 native synthesis entry point unavailable: " + error.getMessage();
            Log.e(TAG, lastError, error);
            return null;
        }
    }

    static int pauseAfterSentenceMs(String sentence) {
        if (sentence == null || sentence.trim().isEmpty()) return 100;
        String value = sentence.trim();
        char last = value.charAt(value.length() - 1);
        if (last == '។' || last == '៕' || last == '.' || last == '!' || last == '?'
                || last == '…') return 260;
        if (last == ';' || last == ':' || last == '៖') return 180;
        if (last == ',' || last == '،') return 120;
        return 100;
    }

    static String lastError() {
        return lastError;
    }

    static void stop() {
        if (!nativeLoaded) return;
        try { nativeStop(); } catch (UnsatisfiedLinkError ignored) {}
    }

    static void close() {
        stop();
    }

    private static File voiceDirectory(Context context) {
        return new File(new File(context.getFilesDir(), "voice"), VOICE_FOLDER);
    }

    private static String inspectNative(File voice) {
        try {
            nativeIsReady(voice.getAbsolutePath());
            return nativeBackendStatus();
        } catch (UnsatisfiedLinkError error) {
            lastError = "KHM R8 native inspection failed: " + error.getMessage();
            return lastError;
        }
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

    private static native boolean nativeIsReady(String voiceDirectory);
    private static native String nativeBackendStatus();
    private static native byte[] nativeSynthesize(String text, String voiceDirectory);
    private static native void nativeStop();
}
