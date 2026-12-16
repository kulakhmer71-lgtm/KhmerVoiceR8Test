package com.kula.khmervoicer8;

import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.SynthesisCallback;
import android.media.AudioFormat;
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
        return new String[] { "khm", "KHM", "" };
    }

    /** Tell Android which voice should be selected for the Khmer (Cambodia) locale. */
    @Override public String onGetDefaultVoiceNameFor(String lang, String country, String variant) {
        return onIsLanguageAvailable(lang, country, variant) == TextToSpeech.LANG_NOT_SUPPORTED
                ? null : "km-KH";
    }

    /** Publish exactly one voice in this engine: Khmer (Cambodia).
     * Do not gate discovery on data installation; Android must show Khmer
     * in its Text-to-speech language picker so the user can select it first.
     */
    @Override public List<Voice> onGetVoices() {
        List<Voice> voices = new ArrayList<>();
        // Use the canonical BCP-47 locale tag as the voice ID. Android's
        // framework and some OEM TTS settings screens rely on this mapping
        // when converting the voice list into selectable language entries.
        // The engine label remains "Khmer TTS By Kula" in the service metadata.
        voices.add(new Voice("km-KH", new Locale.Builder()
                .setLanguage(LANG).setRegion(COUNTRY).build(),
                Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false,
                Collections.<String>emptySet()));
        return voices;
    }

    @Override public int onLoadVoice(String voiceName) {
        if (!"km-KH".equalsIgnoreCase(voiceName)
                && !"Khmer TTS By Kula".equals(voiceName)) {
            return TextToSpeech.LANG_NOT_SUPPORTED;
        }
        return onIsLanguageAvailable(LANG, COUNTRY, "");
    }

    @Override public int onIsValidVoiceName(String voiceName) {
        // Voice discovery must not depend on whether the offline package is installed.
        // Otherwise Android may hide km-KH from its language picker on first install.
        return ("km-KH".equalsIgnoreCase(voiceName)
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
        byte[] pcm = KhmerR8Runtime.synthesize(requestedText.toString(), this);
        if (stopped || pcm == null || pcm.length == 0 || (pcm.length & 1) != 0) {
            callback.error();
            callback.done();
            return;
        }
        int userRatePercent = getSharedPreferences("khmer_tts_settings", MODE_PRIVATE)
                .getInt("speech_rate_percent", 100);
        int talkBackRatePercent = Math.max(10, request.getSpeechRate());
        int effectiveSampleRate = Math.max(8000, Math.min(48000,
                SAMPLE_RATE * talkBackRatePercent * userRatePercent / 10000));
        int start = callback.start(effectiveSampleRate, AudioFormat.ENCODING_PCM_16BIT, 1);
        if (start != TextToSpeech.SUCCESS) {
            callback.error();
            callback.done();
            return;
        }
        int maxChunk = callback.getMaxBufferSize() & ~1;
        if (maxChunk <= 0) {
            callback.error();
            callback.done();
            return;
        }
        int offset = 0;
        while (offset < pcm.length && !stopped) {
            int count = Math.min(maxChunk, pcm.length - offset);
            int result = callback.audioAvailable(pcm, offset, count);
            if (result != TextToSpeech.SUCCESS) {
                if (result != TextToSpeech.STOPPED) callback.error();
                callback.done();
                return;
            }
            offset += count;
        }
        if (stopped) callback.error();
        callback.done();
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
