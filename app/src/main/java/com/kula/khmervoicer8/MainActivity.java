package com.kula.khmervoicer8;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.app.AlertDialog;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.speech.tts.UtteranceProgressListener;
import java.util.Locale;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.io.File;
import java.io.FileOutputStream;

public class MainActivity extends Activity {
    private TextView status;
    private TextView runtimeStatus;
    private TextToSpeech selfTestTts;
    private HandlerThread ttsInitThread;
    private int selfTestGeneration = 0;
    private TextView speedLabel;
    private float speechRate = 1.0f;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean processingDownload = false;
    private Messenger engineProbeMessenger;
    private boolean engineProbeBound = false;

    private final Messenger engineProbeClient = new Messenger(new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message message) {
            if (message.what != LegacyEngineProbeService.MSG_RESULT) return;
            Bundle data = message.getData();
            show(data.getString("detail", "Native engine probe returned no details."));
            if (engineProbeBound) {
                try { unbindService(engineProbeConnection); } catch (IllegalArgumentException ignored) {}
                engineProbeBound = false;
            }
            engineProbeMessenger = null;
        }
    });

    private final ServiceConnection engineProbeConnection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            engineProbeMessenger = new Messenger(service);
            Message request = Message.obtain(null, LegacyEngineProbeService.MSG_PROBE);
            request.replyTo = engineProbeClient;
            try {
                engineProbeMessenger.send(request);
                show("កំពុងផ្ទុក Native Engine និងពិនិត្យ pipeline ក្នុង process ដាច់ដោយឡែក...");
            } catch (RemoteException error) {
                show("មិនអាចផ្ញើសំណើទៅ Native Engine Probe បានទេ៖ " + error.getMessage());
                if (engineProbeBound) {
                    try { unbindService(engineProbeConnection); } catch (IllegalArgumentException ignored) {}
                    engineProbeBound = false;
                }
            }
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            engineProbeMessenger = null;
            if (engineProbeBound) {
                try { unbindService(engineProbeConnection); } catch (IllegalArgumentException ignored) {}
                engineProbeBound = false;
            }
            String lastStage = getSharedPreferences("khm_r8_probe", MODE_PRIVATE)
                    .getString("last_stage", "មិនមានសញ្ញាសម្គាល់");
            String crash = readProbeExitDiagnostic();
            show("Native Engine Probe បានបិទ ឬគាំង។ ដំណាក់កាលចុងក្រោយ៖ "
                    + lastStage + "។ " + crash + " កម្មវិធីមេនៅបន្តដំណើរការ។");
        }
    };

    /**
     * Read Android's own-process exit record after the isolated native probe dies.
     * On Android 11+, native tombstone traces may be available to the owning app.
     */
    private String readProbeExitDiagnostic() {
        if (android.os.Build.VERSION.SDK_INT < 30) {
            return "Android មិនផ្ដល់ crash trace លម្អិតលើកំណែនេះទេ។";
        }
        try {
            ActivityManager manager = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (manager == null) return "មិនអាចអានប្រវត្តិ process បានទេ។";
            List<ApplicationExitInfo> exits =
                    manager.getHistoricalProcessExitReasons(getPackageName(), 0, 8);
            for (ApplicationExitInfo exit : exits) {
                String process = exit.getProcessName();
                if (process == null || !process.endsWith(":khm_r8_engine_probe")) continue;
                String description = exit.getDescription();
                String reason = "Exit reason=" + exit.getReason()
                        + (description == null || description.isEmpty()
                        ? "" : ", " + description);
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    try (InputStream trace = exit.getTraceInputStream()) {
                        if (trace != null) {
                            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                            byte[] buffer = new byte[4096];
                            int count;
                            while ((count = trace.read(buffer)) != -1
                                    && bytes.size() < 32768) {
                                int keep = Math.min(count, 32768 - bytes.size());
                                bytes.write(buffer, 0, keep);
                            }
                            String traceText = bytes.toString(StandardCharsets.UTF_8.name());
                            if (!traceText.isEmpty()) {
                                String compact = traceText.replace('\n', ' ')
                                        .replace('\r', ' ');
                                if (compact.length() > 900) compact = compact.substring(0, 900);
                                return reason + " Native trace: " + compact;
                            }
                        }
                    } catch (Exception ignored) {
                        // Exit reason remains useful even when Android withholds the trace.
                    }
                }
                return reason + ". Native trace មិនអាចអានបាន។";
            }
            return "មិនទាន់មានកំណត់ត្រា crash សម្រាប់ Probe។";
        } catch (Exception error) {
            return "អាន crash record មិនបាន៖ " + error.getClass().getSimpleName();
        }
    }

    @Override protected void attachBaseContext(Context newBase) {
        android.content.SharedPreferences prefs = newBase.getSharedPreferences("khmer_tts_settings", Context.MODE_PRIVATE);
        String selected = prefs.getString("app_language", "km");
        android.content.res.Configuration config = new android.content.res.Configuration(newBase.getResources().getConfiguration());
        Locale chosen = config.locale == null ? Locale.getDefault() : config.locale;
        if ("km".equals(selected)) chosen = new Locale("km", "KH");
        else if ("en".equals(selected)) chosen = Locale.ENGLISH;
        Locale.setDefault(chosen);
        config.setLocale(chosen);
        super.attachBaseContext(newBase.createConfigurationContext(config));
    }

    private boolean isEnglishUi() {
        Locale current = getResources().getConfiguration().locale;
        return current != null && "en".equalsIgnoreCase(current.getLanguage());
    }

    private String tx(String khmer, String english) {
        return isEnglishUi() ? english : khmer;
    }

    private void chooseAppLanguage(String language) {
        getSharedPreferences("khmer_tts_settings", MODE_PRIVATE).edit().putString("app_language", language).apply();
        recreate();
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        speechRate = getSharedPreferences("khmer_tts_settings", MODE_PRIVATE).getInt("speech_rate_percent", 100) / 100.0f;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Khmer TTS By Kula");
        title.setTextSize(25);
        content.addView(title);
        TextView intro = new TextView(this);
        intro.setText(tx("ទិន្នន័យសំឡេង KHM R8 មាននៅក្នុង APK នេះ ហើយដំឡើងដោយមិនប្រើអ៊ីនធឺណិត។","The KHM R8 voice is included in this APK and installed offline."));
        intro.setTextSize(17);
        content.addView(intro);

        TextView languageTitle = new TextView(this);
        languageTitle.setText(tx("ភាសាកម្មវិធី","App language"));
        languageTitle.setTextSize(18);
        content.addView(languageTitle);
        LinearLayout languageRow = new LinearLayout(this);
        languageRow.setOrientation(LinearLayout.HORIZONTAL);
        Button khmerLanguage = new Button(this);
        khmerLanguage.setText("ខ្មែរ");
        khmerLanguage.setContentDescription("ប្ដូរភាសាកម្មវិធីទៅខ្មែរ");
        khmerLanguage.setOnClickListener(v -> chooseAppLanguage("km"));
        languageRow.addView(khmerLanguage, new LinearLayout.LayoutParams(0, -2, 1));
        Button englishLanguage = new Button(this);
        englishLanguage.setText("English");
        englishLanguage.setContentDescription("Switch app language to English");
        englishLanguage.setOnClickListener(v -> chooseAppLanguage("en"));
        languageRow.addView(englishLanguage, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(languageRow);
        Button systemLanguage = new Button(this);
        systemLanguage.setText(tx("ប្រើភាសាតាមប្រព័ន្ធទូរស័ព្ទ","Follow phone language"));
        systemLanguage.setOnClickListener(v -> chooseAppLanguage("system"));
        content.addView(systemLanguage);

        TextView speedTitle = new TextView(this);
        speedTitle.setText(tx("ល្បឿនអានសំឡេង","Speech reading speed"));
        speedTitle.setTextSize(18);
        content.addView(speedTitle);
        speedLabel = new TextView(this);
        speedLabel.setContentDescription(tx("តម្លៃល្បឿនអាន","Reading speed value"));
        content.addView(speedLabel);
        String[] speedOptions = {"50%", "75%", "100%", "125%", "150%", "175%", "200%", "250%", "300%", "350%", "400%"};
        int[] speedValues = {50, 75, 100, 125, 150, 175, 200, 250, 300, 350, 400};
        android.widget.Spinner speedPicker = new android.widget.Spinner(this);
        android.widget.ArrayAdapter<String> speedAdapter = new android.widget.ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, speedOptions);
        speedAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        speedPicker.setAdapter(speedAdapter);
        int selectedSpeed = 2;
        for (int i = 0; i < speedValues.length; i++) if (speedValues[i] == Math.round(speechRate * 100f)) selectedSpeed = i;
        speedPicker.setSelection(selectedSpeed);
        speedPicker.setContentDescription(tx("ជ្រើសរើសភាគរយល្បឿនអាន","Choose speech speed percentage"));
        speedPicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            private boolean initial = true;
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                speechRate = speedValues[position] / 100.0f;
                speedLabel.setText(tx("ល្បឿនអាន៖ ", "Reading speed: ") + speedOptions[position]);
                getSharedPreferences("khmer_tts_settings", MODE_PRIVATE).edit()
                        .putInt("speech_rate_percent", speedValues[position]).apply();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        content.addView(speedPicker);

        Button download = new Button(this);
        download.setText(tx("ដំឡើងទិន្នន័យ KHM R8 ដែលមានក្នុង APK ស្រាប់",
                "Install KHM R8 data included in this APK"));
        download.setOnClickListener(v -> installBundledVoice());
        content.addView(download);
        Button choose = new Button(this);
        choose.setText(tx("ជ្រើសរើស ZIP / ZVOICE ដើម្បីនាំចូល","Select ZIP / ZVOICE to import"));
        choose.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, 41);
        });
        content.addView(choose);
        status = new TextView(this);
        status.setTextSize(16);
        status.setText(tx("ស្ថានភាព៖ រង់ចាំការសាកល្បង","Status: Waiting for a test"));
        content.addView(status);

        TextView runtimeTitle = new TextView(this);
        runtimeTitle.setText(tx("\nស្ថានភាពម៉ាស៊ីន Khmer TTS By Kula ដើម","\nKhmer TTS By Kula engine status"));
        runtimeTitle.setTextSize(19);
        content.addView(runtimeTitle);
        runtimeStatus = new TextView(this);
        runtimeStatus.setTextSize(15);
        runtimeStatus.setText(tx("កំពុងពិនិត្យកញ្ចប់សំឡេង និង Native Runtime...","Checking voice package and native runtime..."));
        content.addView(runtimeStatus);
        Button testVoice = new Button(this);
        testVoice.setText(tx("សាកល្បងគំរូសំឡេងខ្មែរ", "Test Khmer sample voice"));
        testVoice.setContentDescription(tx("ចុចដើម្បីសាកល្បងសំឡេងខ្មែរ", "Tap to play a Khmer voice sample"));
        testVoice.setOnClickListener(v -> testKhmerSampleVoice());
        content.addView(testVoice);

        // Diagnostic: report the exact voices and km-KH availability that
        // Android's public TextToSpeech API receives from this service.
        Button inspectVoices = new Button(this);
        inspectVoices.setText(tx("ពិនិត្យបញ្ជីភាសាដែល Android ស្គាល់",
                "Check languages Android detects"));
        inspectVoices.setOnClickListener(v -> inspectAndroidTtsVoices());
        content.addView(inspectVoices);

        Button about = new Button(this);
        about.setText(tx("អំពីកម្មវិធី","About app"));
        about.setOnClickListener(v -> showAbout());
        content.addView(about);

        scroll.addView(content);
        root.addView(scroll);
        setContentView(root);
        // Let Android draw the first screen before background voice installation
        // starts. installBundledVoice() performs the single model check and then
        // refreshes status, avoiding two competing scans of the same model files.
        main.postDelayed(() -> installBundledVoice(), 250);
    }


    /** Play a short Khmer phrase through this app's own Android TTS service. */
    private void testKhmerSampleVoice() {
        if (selfTestTts != null) {
            try { selfTestTts.stop(); selfTestTts.shutdown(); } catch (Exception ignored) {}
            selfTestTts = null;
        }
        if (ttsInitThread != null) {
            ttsInitThread.quitSafely();
            ttsInitThread = null;
        }

        final int generation = ++selfTestGeneration;
        final java.util.concurrent.atomic.AtomicBoolean initCompleted =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        show(tx("កំពុងចាប់ផ្ដើមសាកល្បងគំរូសំឡេងខ្មែរ...",
                "Starting the Khmer sample voice test..."));

        // Arm the watchdog BEFORE constructing TextToSpeech. Construction itself
        // may block while Android binds to the selected engine, so it must not run
        // on the UI thread and must not prevent the timeout from being scheduled.
        main.postDelayed(() -> {
            if (generation == selfTestGeneration && !initCompleted.get()) {
                initCompleted.set(true);
                show(tx("អស់ពេល ១៥ វិនាទី៖ Android មិនអាចបញ្ចប់ការភ្ជាប់ទៅសេវា TTS បានទេ។ "
                                + "ការចាប់ផ្ដើមត្រូវបានដាក់ឱ្យដំណើរការក្រៅ UI ដើម្បីកុំឱ្យកម្មវិធីជាប់។",
                        "15-second timeout: Android did not complete the TTS service connection. "
                                + "Initialization ran off the UI thread so the app remains responsive."));
            }
        }, 15000L);

        HandlerThread initThread = new HandlerThread("khm-r8-tts-client-init");
        ttsInitThread = initThread;
        initThread.start();
        Handler initHandler = new Handler(initThread.getLooper());
        initHandler.post(() -> {
            final TextToSpeech created;
            try {
                created = new TextToSpeech(getApplicationContext(), result -> initHandler.post(() -> {
                    if (generation != selfTestGeneration) return;
                    if (initCompleted.get()) return;
                    TextToSpeech engine = selfTestTts;
                    if (engine == null) {
                        initCompleted.set(true);
                        show(tx("កំហុស៖ Android បានហៅ Callback ប៉ុន្តែ TTS client មិនទាន់មាន។",
                                "Diagnostic: Android delivered the TTS callback before the client reference was available."));
                        return;
                    }
                    if (result != TextToSpeech.SUCCESS) {
                        initCompleted.set(true);
                        show(tx("ចាប់ផ្ដើមម៉ាស៊ីន TTS មិនបាន។ កូដ៖ ",
                                "Could not initialize the TTS engine. Code: ") + result);
                        return;
                    }
                    Voice selected = null;
                    try {
                        java.util.Set<Voice> voices = engine.getVoices();
                        if (voices != null) {
                            for (Voice voice : voices) {
                                Locale locale = voice.getLocale();
                                if (locale != null && "km".equalsIgnoreCase(locale.getLanguage())
                                        && "KH".equalsIgnoreCase(locale.getCountry())) {
                                    selected = voice;
                                    break;
                                }
                            }
                        }
                    } catch (Exception ignored) { }
                    int languageResult;
                    if (selected != null) {
                        languageResult = engine.setVoice(selected);
                        if (languageResult != TextToSpeech.SUCCESS) {
                            languageResult = engine.setLanguage(new Locale("km", "KH"));
                        }
                    } else {
                        languageResult = engine.setLanguage(new Locale("km", "KH"));
                    }
                    if (languageResult == TextToSpeech.LANG_NOT_SUPPORTED
                            || languageResult == TextToSpeech.LANG_MISSING_DATA
                            || languageResult == TextToSpeech.ERROR) {
                        initCompleted.set(true);
                        show(tx("ម៉ាស៊ីន TTS មិនទាន់រាយការណ៍ថាគាំទ្រ km-KH ទេ។ កូដ៖ ",
                                "The TTS engine does not report km-KH as supported. Code: ")
                                + languageResult);
                        return;
                    }
                    engine.setSpeechRate(speechRate);
                    engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String utteranceId) {
                            show(tx("កំពុងអានប្រយោគគំរូខ្មែរ...", "Speaking the Khmer sample..."));
                        }
                        @Override public void onDone(String utteranceId) {
                            show(tx("ការសាកល្បងគំរូសំឡេងបានបញ្ចប់.",
                                    "Khmer sample voice test finished."));
                        }
                        @Override public void onError(String utteranceId) {
                            show(tx("ការសាកល្បងសំឡេងមានបញ្ហា។ សូមពិនិត្យស្ថានភាពម៉ាស៊ីន។",
                                    "Sample voice test failed. Check engine status."));
                        }
                    });
                    String sample = "សួស្តី! នេះគឺជាការសាកល្បងសំឡេងខ្មែររបស់កម្មវិធី Khmer TTS By Kula។";
                    int speakResult = engine.speak(sample, TextToSpeech.QUEUE_FLUSH,
                            (Bundle) null, "khmer_sample_voice_test");
                    if (speakResult != TextToSpeech.SUCCESS) {
                        initCompleted.set(true);
                        show(tx("ផ្ញើប្រយោគសាកល្បងទៅម៉ាស៊ីន TTS មិនបាន។ កូដ៖ ",
                                "Could not send the sample sentence to TTS. Code: ") + speakResult);
                    }
                    initCompleted.set(true);
                }), getPackageName());
            } catch (Throwable error) {
                if (generation == selfTestGeneration
                        && initCompleted.compareAndSet(false, true)) {
                    show(tx("បង្កើត TTS មិនបាន៖ ", "Could not construct TTS client: ")
                            + error.getClass().getSimpleName() + " - " + error.getMessage());
                }
                return;
            }

            if (generation != selfTestGeneration) {
                created.shutdown();
                return;
            }
            selfTestTts = created;
        });
    }

    /**
     * Run the actual legacy KHM R8 native synthesis probe in its isolated process.
     * The previous button only asked Android's TTS discovery API to speak and
     * left the native-runtime status panel unchanged, which looked like no test ran.
     */
    private void startEngineProbe() {
        if (engineProbeBound) {
            show("ការសាកល្បង Native Engine កំពុងដំណើរការ។ សូមរង់ចាំ...");
            return;
        }
        show("កំពុងភ្ជាប់ទៅ Native Engine Probe ដើម្បីសាកល្បងសំឡេង KHM R8...");
        Intent intent = new Intent(this, LegacyEngineProbeService.class);
        try {
            boolean bound = bindService(intent, engineProbeConnection, Context.BIND_AUTO_CREATE);
            engineProbeBound = bound;
            if (!bound) {
                show("មិនអាចចាប់ផ្ដើម Native Engine Probe បានទេ។ Android មិនអនុញ្ញាតឱ្យភ្ជាប់ Service។");
            }
        } catch (Exception error) {
            engineProbeBound = false;
            show("ចាប់ផ្ដើម Native Engine Probe មិនបាន៖ "
                    + error.getClass().getSimpleName() + " - " + error.getMessage());
        }
    }

    /**
     * Ask Android's public TextToSpeech client API what voices this package
     * actually publishes. This separates service discovery failures from
     * OEM Settings UI rendering/filtering problems without initializing JNI.
     */
    private void inspectAndroidTtsVoices() {
        show(tx("កំពុងពិនិត្យបញ្ជី Voice ដែល Android ទទួលបាន...",
                "Checking voices reported by Android..."));
        selfTestTts = new TextToSpeech(this, result -> {
            StringBuilder report = new StringBuilder();
            report.append("TTS init result: ").append(result).append("\\n");
            report.append("Engine package: ").append(getPackageName()).append("\\n");
            if (result != TextToSpeech.SUCCESS) {
                report.append("ERROR: Android could not bind to this TTS service.");
            } else {
                try {
                    java.util.Set<Voice> voices = selfTestTts == null
                            ? null : selfTestTts.getVoices();
                    if (voices == null) {
                        report.append("ERROR: getVoices() returned null.");
                    } else {
                        report.append("Voice count: ").append(voices.size()).append("\\n");
                        for (Voice voice : voices) {
                            Locale locale = voice.getLocale();
                            report.append("Voice ID: ").append(voice.getName())
                                    .append(" | Locale: ")
                                    .append(locale == null ? "null" : locale.toLanguageTag())
                                    .append(" | ISO3: ");
                            if (locale != null) {
                                try { report.append(locale.getISO3Language()); }
                                catch (Exception ignored) { report.append("unavailable"); }
                                report.append("-");
                                try { report.append(locale.getISO3Country()); }
                                catch (Exception ignored) { report.append("unavailable"); }
                            }
                            report.append("\\n");
                        }
                    }
                    int availability = selfTestTts == null ? TextToSpeech.ERROR
                            : selfTestTts.isLanguageAvailable(new Locale("km", "KH"));
                    report.append("km-KH availability: ").append(availability);
                } catch (Exception error) {
                    report.append("Inspection error: ").append(error.getClass().getSimpleName())
                            .append(" - ").append(error.getMessage());
                }
            }
            if (selfTestTts != null) {
                selfTestTts.shutdown();
                selfTestTts = null;
            }
            runOnUiThread(() -> show(report.toString()));
        }, getPackageName());
        // Assign the instance before the asynchronous init callback runs.
        // TextToSpeech constructor returns immediately; callback executes later.
        // The instance is captured through the field below by using a local holder.
    }

    // This screen reports package files only; native loading is isolated to the TTS/probe process.
    private void refreshRuntimeStatus() {
        if (runtimeStatus == null) return;
        main.post(() -> {
            if (runtimeStatus != null) runtimeStatus.setText(tx("កំពុងពិនិត្យ...","Checking..."));
        });
        new Thread(() -> {
            KhmerR8Runtime.Status runtime = KhmerR8Runtime.inspect(this);
            StringBuilder report = new StringBuilder();
            report.append(runtime.modelPresent
                    ? "✓ កញ្ចប់ទិន្នន័យ KHM R8៖ បានដំឡើង និងផ្ទៀងផ្ទាត់\n"
                    : "✗ កញ្ចប់ទិន្នន័យ KHM R8៖ មិនទាន់មាន ឬមិនពេញលេញ\n");
            report.append("ℹ Native Library៖ មិនទាន់ផ្ទុកក្នុងកម្មវិធីមេទេ (ដើម្បីការពារការគាំង)\n");
            report.append("ℹ Native Engine៖ នឹងផ្ទុកនៅក្នុង Process ដាច់ដោយឡែក នៅពេលសាកល្បងសំឡេង\n");
            report.append("ព័ត៌មាន៖ ").append(runtime.detail);
            main.post(() -> {
                if (runtimeStatus != null) runtimeStatus.setText(translateStatus(report.toString()));
            });
        }, "khm-r8-status").start();
    }

    
    private String translateStatus(String value) {
        if (!isEnglishUi()) return value;
        String[][] pairs = {

            {"កំពុងផ្ទុក Native Engine និងពិនិត្យ pipeline ក្នុង process ដាច់ដោយឡែក...", "Loading the native engine and checking its pipeline in an isolated process..."},
            {"មិនអាចផ្ញើសំណើទៅ Native Engine Probe បានទេ៖ ", "Could not send a request to the native engine probe: "},
            {"Native Engine Probe បានបិទ ឬគាំង។ ដំណាក់កាលចុងក្រោយ៖ ", "Native engine probe stopped or crashed. Last stage: "},
            {"រកមិនឃើញកំណត់ត្រាការទាញយក។ សូមពិនិត្យ Notification ឬសាកម្ដងទៀត។", "Download record not found. Check notifications or try again."},
            {"ការទាញយកត្រូវបានផ្អាក។ កូដ៖ ", "Download paused. Code: "},
            {"កំពុងទាញយក Khmer TTS By Kula៖ ", "Downloading Khmer TTS By Kula: "},
            {"កំពុងរង់ចាំ Android Download Manager ចាប់ផ្ដើមទាញយក...", "Waiting for Android Download Manager to start..."},
            {"មិនអាចពិនិត្យស្ថានភាពទាញយក៖ ", "Could not check download status: "},
            {"តេស្តតំណបរាជ័យ៖ ", "Connection test failed: "},
            {"មានការទាញយកកំពុងដំណើរការ។ សូមរង់ចាំ...", "A download is already in progress. Please wait..."},
            {"បានចាប់ផ្ដើមការទាញយក។ កម្មវិធីនឹងបង្ហាញវឌ្ឍនភាព និងលទ្ធផលដោយស្វ័យប្រវត្តិ។", "Download started. Progress and results will appear automatically."},
            {"ចាប់ផ្ដើមទាញយកមិនបាន៖ ", "Could not start download: "},
            {"Android Download Manager បរាជ័យ។ Error code: ", "Android Download Manager failed. Error code: "},
            {"មិនអាចអានលទ្ធផលទាញយក៖ ", "Could not read download result: "},
            {"ទាញយកចប់ហើយ។ កំពុងពិនិត្យ និងនាំចូល Khmer TTS By Kula...", "Download complete. Validating and importing Khmer TTS By Kula..."},
            {"ទាញយកបាន ប៉ុន្តែនាំចូលមិនបាន៖ ", "Downloaded, but import failed: "},
            {"មិនអាចចាប់ផ្ដើម Khmer TTS By Kula TTS បានទេ។ កូដ៖ ", "Could not start Khmer TTS By Kula TTS. Code: "},
            {"Khmer TTS By Kula មិនទាន់ទទួលភាសា km-KH ទេ។ កូដ៖ ", "Khmer TTS By Kula does not support km-KH yet. Code: "},
            {"Khmer TTS By Kula មិនអាចចាប់ផ្ដើមអានបានទេ។ កូដ៖ ", "Khmer TTS By Kula could not start speaking. Code: "},
            {"កំពុងនាំចូលកញ្ចប់សំឡេង...", "Importing voice package..."},
            {"នាំចូលមិនបាន៖ ", "Import failed: "},
            {"នាំចូល Khmer TTS By Kula បានជោគជ័យ។", "Khmer TTS By Kula imported successfully."},
            {"ទាញយក និងនាំចូលបានជោគជ័យ។", "Download and import completed successfully."},
            {"កំពុងពិនិត្យ...", "Checking..."},
            {"Native Library៖ មិនទាន់ផ្ទុកក្នុងកម្មវិធីមេទេ (ដើម្បីការពារការគាំង)", "Native library: deferred from the main app process for crash isolation"},
            {"Native Engine៖ នឹងផ្ទុកនៅក្នុង Process ដាច់ដោយឡែក នៅពេលសាកល្បងសំឡេង", "Native engine: loads in an isolated process when speech is tested"},
            {"កំពុងសាកល្បងតំណ Google R8...", "Testing the Google R8 connection..."},
            {"កំពុងចាប់ផ្ដើមសេវា Khmer TTS By Kula...", "Starting Khmer TTS By Kula..."},
            {"សូមបញ្ចូលអត្ថបទខ្មែរជាមុនសិន។", "Please enter Khmer text first."},
            {"បានផ្ញើប្រយោគសាកល្បងទៅ Khmer TTS By Kula។", "Sent the Khmer test sentence to Khmer TTS By Kula."},
            {"ទាញយក និងនាំចូលបានជោគជ័យ។", "Download and import completed successfully."},
            {"បានរក្សាទុកឯកសារសំឡេង WAV រួចរាល់។", "WAV audio file saved successfully."},
            {"កំពុងបម្លែងអត្ថបទទៅជាសំឡេង WAV...", "Converting text to WAV audio..."},
            {"ម៉ាស៊ីនសំឡេងខ្មែរមិនទាន់រួចរាល់ទេ។", "The Khmer speech engine is not ready."},
            {"បង្កើត WAV មិនបាន ឬឯកសារទទេ។", "WAV creation failed or produced an empty file."},
            {"រក្សាទុក WAV មិនបាន៖ ", "Could not save WAV: "},
            {"បង្កើត WAV មិនបាន៖ ", "Could not create WAV: "},
            {"កំពុងពិនិត្យកញ្ចប់សំឡេង និង Native Runtime...", "Checking voice package and native runtime..."},
            {"ស្ថានភាព៖ រង់ចាំការសាកល្បង", "Status: Waiting for a test"}
        };
        String translated = value;
        for (String[] pair : pairs) translated = translated.replace(pair[0], pair[1]);
        translated = translated.replace("កញ្ចប់ទិន្នន័យ KHM R8៖ បានដំឡើង និងផ្ទៀងផ្ទាត់", "KHM R8 voice data: installed and verified")
                .replace("កញ្ចប់ទិន្នន័យ KHM R8៖ មិនទាន់មាន ឬមិនពេញលេញ", "KHM R8 voice data: missing or incomplete")
                .replace("Native Library៖ បានផ្ទុក", "Native library: loaded")
                .replace("Native Library៖ មិនអាចផ្ទុកបាន", "Native library: failed to load")
                .replace("ម៉ាស៊ីនសំយោគ KHM R8៖ មិនទាន់រួចរាល់", "KHM R8 synthesis engine: not ready")
                .replace("ព័ត៌មាន៖ ", "Details: ");
        return translated;
    }

    private void show(String s) {
        main.post(() -> {
            if (status != null) status.setText(tx("ស្ថានភាព៖ ", "Status: ") + translateStatus(s));
        });
    }


    /** Install the KHM R8 archive bundled inside this APK on first launch. */
    private void installBundledVoice() {
        if (processingDownload) {
            show("កំពុងដំឡើងទិន្នន័យសំឡេងរួចហើយ។ សូមរង់ចាំ...");
            return;
        }
        processingDownload = true;
        show("កំពុងដំឡើងទិន្នន័យសំឡេង KHM R8 ពីក្នុង APK...");
        new Thread(() -> {
            File bundled = new File(getCacheDir(), "bundled-khm-r8.zip");
            try {
                if (KhmerR8Runtime.hasValidModelFiles(this)) {
                    main.post(() -> {
                        processingDownload = false;
                        show("ទិន្នន័យសំឡេង KHM R8 មានរួចហើយក្នុងទូរស័ព្ទ។ មិនចាំបាច់ទាញយកទេ។");
                        refreshRuntimeStatus();
                    });
                    return;
                }
                long size = 0L;
                try (InputStream in = getAssets().open("khm-r8.zip");
                     FileOutputStream out = new FileOutputStream(bundled)) {
                    byte[] buffer = new byte[16384];
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        size += count;
                        if (size > 16L * 1024L * 1024L) {
                            throw new IllegalArgumentException("Bundled KHM R8 archive exceeds safety limit");
                        }
                        out.write(buffer, 0, count);
                    }
                    out.getFD().sync();
                }
                int files = VoicePackageInstaller.install(bundled, getFilesDir());
                final long installedSize = size;
                main.post(() -> {
                    processingDownload = false;
                    show("បានដំឡើងទិន្នន័យ KHM R8 ពីក្នុង APK ជោគជ័យ។ Files: "
                            + files + " | " + installedSize + " bytes។");
                    refreshRuntimeStatus();
                    if (bundled.exists()) bundled.delete();
                });
            } catch (Exception error) {
                String detail = error.getClass().getSimpleName()
                        + (error.getMessage() == null ? "" : " - " + error.getMessage());
                main.post(() -> {
                    processingDownload = false;
                    show("ដំឡើងទិន្នន័យសំឡេងក្នុង APK មិនបាន៖ " + detail);
                    if (bundled.exists()) bundled.delete();
                    refreshRuntimeStatus();
                });
            }
        }, "khm-r8-bundled-install").start();
    }

    /**
     * Select the exact km-KH voice published by this app's own TTS service.
     * Prefer setVoice() so Android does not silently choose a different voice
     * for the same locale; retain setLanguage() as a compatibility fallback.
     */
    private void showAbout() {
        String message = tx(
                "បង្កើតដោយ៖ Kula\n\nគោលបំណង៖ ផ្ដល់ម៉ាស៊ីនសំឡេងខ្មែរដល់ Android Text-to-Speech ដើម្បីប្រើជាមួយ TalkBack និងកម្មវិធីអានអេក្រង់។\n\nមុខងារ៖ ម៉ាស៊ីនសំឡេង KHM R8 សម្រាប់អានអត្ថបទតាមការហៅរបស់ Android TTS។\n\nរក្សាសិទ្ធិគ្រប់យ៉ាង © 2026 Kula។",
                "Created by: Kula\n\nPurpose: Provide a Khmer speech engine for Android Text-to-Speech, TalkBack, and screen readers.\n\nFeatures: KHM R8 speech synthesis through Android TTS requests.\n\nAll rights reserved © 2026 Kula.");
        new AlertDialog.Builder(this)
                .setTitle(tx("អំពីកម្មវិធី Khmer TTS By Kula","About Khmer TTS By Kula"))
                .setMessage(message + "\n\nTelegram: @Kulaorgan")
                .setPositiveButton(tx("បិទ","Close"), (d, w) -> d.dismiss())
                .setNeutralButton(tx("ទាក់ទងតាម Telegram","Contact on Telegram"), (d, w) -> {
                    Intent telegram = new Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Kulaorgan"));
                    try { startActivity(telegram); }
                    catch (Exception error) { show(tx("មិនអាចបើក Telegram បានទេ។","Could not open Telegram.")); }
                }).show();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 41 && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            show("កំពុងនាំចូលកញ្ចប់សំឡេង...");
            new Thread(() -> importSelectedVoice(uri)).start();
        }
    }

    private void importSelectedVoice(Uri uri) {
        File temp = new File(getCacheDir(), "selected-khmer-voice.zip");
        try {
            long bytes = 0;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(temp)) {
                if (in == null) throw new IllegalStateException("Cannot open selected file");
                byte[] buffer = new byte[16384]; int n;
                while ((n = in.read(buffer)) != -1) { out.write(buffer, 0, n); bytes += n; }
                out.getFD().sync();
            }
            if (bytes < 1024) throw new IllegalArgumentException("Selected file is empty or too small");
            int files = VoicePackageInstaller.install(temp, getFilesDir());
            show("នាំចូល Khmer TTS By Kula បានជោគជ័យ។ Files: " + files + " | " + bytes + " bytes។");
            refreshRuntimeStatus();
        } catch (Exception e) {
            show("នាំចូលមិនបាន៖ " + e.getClass().getSimpleName() + " - " + e.getMessage()
                + "។ ត្រូវជ្រើស ZIP ដែលមាន km-kh-x-khm_8/voice_metadata។");
        } finally { if (temp.exists()) temp.delete(); }
    }

    @Override protected void onDestroy() {
        if (engineProbeBound) {
            try { unbindService(engineProbeConnection); } catch (IllegalArgumentException ignored) {}
            engineProbeBound = false;
        }
        if (selfTestTts != null) {
            selfTestTts.stop();
            selfTestTts.shutdown();
            selfTestTts = null;
        }
        super.onDestroy();
    }
}