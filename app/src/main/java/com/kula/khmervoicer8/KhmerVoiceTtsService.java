package com.kula.khmervoicer8;

import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.SynthesisCallback;
import android.media.AudioFormat;
import android.util.Log;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.Voice;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/** Android TTS service backed by the recovered Khmer TTS By Kula engine (KHM R8 data). */
public final class KhmerVoiceTtsService extends TextToSpeechService {
    private static final String LANG = "km";
    private static final String COUNTRY = "KH";
    private static final int SAMPLE_RATE = 22050;
    private final AtomicLong stopGeneration = new AtomicLong();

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
        int available = onIsLanguageAvailable(lang, country, variant);
        if (available == TextToSpeech.LANG_NOT_SUPPORTED) return available;
        // Original Khmer Voice 6.5 resolves setLanguage() to the local voice and
        // loads that voice before reporting the locale as ready.
        return onLoadVoice("km-KH");
    }

    @Override public String[] onGetLanguage() {
        // Legacy API expects ISO-3 language and country codes.
        Locale khmer = KhmerR8Runtime.voiceLocale(this);
        return new String[] { khmer.getISO3Language(), khmer.getISO3Country(), "" };
    }

    /** Select the single published offline Khmer voice as the locale default. */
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
        Locale khmer = KhmerR8Runtime.voiceLocale(this);

        // Publish only the actual offline KHM R8 voice. The old "-language"
        // alias remains accepted by onLoadVoice()/onIsValidVoiceName() for
        // compatibility, but publishing it creates a duplicate km-KH entry
        // in Android's voice picker on some devices.
        // Keep the Khmer locale selectable in Android settings even when
        // the user has not yet downloaded/reinstalled the offline model.
        // Advertising the "notInstalled" feature makes some Android/OEM
        // language pickers omit this voice entirely, despite onIsLanguageAvailable()
        // correctly reporting km-KH as supported.
        // A fully local voice has no optional/network feature requirements.
        // Advertising network timeout/retry parameters as voice features can
        // confuse OEM TTS language pickers and cause the locale to be filtered.
        String localVoiceId = "km-KH";
        voices.add(new Voice(localVoiceId, khmer,
                Voice.QUALITY_HIGH, Voice.LATENCY_NORMAL, false,
                Collections.<String>emptySet()));
        return voices;
    }

    @Override public int onLoadVoice(String voiceName) {
        String localVoiceId = KhmerR8Runtime.voiceId(this) + "-local";
        String languageVoiceId = KhmerR8Runtime.voiceLocale(this).toLanguageTag() + "-language";
        if (!localVoiceId.equalsIgnoreCase(voiceName)
                && !languageVoiceId.equalsIgnoreCase(voiceName)
                && !"km-kh-x-khm".equalsIgnoreCase(voiceName)
                && !"km-KH".equalsIgnoreCase(voiceName)
                && !"Khmer TTS By Kula".equals(voiceName)) {
            return TextToSpeech.LANG_NOT_SUPPORTED;
        }
        // Match original onLoadVoice(): resolve the requested voice as LocalOnly
        // and initialize its local synthesizer instead of only claiming support.
        return KhmerR8Runtime.isAvailable(this)
                ? onIsLanguageAvailable(LANG, COUNTRY, "")
                : TextToSpeech.LANG_NOT_SUPPORTED;
    }

    @Override public int onIsValidVoiceName(String voiceName) {
        // Voice discovery must not depend on whether the offline package is installed.
        // Otherwise Android may hide km-KH from its language picker on first install.
        String localVoiceId = KhmerR8Runtime.voiceId(this) + "-local";
        String languageVoiceId = KhmerR8Runtime.voiceLocale(this).toLanguageTag() + "-language";
        return (localVoiceId.equalsIgnoreCase(voiceName)
                || languageVoiceId.equalsIgnoreCase(voiceName)
                || "km-kh-x-khm".equalsIgnoreCase(voiceName)
                || "km-KH".equalsIgnoreCase(voiceName)
                || "Khmer TTS By Kula".equals(voiceName))
                ? TextToSpeech.SUCCESS : TextToSpeech.ERROR;
    }

    @Override protected void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        final long requestGeneration = stopGeneration.get();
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
        int combinedRatePercent = Math.max(20, Math.min(400,
                (systemRatePercent * appRatePercent) / 100));
        // This is the same curve used by the original Khmer Voice 6.5
        // controller (cb.a(speechRate)). Pass speed to native bjd.field3
        // instead of stretching PCM afterward, so app and TalkBack rates work
        // through the actual Khmer synthesis engine.
        final float nativeSpeed = legacySpeechRateFactor(combinedRatePercent);
        final int maxChunk = callback.getMaxBufferSize() & ~1;
        if (maxChunk <= 0) {
            callback.error();
            callback.done();
            return;
        }

        final boolean[] callbackFailed = {false};
        // Prepare English words and isolated letter names, then pass the mixed
        // Khmer-English utterance through this same legacy KHM synthesis engine.
        final String synthesisText = EnglishUsPronunciation.prepare(requestedText.toString());
        boolean completed = false;
        try {
            completed = KhmerR8Runtime.synthesizeStreaming(
                    synthesisText, this, nativeSpeed, 1.0f, pcm -> {
                        if (stopGeneration.get() != requestGeneration || callbackFailed[0]) return false;
                        int offset = 0;
                        while (offset < pcm.length && stopGeneration.get() == requestGeneration) {
                            int count = Math.min(maxChunk, pcm.length - offset);
                            int result = callback.audioAvailable(pcm, offset, count);
                            if (result != TextToSpeech.SUCCESS) {
                                if (result != TextToSpeech.STOPPED) callbackFailed[0] = true;
                                return false;
                            }
                            offset += count;
                        }
                        return stopGeneration.get() == requestGeneration && !callbackFailed[0];
                    });
        } catch (Throwable error) {
            // A malformed native response or unexpected bridge exception must
            // fail this utterance cleanly instead of taking down the TTS process.
            Log.e("KhmerTTS", "Unexpected synthesis failure; keeping TTS service alive.", error);
            callbackFailed[0] = true;
        }

        if (stopGeneration.get() != requestGeneration) {
            // Android explicitly stopped this request; do not report it as an engine error.
        } else if (!completed || callbackFailed[0]) {
            String detail = KhmerR8Runtime.lastError();
            Log.e("KhmerTTS", detail == null || detail.isEmpty()
                    ? "KHM R8 synthesis failed unexpectedly." : detail);
            callback.error();
        }
        callback.done();
    }

    private static float legacySpeechRateFactor(int ratePercent) {
        float rate = Math.max(20.0f, Math.min(400.0f, ratePercent));
        if (rate >= 100.0f) {
            // Match the original Khmer Voice 6.5 native curve exactly:
            // 100% = 1.0 and 400% = 0.25 (native engine maximum).
            return 1.0f - (((rate - 100.0f) / 300.0f) * 0.75f);
        }
        return 2.0f - ((rate - 20.0f) / 80.0f);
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
                return Math.max(50, Math.min(500,
                        result.getInt("speech_rate_percent", 100)));
            }
        } catch (Exception error) {
            Log.w("KhmerTTS", "Could not read app speech rate from provider; using local fallback.",
                    error);
        }
        return getSharedPreferences("khmer_tts_settings", MODE_PRIVATE)
                .getInt("speech_rate_percent", 100);
    }


    @Override protected void onStop() {
        stopGeneration.incrementAndGet();
        KhmerR8Runtime.stop();
    }

    @Override public void onDestroy() {
        KhmerR8Runtime.close();
        super.onDestroy();
    }
}
