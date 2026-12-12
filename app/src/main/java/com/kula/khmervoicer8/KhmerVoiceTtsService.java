package com.kula.khmervoicer8;

import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.SynthesisCallback;
import android.media.AudioFormat;
import java.io.File;

/**
 * Android TTS service boundary for the Khmer R8 engine.
 *
 * The Google R8 .zvoice files are model data, not a synthesis runtime.
 * This service deliberately reports Khmer as unavailable until a compatible,
 * redistributable native runtime is installed. It never emits fabricated audio.
 */
public final class KhmerVoiceTtsService extends TextToSpeechService {
    private static final String LANG = "km";
    private static final String COUNTRY = "KH";
    private static final int SAMPLE_RATE = 22050;
    private volatile boolean stopped = false;
    private volatile boolean runtimeReady = false;

    @Override public void onCreate() {
        super.onCreate();
        runtimeReady = KhmerR8Runtime.isAvailable(getFilesDir());
    }

    @Override public int onIsLanguageAvailable(String lang, String country, String variant) {
        if (!LANG.equalsIgnoreCase(lang) || !COUNTRY.equalsIgnoreCase(country)) {
            return TextToSpeech.LANG_NOT_SUPPORTED;
        }
        return runtimeReady ? TextToSpeech.LANG_COUNTRY_AVAILABLE
                : TextToSpeech.LANG_MISSING_DATA;
    }

    @Override public int onLoadLanguage(String lang, String country, String variant) {
        runtimeReady = KhmerR8Runtime.isAvailable(getFilesDir());
        return onIsLanguageAvailable(lang, country, variant);
    }

    @Override public String[] onGetLanguage() {
        return new String[] { LANG, COUNTRY, "" };
    }

    @Override protected void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        stopped = false;
        if (!runtimeReady) {
            callback.error();
            return;
        }
        try {
            byte[] pcm = KhmerR8Runtime.synthesize(
                    request.getCharSequenceText().toString(),
                    new File(getFilesDir(), "voice/km-kh-x-khm_8"));
            if (stopped || pcm == null || pcm.length == 0) {
                callback.error();
                return;
            }
            int start = callback.start(SAMPLE_RATE, AudioFormat.ENCODING_PCM_16BIT, 1);
            if (start != TextToSpeech.SUCCESS) {
                callback.error();
                return;
            }
            int offset = 0;
            while (offset < pcm.length && !stopped) {
                int count = Math.min(8192, pcm.length - offset);
                callback.audioAvailable(pcm, offset, count);
                offset += count;
            }
            if (stopped) callback.error(); else callback.done();
        } catch (Throwable error) {
            callback.error();
        }
    }

    @Override protected void onStop() {
        stopped = true;
        KhmerR8Runtime.stop();
    }
}
