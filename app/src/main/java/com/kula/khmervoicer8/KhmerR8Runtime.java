package com.kula.khmervoicer8;

import android.content.Context;
import com.google.android.tts.local.greco3.AndroidTtsController;
import java.io.File;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.text.BreakIterator;
import java.util.Locale;
import android.util.Log;

/**
 * KHM R8 runtime bridge shared by Android's TextToSpeechService.
 * The controller is initialized and used in the dedicated TTS service process.
 */
final class KhmerR8Runtime {
    static final String VOICE_ID = "km-kh-x-khm";
    static final String VOICE_FOLDER = "km-kh-x-khm_8";
    private static final int SAMPLE_RATE = 22050;

    private static volatile AndroidTtsController controller;
    private static volatile String lastError = "KHM R8 runtime has not been initialized.";
    private static volatile boolean ready;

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
        File voice = new File(new File(context.getFilesDir(), "voice"), VOICE_FOLDER);
        String problem = validateModel(voice);
        if (problem != null) {
            ready = false;
            lastError = "KHM R8 model invalid or incomplete: " + problem;
            return new Status(false, false, false, lastError);
        }
        boolean ok = initialize(context, voice);
        return new Status(true, ok, ok, ok
                ? "KHM R8 native synthesis bridge initialized for Android TTS."
                : lastError);
    }

    static boolean isAvailable(Context context) {
        if (ready && controller != null && controller.isInitialized()) return true;
        File voice = new File(new File(context.getFilesDir(), "voice"), VOICE_FOLDER);
        if (validateModel(voice) != null) return false;
        return initialize(context, voice);
    }

    private static synchronized boolean initialize(Context context, File voice) {
        if (ready && controller != null && controller.isInitialized()) return true;
        try {
            File hmm = new File(voice, "hmm");
            File pipeline = new File(hmm, "pipeline");
            if (!pipeline.isFile() || pipeline.length() == 0) {
                throw new IOException("KHM R8 hmm/pipeline is missing");
            }
            AndroidTtsController candidate = controller;
            if (candidate == null) {
                candidate = new AndroidTtsController(context.getApplicationContext());
                controller = candidate;
            }
            if (!candidate.isInitialized()
                    && !candidate.init(pipeline.getAbsolutePath(), hmm.getAbsolutePath())) {
                throw new IOException("Khmer Voice 6.5 native engine rejected the KHM R8 pipeline");
            }
            ready = candidate.isInitialized();
            if (!ready) throw new IOException("Native controller did not enter initialized state");
            lastError = "";
            return true;
        } catch (Throwable error) {
            ready = false;
            lastError = "KHM R8 initialization failed: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage());
            return false;
        }
    }

    static byte[] synthesize(String text, Context context) {
        if (text == null || text.trim().isEmpty()) return null;
        if (!isAvailable(context)) return null;
        AndroidTtsController active = controller;
        try {
            File hmm = new File(new File(new File(context.getFilesDir(), "voice"),
                    VOICE_FOLDER), "hmm");
            // Keep each native request modest. Long paragraphs can exceed the
            // legacy engine's comfortable request window and cause audible
            // pauses/failures. Join consecutive PCM pieces before playback.
            List<String> pieces = splitForNativeSynthesis(text, 160);
            ByteArrayOutputStream joined = new ByteArrayOutputStream();
            for (int i = 0; i < pieces.size(); i++) {
                byte[] part = LegacyTtsSynthesizer.synthesize(active, hmm,
                        pieces.get(i), null);
                if (part == null || part.length == 0 || (part.length & 1) != 0) {
                    throw new IOException("Native synthesis returned invalid PCM for text part "
                            + (i + 1) + "/" + pieces.size());
                }
                if (joined.size() + part.length > 16 * 1024 * 1024) {
                    throw new IOException("Combined PCM exceeded 16 MiB safety limit");
                }
                joined.write(part, 0, part.length);
            }
            return joined.toByteArray();
        } catch (IOException | RuntimeException error) {
            lastError = "KHM R8 synthesis failed: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage());
            Log.e("KhmerR8Runtime", lastError, error);
            return null;
        }
    }

    /**
     * Split long requests at Khmer line boundaries first, then Unicode grapheme
     * boundaries. Never split a Khmer base character from its combining marks.
     */
    private static List<String> splitForNativeSynthesis(String text, int maxChars) {
        List<String> pieces = new ArrayList<>();
        Locale khmer = Locale.forLanguageTag("km-KH");
        BreakIterator line = BreakIterator.getLineInstance(khmer);
        BreakIterator grapheme = BreakIterator.getCharacterInstance(khmer);
        line.setText(text);
        grapheme.setText(text);

        int start = 0;
        while (start < text.length()) {
            int target = Math.min(text.length(), start + maxChars);
            int end = target;
            if (target < text.length()) {
                int lineEnd = line.preceding(target + 1);
                int minimumUseful = start + Math.max(24, maxChars / 3);
                if (lineEnd > start && lineEnd >= minimumUseful) {
                    end = lineEnd;
                } else {
                    int graphemeEnd = grapheme.preceding(target + 1);
                    if (graphemeEnd > start) end = graphemeEnd;
                    else end = grapheme.following(start);
                }
            }
            if (end <= start || end > text.length()) {
                throw new IllegalStateException("Could not find a safe Unicode text boundary");
            }
            pieces.add(text.substring(start, end));
            start = end;
        }
        return pieces;
    }

    static String lastError() {
        return lastError;
    }

    static void stop() {
        // TextToSpeechService signals cancellation through SynthesisCallback.
        // Do not close the shared JNI controller while another request is active.
    }

    static synchronized void close() {
        AndroidTtsController active = controller;
        controller = null;
        ready = false;
        if (active != null) {
            try { active.close(); } catch (Throwable ignored) {}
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
}
