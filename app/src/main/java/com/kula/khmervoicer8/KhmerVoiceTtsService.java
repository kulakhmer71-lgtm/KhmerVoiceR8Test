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
        runtimeReady = KhmerR8Runtime.isAvailable(getFilesDir())
                || KhmerNeuralTtsRuntime.isReady(getFilesDir());
    }

    @Override public int onIsLanguageAvailable(String lang, String country, String variant) {
        if (!LANG.equalsIgnoreCase(lang) || !COUNTRY.equalsIgnoreCase(country)) {
            return TextToSpeech.LANG_NOT_SUPPORTED;
        }
        return runtimeReady ? TextToSpeech.LANG_COUNTRY_AVAILABLE
                : TextToSpeech.LANG_MISSING_DATA;
    }

    @Override public int onLoadLanguage(String lang, String country, String variant) {
        runtimeReady = KhmerR8Runtime.isAvailable(getFilesDir())
                || KhmerNeuralTtsRuntime.isReady(getFilesDir());
        return onIsLanguageAvailable(lang, country, variant);
    }

    @Override public String[] onGetLanguage() {
        return new String[] { LANG, COUNTRY, "" };
    }

    @Override protected void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        stopped = false;
        // Re-check after a user imports or replaces the package while the
        // Android TTS service is already alive.
        boolean r8Ready = KhmerR8Runtime.isAvailable(getFilesDir());
        boolean neuralReady = KhmerNeuralTtsRuntime.isReady(getFilesDir());
        runtimeReady = r8Ready || neuralReady;
        if (!runtimeReady) {
            callback.error();
            callback.done();
            return;
        }
        try {
            byte[] pcm;
            if (r8Ready) {
                pcm = KhmerR8Runtime.synthesize(
                        request.getCharSequenceText().toString(),
                        new File(getFilesDir(), "voice/km-kh-x-khm_8"));
            } else {
                pcm = KhmerNeuralTtsRuntime.synthesize(
                        request.getCharSequenceText().toString(), getFilesDir());
            }
            if (stopped || pcm == null || pcm.length == 0) {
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
            if ((pcm.length & 1) != 0) {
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
                    stopped = result == TextToSpeech.STOPPED;
                    if (!stopped) callback.error();
                    callback.done();
                    return;
                }
                offset += count;
            }
            if (stopped) callback.error();
            callback.done();
        } catch (Throwable error) {
            callback.error();
            callback.done();
        }
    }

    @Override public void onDestroy() {
        KhmerNeuralTtsRuntime.close();
        super.onDestroy();
    }

    @Override protected void onStop() {
        stopped = true;
        KhmerR8Runtime.stop();
    }
}
