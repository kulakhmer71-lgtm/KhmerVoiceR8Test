package com.kula.khmervoicer8;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.Locale;
import java.util.Set;

/**
 * Uses an already-installed Google TTS engine through Android's public TTS API.
 * It does not copy, bundle, or modify Google's proprietary native libraries.
 * Speech is requested locally; a voice that requires network access is rejected.
 */
final class GoogleTtsBridge {
    interface StatusListener {
        void onStatus(String message);
    }

    private final Context context;
    private TextToSpeech discovery;
    private TextToSpeech google;
    private boolean closed;

    GoogleTtsBridge(Context context) {
        this.context = context.getApplicationContext();
    }

    void speakKhmer(String text, StatusListener listener) {
        if (text == null || text.trim().isEmpty()) {
            listener.onStatus("សូមបញ្ចូលអត្ថបទខ្មែរជាមុនសិន។");
            return;
        }
        closed = false;
        shutdownEngines();
        listener.onStatus("កំពុងស្វែងរក Google Text-to-Speech ដែលបានដំឡើងក្នុងទូរស័ព្ទ...");
        discovery = new TextToSpeech(context, initStatus -> {
            if (closed) return;
            if (initStatus != TextToSpeech.SUCCESS) {
                listener.onStatus("មិនអាចចាប់ផ្ដើម Android Text-to-Speech បានទេ។");
                shutdownEngines();
                return;
            }

            String engineName = findGoogleEngineName();
            discovery.shutdown();
            discovery = null;
            if (engineName == null) {
                listener.onStatus("រកមិនឃើញ Google TTS engine ទេ។ សូមដំឡើង Google Text-to-Speech APK ជាមុន។");
                return;
            }
            listener.onStatus("រកឃើញ Google TTS: " + engineName + "។ កំពុងពិនិត្យសំឡេង Khmer...");
            google = new TextToSpeech(context, googleStatus -> {
                if (closed) return;
                if (googleStatus != TextToSpeech.SUCCESS || google == null) {
                    listener.onStatus("Google TTS មិនអាចចាប់ផ្ដើមបានទេ។");
                    shutdownEngines();
                    return;
                }
                synthesizeLocally(text, listener);
            }, engineName);
        });
    }

    private String findGoogleEngineName() {
        if (discovery == null) return null;
        for (TextToSpeech.EngineInfo engine : discovery.getEngines()) {
            String name = engine.name == null ? "" : engine.name.toLowerCase(Locale.ROOT);
            String label = engine.label == null ? "" : engine.label.toLowerCase(Locale.ROOT);
            if (name.equals("com.google.android.tts")
                    || name.equals("com.android.tts")
                    || name.contains("google")
                    || label.contains("google")) {
                return engine.name;
            }
        }
        return null;
    }

    private void synthesizeLocally(String text, StatusListener listener) {
        Locale khmer = new Locale("km", "KH");
        int availability = google.isLanguageAvailable(khmer);
        if (availability == TextToSpeech.LANG_MISSING_DATA) {
            listener.onStatus("Google TTS មាននៅលើទូរស័ព្ទ ប៉ុន្តែខ្វះទិន្នន័យសំឡេង Khmer។ សូមដំឡើង Khmer voice data ជាមុន។");
            return;
        }
        if (availability < TextToSpeech.LANG_AVAILABLE) {
            listener.onStatus("Google TTS engine នេះមិនបង្ហាញភាសា Khmer (km-KH) ទេ។");
            return;
        }
        int setResult = google.setLanguage(khmer);
        if (setResult < TextToSpeech.LANG_AVAILABLE) {
            listener.onStatus("មិនអាចជ្រើសរើសសំឡេង Khmer ក្នុង Google TTS បានទេ។");
            return;
        }

        String selectedVoice = null;
        Set<Voice> voices = google.getVoices();
        if (voices != null) {
            for (Voice voice : voices) {
                Locale locale = voice.getLocale();
                if (locale != null
                        && "km".equalsIgnoreCase(locale.getLanguage())
                        && "KH".equalsIgnoreCase(locale.getCountry())
                        && voice.getName() != null
                        && voice.getName().toLowerCase(Locale.ROOT).contains("khm")
                        && !voice.isNetworkConnectionRequired()) {
                    google.setVoice(voice);
                    selectedVoice = voice.getName();
                    break;
                }
            }
        }

        int result = google.speak(text, TextToSpeech.QUEUE_FLUSH, null, "khmer-google-offline-test");
        if (result == TextToSpeech.SUCCESS) {
            listener.onStatus(selectedVoice == null
                    ? "បានបញ្ជាឱ្យ Google TTS អាន Khmer តាមសំឡេងក្នុងម៉ាស៊ីន។ កំពុងសាកល្បង..."
                    : "បានជ្រើសរើសសំឡេងក្នុងម៉ាស៊ីន: " + selectedVoice + "។ កំពុងអាន...");
        } else {
            listener.onStatus("Google TTS បដិសេធសំណើអាន។ កូដ: " + result);
        }
    }

    void shutdown() {
        closed = true;
        shutdownEngines();
    }

    private void shutdownEngines() {
        if (discovery != null) {
            discovery.shutdown();
            discovery = null;
        }
        if (google != null) {
            google.stop();
            google.shutdown();
            google = null;
        }
    }
}
