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
import java.util.concurrent.atomic.AtomicLong;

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
        if (!isAvailable(context)) return false;
        AndroidTtsController active = controller;
        File hmm = new File(new File(new File(context.getFilesDir(), "voice"),
                VOICE_FOLDER), "hmm");
        try {
            List<String> pieces = splitForNativeSynthesis(text);
            // Buffer the complete utterance before playback. The legacy JNI
            // controller may need noticeable time to open each new sentence
            // session; forwarding sentence audio immediately made that setup
            // time audible as long gaps between otherwise adjacent sentences.
            ByteArrayOutputStream utterance = new ByteArrayOutputStream();
            boolean producedAudio = false;
            for (int i = 0; i < pieces.size(); i++) {
                if (isStopped(generation)) return false;
                final int pieceNumber = i + 1;
                boolean completed = LegacyTtsSynthesizer.synthesizeStreaming(
                        active, hmm, pieces.get(i), null, speechRateFactor, pitchFactor, 1.0f,
                        () -> isStopped(generation), pcm -> {
                            if (isStopped(generation)) return false;
                            if (utterance.size() + pcm.length > 16 * 1024 * 1024) {
                                throw new IllegalStateException(
                                        "Combined utterance exceeded 16 MiB safety limit");
                            }
                            utterance.write(pcm, 0, pcm.length);
                            return true;
                        });
                if (!completed) {
                    if (isStopped(generation)) return false;
                    throw new IOException("Native sentence session did not complete: "
                            + pieceNumber + "/" + pieces.size());
                }
                producedAudio = true;
                if (i + 1 < pieces.size()) {
                    int pauseBytes = SAMPLE_RATE * pauseAfterSentenceMs(pieces.get(i)) / 1000 * 2;
                    if (utterance.size() + pauseBytes > 16 * 1024 * 1024) {
                        throw new IOException("Combined utterance exceeded 16 MiB pause safety limit");
                    }
                    for (int p = 0; p < pauseBytes; p++) utterance.write(0);
                }
            }
            if (!producedAudio || utterance.size() == 0) {
                throw new IOException("Native engine completed all sentence sessions without PCM audio");
            }
            byte[] audio = utterance.toByteArray();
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
            lastError = "KHM R8 streaming synthesis failed: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage());
            Log.e("KhmerR8Runtime", lastError, error);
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
            List<String> pieces = splitForNativeSynthesis(text);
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
        // Invalidate only the active generation. A later request captures the
        // new generation; an older request cannot clear its own cancellation.
        STOP_GENERATION.incrementAndGet();
    }

    static void close() {
        STOP_GENERATION.incrementAndGet();
        synchronized (SYNTHESIS_LOCK) {
            AndroidTtsController active = controller;
            controller = null;
            ready = false;
            if (active != null) {
                try { active.close(); } catch (Throwable ignored) {}
            }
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
