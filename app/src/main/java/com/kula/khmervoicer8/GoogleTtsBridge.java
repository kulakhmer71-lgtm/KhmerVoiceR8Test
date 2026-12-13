package com.kula.khmervoicer8;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Diagnostic bridge to an already-installed Google TTS engine through Android's
 * public API. This is a separate fallback/test path, not the KHM R8 decoder.
 * It does not copy, bundle, or modify Google's proprietary native libraries.
 */
final class GoogleTtsBridge {
    interface StatusListener {
        void onStatus(String message);
    }

    private static final String UTTERANCE_ID = "khmer-google-offline-test";
    private final Context context;
    private TextToSpeech discovery;
    private TextToSpeech google;
    private volatile boolean closed;
    private volatile String selectedVoiceName = "";

    GoogleTtsBridge(Context context) {
        this.context = context.getApplicationContext();
    }

    void speakKhmer(String text, StatusListener listener) {
        if (text == null || text.trim().isEmpty()) {
            listener.onStatus("សូមបញ្ចូលអត្ថបទខ្មែរជាមុនសិន។");
            return;
        }
        closed = false;
        selectedVoiceName = "";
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
                listener.onStatus("រកមិនឃើញ Google TTS engine ទេ។ សូមដំឡើង Google Text-to-Speech ជាមុន។");
                return;
            }
            listener.onStatus("រកឃើញ Google TTS: " + engineName + "។ កំពុងពិនិត្យ Khmer voice...");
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
        if (availability < TextToSpeech.LANG_AVAILABLE) {
            listener.onStatus("Google TTS engine នេះមិនបង្ហាញភាសា Khmer (km-KH) ទេ។ កូដ៖ "
                    + availability);
            return;
        }

        int setResult = google.setLanguage(khmer);
        if (setResult < TextToSpeech.LANG_AVAILABLE) {
            listener.onStatus("Google TTS មិនអាចជ្រើសរើសភាសា Khmer បានទេ។ កូដ៖ " + setResult);
            return;
        }

        List<String> khmerVoices = new ArrayList<>();
        Voice exactR8Voice = null;
        Set<Voice> voices = google.getVoices();
        if (voices != null) {
            for (Voice voice : voices) {
                Locale locale = voice.getLocale();
                if (locale == null
                        || !"km".equalsIgnoreCase(locale.getLanguage())
                        || !"KH".equalsIgnoreCase(locale.getCountry())) {
                    continue;
                }
                String name = voice.getName() == null ? "" : voice.getName();
                Set<String> features = voice.getFeatures();
                boolean requiresNetwork = voice.isNetworkConnectionRequired();
                boolean notInstalled = features != null
                        && features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
                khmerVoices.add(name
                        + (requiresNetwork ? " (network)" : " (offline)")
                        + (notInstalled ? " (not installed)" : ""));

                // Only accept the known Google Khmer R8 voice identifiers.
                // A generic km-KH voice is not proof that the original R8 model is in use.
                // Android may otherwise trigger a download or fall back while the voice
                // package is not installed, so reject that state explicitly.
                boolean exactR8 = name.equalsIgnoreCase("km-kh-x-khm-local")
                        || name.equalsIgnoreCase("km-kh-x-khm");
                if (exactR8 && !requiresNetwork && !notInstalled) {
                    exactR8Voice = voice;
                }
            }
        }

        if (exactR8Voice == null) {
            StringBuilder namesBuilder = new StringBuilder();
            for (String voiceName : khmerVoices) {
                if (namesBuilder.length() > 0) namesBuilder.append(", ");
                namesBuilder.append(voiceName);
            }
            String names = namesBuilder.length() == 0 ? "គ្មាន Khmer voice ក្នុងបញ្ជី" : namesBuilder.toString();
            listener.onStatus("មិនទាន់រកឃើញ Google Khmer R8 offline voice ដែលមាន ID km-kh-x-khm។ "
                    + "កម្មវិធីមិនប្រើសំឡេង Khmer ផ្សេងជំនួសទេ។ Voices ដែលឃើញ៖ " + names);
            return;
        }

        Voice bestOffline = exactR8Voice;
        int voiceResult = google.setVoice(bestOffline);
        if (voiceResult != TextToSpeech.SUCCESS) {
            listener.onStatus("រកឃើញ Khmer voice ប៉ុន្តែជ្រើសរើសមិនបាន។ Voice: "
                    + bestOffline.getName() + " | កូដ៖ " + voiceResult);
            return;
        }
        // Verify that the engine reports the exact selected voice after setVoice().
        // This is still only a device-engine diagnostic; it does not load the imported
        // khm.zip model into the Google engine.
        Voice confirmedVoice = google.getVoice();
        if (confirmedVoice == null
                || !bestOffline.getName().equals(confirmedVoice.getName())
                || confirmedVoice.isNetworkConnectionRequired()) {
            listener.onStatus("Google TTS មិនអាចបញ្ជាក់ថាបានជ្រើសរើស Khmer R8 offline voice ដដែលទេ។ "
                    + "មិនចាប់ផ្ដើមអាន ដើម្បីជៀសវាងការប្រើសំឡេងផ្សេងជំនួស។");
            return;
        }
        selectedVoiceName = confirmedVoice.getName();

        google.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) {
                if (UTTERANCE_ID.equals(utteranceId) && !closed) {
                    listener.onStatus("Google TTS កំពុងអានដោយសំឡេង offline: " + selectedVoiceName);
                }
            }

            @Override public void onDone(String utteranceId) {
                if (UTTERANCE_ID.equals(utteranceId) && !closed) {
                    listener.onStatus("Google TTS អានចប់ហើយ។ Voice: " + selectedVoiceName);
                }
            }

            @Override public void onError(String utteranceId) {
                if (UTTERANCE_ID.equals(utteranceId) && !closed) {
                    listener.onStatus("Google TTS មានបញ្ហាពេលបង្កើតសំឡេង។ Voice: " + selectedVoiceName);
                }
            }
        });

        int result = google.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID);
        if (result != TextToSpeech.SUCCESS) {
            listener.onStatus("Google TTS បដិសេធសំណើអាន។ កូដ៖ " + result);
        } else {
            listener.onStatus("បានផ្ញើអត្ថបទទៅ Google TTS។ កំពុងចាប់ផ្ដើមសំឡេង " + selectedVoiceName + "...");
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
