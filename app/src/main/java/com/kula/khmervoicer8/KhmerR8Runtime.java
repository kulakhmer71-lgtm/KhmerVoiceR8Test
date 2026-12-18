package com.kula.khmervoicer8;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.text.BreakIterator;
import java.util.Locale;
import android.util.Log;
import java.util.concurrent.atomic.AtomicLong;

/**
 * KHM R8 runtime bridge shared by Android's TextToSpeechService.
 * The controller is initialized and used in the dedicated TTS service process.
 */
final class KhmerR8Runtime {
    static final String VOICE_ID = "km-kh-x-khm";
    static final String VOICE_FOLDER = "km-kh-x-khm_8";
    private static final int SAMPLE_RATE = 22050;

    private static volatile boolean nativeLibraryLoaded;
    private static volatile String lastError = "KHM R8 runtime has not been initialized.";
    private static volatile boolean ready;
    // The legacy JNI controller is not assumed to be thread-safe. Serialize
    // complete utterance sessions and use generations so stop() cannot be
    // accidentally cleared by a request that was waiting for the engine lock.
    private static final Object SYNTHESIS_LOCK = new Object();
    private static final AtomicLong STOP_GENERATION = new AtomicLong();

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

    /**
     * Main-screen status check must never load JNI. The legacy native engine
     * is initialized only inside the isolated TTS/probe process; loading it
     * from the Activity process can terminate the entire app if the ABI engine
     * faults during native initialization.
     */
    static Status inspect(Context context) {
        File voice = new File(new File(context.getFilesDir(), "voice"), VOICE_FOLDER);
        String problem = validateModel(voice);
        if (problem != null) {
            return new Status(false, false, false,
                    "KHM R8 model invalid or incomplete: " + problem);
        }
        return new Status(true, false, false,
                "KHM R8 data verified. Native JNI is intentionally deferred to "
                + "the isolated TTS/probe process until a speech test is requested.");
    }

    /** Validate installed voice metadata/resources without loading JNI.
     * Android voice discovery must stay side-effect-free like the original catalog.
     */
    static boolean hasValidModelFiles(Context context) {
        File voice = new File(new File(context.getFilesDir(), "voice"), VOICE_FOLDER);
        return validateModel(voice) == null;
    }

    /** This engine contains Khmer (Cambodia) only.
     * Never let a device locale or optional metadata value relabel it as another
     * language in Android's TTS voice catalogue.
     */
    static Locale voiceLocale(Context context) {
        return Locale.forLanguageTag("km-KH");
    }

    static String voiceId(Context context) {
        File metadata = new File(new File(new File(context.getFilesDir(), "voice"),
                VOICE_FOLDER), "voice_metadata");
        String id = VoicePackageInstaller.readVoiceId(metadata);
        return id == null ? VOICE_ID : id;
    }

    static boolean isAvailable(Context context) {
        if (ready && nativeLibraryLoaded) return true;
        File voice = new File(new File(context.getFilesDir(), "voice"), VOICE_FOLDER);
        if (validateModel(voice) != null) {
            lastError = "KHM R8 model validation failed before native initialization.";
            return false;
        }
        return initialize(voice);
    }

    /** Load only this project's ARM64 JNI runtime; never load the legacy PATTS library. */
    private static synchronized boolean initialize(File voice) {
        if (ready && nativeLibraryLoaded) return true;
        try {
            if (!nativeLibraryLoaded) {
                System.loadLibrary("khmer_tts_runtime");
                nativeLibraryLoaded = true;
            }
            String root = voice.getAbsolutePath();
            ready = nativeIsReady(root);
            String backend = nativeBackendStatus();
            lastError = ready ? "" : (backend == null || backend.isEmpty()
                    ? "KHM R8 native runtime is loaded, but its synthesis decoder is not ready."
                    : backend);
            return ready;
        } catch (UnsatisfiedLinkError error) {
            nativeLibraryLoaded = false;
            ready = false;
            lastError = "KHM R8 JNI load failed: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage());
            Log.e("KhmerR8Runtime", lastError, error);
            return false;
        } catch (Throwable error) {
            ready = false;
            lastError = "KHM R8 native initialization failed: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage());
            Log.e("KhmerR8Runtime", lastError, error);
            return false;
        }
    }

    private static native boolean nativeIsReady(String voiceDirectory);
    private static native String nativeBackendStatus();
    private static native byte[] nativeSynthesize(String text, String voiceDirectory);
    private static native void nativeStop();

    interface PcmConsumer {
        /** Return false when Android has stopped the current utterance or rejected audio. */
        boolean onPcm(byte[] pcm);
    }

    /**
     * Follow the original Khmer Voice 6.5 playback pattern: normalize/split into
     * sentence-sized requests, then forward each completed native PCM segment
     * immediately instead of waiting for the whole paragraph to synthesize.
     */
    /**
     * Mirrors Khmer Voice 6.5: split at locale sentence boundaries, create one
     * buffered native session per sentence, and forward every PCM response
     * immediately. Empty intermediate response messages do not discard later
     * sentences.
     */
    static boolean synthesizeStreaming(String text, Context context, float speechRateFactor,
                                       float pitchFactor, PcmConsumer consumer) {
        long generation = STOP_GENERATION.get();
        synchronized (SYNTHESIS_LOCK) {
            if (isStopped(generation)) return false;
            return synthesizeStreamingLocked(text, context, speechRateFactor,
                    pitchFactor, consumer, generation);
        }
    }

    private static boolean isStopped(long generation) {
        return STOP_GENERATION.get() != generation;
    }

    private static boolean synthesizeStreamingLocked(String text, Context context, float speechRateFactor,
                                       float pitchFactor, PcmConsumer consumer, long generation) {
        if (text == null || text.trim().isEmpty() || consumer == null) return false;
        if (isStopped(generation)) return false;
        if (!isAvailable(context)) return false;
        File voice = new File(new File(context.getFilesDir(), "voice"), VOICE_FOLDER);
        try {
            byte[] audio = nativeSynthesize(text, voice.getAbsolutePath());
            if (audio == null || audio.length == 0 || (audio.length & 1) != 0) {
                String backend = nativeBackendStatus();
                throw new IOException(backend == null || backend.isEmpty()
                        ? "Native KHM R8 runtime returned no valid PCM."
                        : backend);
            }
            final int outputChunk = 4096;
            for (int offset = 0; offset < audio.length; offset += outputChunk) {
                if (isStopped(generation)) return false;
                int count = Math.min(outputChunk, audio.length - offset);
                byte[] chunk = new byte[count];
                System.arraycopy(audio, offset, chunk, 0, count);
                if (!consumer.onPcm(chunk)) return false;
            }
            lastError = "";
            return true;
        } catch (IOException | RuntimeException error) {
            lastError = "KHM R8 native synthesis failed: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage());
            Log.e("KhmerR8Runtime", lastError, error);
            return false;
        } catch (UnsatisfiedLinkError error) {
            ready = false;
            lastError = "KHM R8 native synthesis JNI failed: " + error.getMessage();
            Log.e("KhmerR8Runtime", lastError, error);
            return false;
        }
    }

    static byte[] synthesize(String text, Context context) {
        if (text == null || text.trim().isEmpty() || !isAvailable(context)) return null;
        File voice = new File(new File(context.getFilesDir(), "voice"), VOICE_FOLDER);
        try {
            byte[] pcm = nativeSynthesize(text, voice.getAbsolutePath());
            if (pcm == null || pcm.length == 0 || (pcm.length & 1) != 0) {
                lastError = nativeBackendStatus();
                return null;
            }
            lastError = "";
            return pcm;
        } catch (Throwable error) {
            ready = false;
            lastError = "KHM R8 native synthesis failed: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage());
            Log.e("KhmerR8Runtime", lastError, error);
            return null;
        }
    }

    /** Choose a natural short pause from the punctuation at a sentence boundary. */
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

    /**
     * The original ati pipeline uses a locale-specific sentence BreakIterator
     * before calling the buffered JNI synthesizer. Do not impose an unrelated
     * 160/180-character cut that can split a natural Khmer phrase.
     */
    private static List<String> splitForNativeSynthesis(String text) {
        List<String> pieces = new ArrayList<>();
        Locale khmer = Locale.forLanguageTag("km-KH");
        BreakIterator sentence = BreakIterator.getSentenceInstance(khmer);
        sentence.setText(text);
        int sentenceStart = sentence.first();
        StringBuilder pendingWhitespace = new StringBuilder();
        for (int sentenceEnd = sentence.next(); sentenceEnd != BreakIterator.DONE;
                sentenceStart = sentenceEnd, sentenceEnd = sentence.next()) {
            String piece = text.substring(sentenceStart, sentenceEnd);
            if (piece.trim().isEmpty()) {
                // Keep whitespace-only boundaries attached to a neighboring
                // request instead of silently dropping source characters.
                pendingWhitespace.append(piece);
            } else {
                pieces.add(pendingWhitespace.toString() + piece);
                pendingWhitespace.setLength(0);
            }
        }
        if (pendingWhitespace.length() > 0) {
            if (pieces.isEmpty()) pieces.add(pendingWhitespace.toString());
            else pieces.set(pieces.size() - 1,
                    pieces.get(pieces.size() - 1) + pendingWhitespace);
        }
        if (pieces.isEmpty() && !text.isEmpty()) pieces.add(text);

        // Safety invariant: segmentation must never omit, duplicate, or reorder
        // any UTF-16 code unit from the original Android TTS request.
        StringBuilder reconstructed = new StringBuilder(text.length());
        for (String piece : pieces) reconstructed.append(piece);
        if (!text.contentEquals(reconstructed)) {
            pieces.clear();
            pieces.add(text);
            Log.w("KhmerR8Runtime",
                    "Sentence segmentation failed exact reconstruction; using one intact request.");
        }
        return pieces;
    }

    static String lastError() {
        return lastError;
    }

    static void stop() {
        STOP_GENERATION.incrementAndGet();
        if (nativeLibraryLoaded) {
            try { nativeStop(); } catch (UnsatisfiedLinkError error) {
                Log.w("KhmerR8Runtime", "Native stop entry point unavailable.", error);
            }
        }
    }

    static void close() {
        stop();
        synchronized (SYNTHESIS_LOCK) {
            ready = false;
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
