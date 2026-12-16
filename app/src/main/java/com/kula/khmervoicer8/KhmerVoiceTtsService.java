package com.kula.khmervoicer8;

import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.SynthesisCallback;
import android.media.AudioFormat;
import android.util.Log;
import android.net.Uri;
import android.os.Bundle;
import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.audio.SonicAudioProcessor;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import android.speech.tts.Voice;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Android TTS service backed by the recovered Khmer TTS By Kula engine (KHM R8 data). */
public final class KhmerVoiceTtsService extends TextToSpeechService {
    private static final String LANG = "km";
    private static final String COUNTRY = "KH";
    private static final int SAMPLE_RATE = 22050;
    private volatile boolean stopped;

    @Override public void onCreate() {
        super.onCreate();
        // Do not load or initialize the legacy JNI engine while Android is
        // discovering supported languages/voices. A native failure here can
        // kill the TTS service before km-KH is published to system settings.
        // KhmerR8Runtime initializes lazily on the first synthesis request.
    }

    // Android's TextToSpeechService language callbacks use ISO-3 codes
    // (khm/KHM), while Voice(Locale) and client APIs use BCP-47/ISO-2 (km-KH).
    // Accept both forms so discovery, setLanguage(), and legacy clients agree.
    private static boolean isKhmerLanguage(String lang) {
        return LANG.equalsIgnoreCase(lang) || "khm".equalsIgnoreCase(lang);
    }

    private static boolean isCambodiaCountry(String country) {
        return COUNTRY.equalsIgnoreCase(country) || "KHM".equalsIgnoreCase(country);
    }

    @Override public int onIsLanguageAvailable(String lang, String country, String variant) {
        if (!isKhmerLanguage(lang)) return TextToSpeech.LANG_NOT_SUPPORTED;
        if (country != null && !country.isEmpty() && !isCambodiaCountry(country)) {
            return TextToSpeech.LANG_NOT_SUPPORTED;
        }
        // Advertise Khmer even before the offline voice package is installed.
        return (country == null || country.isEmpty())
                ? TextToSpeech.LANG_AVAILABLE : TextToSpeech.LANG_COUNTRY_AVAILABLE;
    }

    @Override public int onLoadLanguage(String lang, String country, String variant) {
        return onIsLanguageAvailable(lang, country, variant);
    }

    @Override public String[] onGetLanguage() {
        // Legacy API expects ISO-3 language and country codes.
        Locale khmer = Locale.forLanguageTag("km-KH");
        return new String[] { khmer.getISO3Language(), khmer.getISO3Country(), "" };
    }

    /** Tell Android which voice should be selected for the Khmer (Cambodia) locale. */
    @Override public String onGetDefaultVoiceNameFor(String lang, String country, String variant) {
        return onIsLanguageAvailable(lang, country, variant) == TextToSpeech.LANG_NOT_SUPPORTED
                ? null : "km-KH-language";
    }

    /** Publish exactly one voice in this engine: Khmer (Cambodia).
     * Do not gate discovery on data installation; Android must show Khmer
     * in its Text-to-speech language picker so the user can select it first.
     */
    @Override public List<Voice> onGetVoices() {
        List<Voice> voices = new ArrayList<>();
        Locale khmer = Locale.forLanguageTag("km-KH");

        // Match the original Khmer Voice 6.5 voice catalog conventions:
        // voice_metadata.name + "-local" is the offline synthesizer entry,
        // and each metadata locale + "-language" is the legacy setLanguage alias.
        voices.add(new Voice("km-kh-x-khm-local", khmer,
                Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false,
                Collections.<String>emptySet()));
        voices.add(new Voice("km-KH-language", khmer,
                Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false,
                Collections.<String>emptySet()));
        return voices;
    }

    @Override public int onLoadVoice(String voiceName) {
        if (!"km-kh-x-khm-local".equalsIgnoreCase(voiceName)
                && !"km-KH-language".equalsIgnoreCase(voiceName)
                && !"km-kh-x-khm".equalsIgnoreCase(voiceName)
                && !"km-KH".equalsIgnoreCase(voiceName)
                && !"Khmer TTS By Kula".equals(voiceName)) {
            return TextToSpeech.LANG_NOT_SUPPORTED;
        }
        return onIsLanguageAvailable(LANG, COUNTRY, "");
    }

    @Override public int onIsValidVoiceName(String voiceName) {
        // Voice discovery must not depend on whether the offline package is installed.
        // Otherwise Android may hide km-KH from its language picker on first install.
        return ("km-kh-x-khm-local".equalsIgnoreCase(voiceName)
                || "km-KH-language".equalsIgnoreCase(voiceName)
                || "km-kh-x-khm".equalsIgnoreCase(voiceName)
                || "km-KH".equalsIgnoreCase(voiceName)
                || "Khmer TTS By Kula".equals(voiceName))
                ? TextToSpeech.SUCCESS : TextToSpeech.ERROR;
    }

    @Override protected void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        stopped = false;
        CharSequence requestedText = request.getCharSequenceText();
        if (requestedText == null || requestedText.length() == 0) {
            callback.error();
            callback.done();
            return;
        }

        int start = callback.start(SAMPLE_RATE, AudioFormat.ENCODING_PCM_16BIT, 1);
        if (start != TextToSpeech.SUCCESS) {
            callback.error();
            callback.done();
            return;
        }

        int appRatePercent = readAppSpeechRatePercent();
        int systemRatePercent = Math.max(10, request.getSpeechRate());
        final float requestedSpeed = (systemRatePercent / 100.0f)
                * (appRatePercent / 100.0f);
        final int maxChunk = callback.getMaxBufferSize() & ~1;
        if (maxChunk <= 0) {
            callback.error();
            callback.done();
            return;
        }

        final boolean[] callbackFailed = {false};
        boolean completed = KhmerR8Runtime.synthesizeStreaming(
                requestedText.toString(), this, pcm -> {
                    if (stopped || callbackFailed[0]) return false;
                    byte[] outputPcm = pcm;
                    if (Math.abs(requestedSpeed - 1.0f) > 0.001f) {
                        try {
                            byte[] stretched = timeStretchPreservingPitch(pcm,
                                    Math.max(0.25f, Math.min(4.0f, requestedSpeed)));
                            if (stretched != null && stretched.length > 0
                                    && (stretched.length & 1) == 0) {
                                outputPcm = stretched;
                            } else {
                                Log.e("KhmerTTS", "Sonic returned invalid sentence PCM; using original.");
                            }
                        } catch (Exception processingError) {
                            Log.e("KhmerTTS", "Sonic failed for sentence; using original PCM.",
                                    processingError);
                        }
                    }
                    int offset = 0;
                    while (offset < outputPcm.length && !stopped) {
                        int count = Math.min(maxChunk, outputPcm.length - offset);
                        int result = callback.audioAvailable(outputPcm, offset, count);
                        if (result != TextToSpeech.SUCCESS) {
                            if (result != TextToSpeech.STOPPED) callbackFailed[0] = true;
                            return false;
                        }
                        offset += count;
                    }
                    return !stopped && !callbackFailed[0];
                });

        if (!completed && !stopped && !callbackFailed[0]) {
            Log.e("KhmerTTS", KhmerR8Runtime.lastError());
            callback.error();
        } else if (callbackFailed[0]) {
            callback.error();
        } else if (stopped) {
            callback.error();
        }
        callback.done();
    }

    /**
     * Read the latest app-selected rate in the main process. SharedPreferences
     * caches are process-local, so a direct read from the isolated TTS process
     * can otherwise keep using an old value.
     */
    private int readAppSpeechRatePercent() {
        try {
            Bundle result = getContentResolver().call(
                    SpeechSettingsProvider.CONTENT_URI,
                    SpeechSettingsProvider.METHOD_GET_SPEECH_RATE, null, null);
            if (result != null) {
                return Math.max(50, Math.min(200,
                        result.getInt("speech_rate_percent", 100)));
            }
        } catch (Exception error) {
            Log.w("KhmerTTS", "Could not read app speech rate from provider; using local fallback.",
                    error);
        }
        return getSharedPreferences("khmer_tts_settings", MODE_PRIVATE)
                .getInt("speech_rate_percent", 100);
    }

    /**
     * Changes duration using Sonic WSOLA time-stretching while preserving
     * the original Khmer voice pitch and the engine's fixed 22.05 kHz format.
     */
    private static byte[] timeStretchPreservingPitch(byte[] pcm, float speed)
            throws Exception {
        SonicAudioProcessor processor = new SonicAudioProcessor();
        processor.setSpeed(speed);
        processor.setPitch(1.0f);
        processor.configure(new AudioProcessor.AudioFormat(
                SAMPLE_RATE, 1, C.ENCODING_PCM_16BIT));
        processor.flush();

        ByteBuffer input = ByteBuffer.allocateDirect(pcm.length)
                .order(ByteOrder.nativeOrder());
        input.put(pcm);
        input.flip();
        ByteArrayOutputStream output = new ByteArrayOutputStream(pcm.length);
        int inputGuard = 0;
        while (input.hasRemaining() && inputGuard++ < 10000) {
            int previousPosition = input.position();
            processor.queueInput(input);
            drainProcessorOutput(processor, output);
            if (input.position() == previousPosition) {
                processor.reset();
                throw new IllegalStateException("Sonic processor made no progress on input PCM");
            }
        }
        if (input.hasRemaining()) {
            processor.reset();
            throw new IllegalStateException("Sonic processor did not consume all input PCM");
        }
        processor.queueEndOfStream();
        int guard = 0;
        while (!processor.isEnded() && guard++ < 10000) {
            drainProcessorOutput(processor, output);
        }
        if (!processor.isEnded()) {
            processor.reset();
            throw new IllegalStateException("Sonic processor did not finish");
        }
        processor.reset();
        return output.toByteArray();
    }

    private static void drainProcessorOutput(SonicAudioProcessor processor,
            ByteArrayOutputStream output) {
        ByteBuffer buffer = processor.getOutput();
        if (buffer == null || !buffer.hasRemaining()) return;
        byte[] chunk = new byte[buffer.remaining()];
        buffer.get(chunk);
        output.write(chunk, 0, chunk.length);
    }

    @Override protected void onStop() {
        stopped = true;
        KhmerR8Runtime.stop();
    }

    @Override public void onDestroy() {
        KhmerR8Runtime.close();
        super.onDestroy();
    }
}
