package com.kula.khmervoicer8;

import android.app.Activity;
import android.app.DownloadManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.database.Cursor;
import android.os.Environment;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import java.io.InputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private static final String VOICE_URL = "https://dl.google.com/edgedl/android/tts/v15/km-kh-x-khm-r8.zvoice";
    private TextView status;
    private TextView runtimeStatus;
    private android.media.AudioTrack neuralTrack;
    private EditText neuralText;
    private byte[] lastNeuralPcm;
    private EditText googleText;
    private GoogleTtsBridge googleTtsBridge;
    private final Handler main = new Handler(Looper.getMainLooper());
    private DownloadManager downloadManager;
    private long activeDownloadId = -1L;
    private boolean receiverRegistered = false;
    private boolean processingDownload = false;

    private final Runnable downloadPoll = new Runnable() {
        @Override public void run() {
            if (activeDownloadId == -1L || processingDownload) return;
            DownloadManager.Query query = new DownloadManager.Query().setFilterById(activeDownloadId);
            try (Cursor cursor = downloadManager.query(query)) {
                if (cursor == null || !cursor.moveToFirst()) {
                    activeDownloadId = -1L;
                    show("រកមិនឃើញកំណត់ត្រាការទាញយក។ សូមពិនិត្យ Notification ឬសាកម្ដងទៀត។");
                    return;
                }
                int statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
                int reasonCol = cursor.getColumnIndex(DownloadManager.COLUMN_REASON);
                int downloadedCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
                int totalCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                int state = cursor.getInt(statusCol);
                long downloaded = cursor.getLong(downloadedCol);
                long total = cursor.getLong(totalCol);
                if (state == DownloadManager.STATUS_SUCCESSFUL || state == DownloadManager.STATUS_FAILED) {
                    processingDownload = true;
                    finishVoiceDownload(activeDownloadId);
                    return;
                }
                if (state == DownloadManager.STATUS_PAUSED) {
                    show("ការទាញយកត្រូវបានផ្អាក។ កូដ៖ " + cursor.getInt(reasonCol));
                } else if (state == DownloadManager.STATUS_RUNNING) {
                    String progress = total > 0 ? (downloaded * 100L / total) + "%" : downloaded + " bytes";
                    show("កំពុងទាញយក Khmer R8៖ " + progress + " (" + downloaded + "/" + total + " bytes)");
                } else {
                    show("កំពុងរង់ចាំ Android Download Manager ចាប់ផ្ដើមទាញយក...");
                }
            } catch (Exception error) {
                show("មិនអាចពិនិត្យស្ថានភាពទាញយក៖ " + error.getClass().getSimpleName());
            }
            if (activeDownloadId != -1L) main.postDelayed(this, 1000L);
        }
    };

    private final BroadcastReceiver downloadReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) return;
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
            if (id != activeDownloadId || processingDownload) return;
            processingDownload = true;
            finishVoiceDownload(id);
        }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        downloadManager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        registerDownloadReceiver();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Khmer Voice R8");
        title.setTextSize(25);
        content.addView(title);
        TextView intro = new TextView(this);
        intro.setText("អាចនាំចូលកញ្ចប់ Khmer R8 ពីឯកសារក្នុងទូរស័ព្ទ ឬទាញយកតាមប្រព័ន្ធ Android។");
        intro.setTextSize(17);
        content.addView(intro);
        Button connect = new Button(this);
        connect.setText("១. សាកល្បងការតភ្ជាប់ម៉ាស៊ីនមេ Google");
        connect.setOnClickListener(v -> testConnection());
        content.addView(connect);
        Button download = new Button(this);
        download.setText("២. ទាញយក Khmer R8 តាម Android Download Manager");
        download.setOnClickListener(v -> downloadVoice());
        content.addView(download);
        Button choose = new Button(this);
        choose.setText("៣. ជ្រើសរើស ZIP / ZVOICE ដើម្បីនាំចូល");
        choose.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, 41);
        });
        content.addView(choose);
        Button voiceTest = new Button(this);
        voiceTest.setText("៤. សាកល្បងសំឡេងខ្មែរ");
        voiceTest.setOnClickListener(v -> testKhmerVoice());
        content.addView(voiceTest);
        status = new TextView(this);
        status.setTextSize(16);
        status.setText("ស្ថានភាព៖ រង់ចាំការសាកល្បង");
        content.addView(status);

        TextView runtimeTitle = new TextView(this);
        runtimeTitle.setText("\nស្ថានភាពម៉ាស៊ីន Khmer R8 ដើម");
        runtimeTitle.setTextSize(19);
        content.addView(runtimeTitle);
        runtimeStatus = new TextView(this);
        runtimeStatus.setTextSize(15);
        runtimeStatus.setText("កំពុងពិនិត្យកញ្ចប់សំឡេង និង Native Runtime...");
        content.addView(runtimeStatus);
        Button refreshRuntime = new Button(this);
        refreshRuntime.setText("ធ្វើបច្ចុប្បន្នភាពស្ថានភាព Khmer R8");
        refreshRuntime.setOnClickListener(v -> refreshRuntimeStatus());
        content.addView(refreshRuntime);

        Button downloadNeural = new Button(this);
        downloadNeural.setText("៦. ទាញយកម៉ាស៊ីនសំយោគខ្មែរពិត (ប្រហែល 115 MB)");
        downloadNeural.setOnClickListener(v -> downloadNeuralModel());
        content.addView(downloadNeural);
        Button testNeural = new Button(this);
        testNeural.setText("៧. បង្កើត និងស្ដាប់សំឡេងខ្មែរពិត");
        testNeural.setOnClickListener(v -> testNeuralVoice());
        content.addView(testNeural);
        Button saveNeural = new Button(this);
        saveNeural.setText("៨. រក្សាទុកសំឡេងដែលបានបង្កើតជា WAV");
        saveNeural.setOnClickListener(v -> saveNeuralWav());
        content.addView(saveNeural);
        TextView neuralNote = new TextView(this);
        neuralNote.setText("ម៉ាស៊ីន Neural Khmer ដំណើរការក្នុងទូរស័ព្ទដោយមិនចាំបាច់អ៊ីនធឺណិត បន្ទាប់ពីទាញយកម៉ូដែលម្តងរួច។ វាជាសំឡេងស្ត្រី Khmer VITS ដាច់ដោយឡែកពី Google R8។");
        neuralNote.setTextSize(14);
        content.addView(neuralNote);
        neuralText = new EditText(this);
        neuralText.setText("សួស្តី ខ្ញុំស្រឡាញ់ភាសាខ្មែរ។");
        neuralText.setHint("បញ្ចូលអត្ថបទខ្មែរដែលចង់ឱ្យម៉ាស៊ីនអាន");
        content.addView(neuralText);

        googleTtsBridge = new GoogleTtsBridge(this);
        TextView googleTitle = new TextView(this);
        googleTitle.setText("\nសាកល្បង Google TTS របស់ទូរស័ព្ទ (ដាច់ដោយឡែកពី KHM R8)");
        googleTitle.setTextSize(19);
        content.addView(googleTitle);
        googleText = new EditText(this);
        googleText.setText("សួស្តី ខ្ញុំស្រឡាញ់ភាសាខ្មែរ។");
        googleText.setHint("បញ្ចូលអត្ថបទខ្មែរដែលចង់ឱ្យអាន");
        content.addView(googleText);
        Button googleTest = new Button(this);
        googleTest.setText("៥. សាកល្បង Google TTS របស់ទូរស័ព្ទ (មិនមែន KHM R8)");
        googleTest.setOnClickListener(v -> googleTtsBridge.speakKhmer(
                googleText.getText().toString(), this::show));
        content.addView(googleTest);
        TextView note = new TextView(this);
        note.setText("\nចំណាំសំខាន់៖ ប៊ូតុងលេខ ៥ ប្រើ Google TTS ដែលបានដំឡើងក្នុងទូរស័ព្ទប៉ុណ្ណោះ។ វាមិនប្រើទិន្នន័យ KHM R8 ដែលបាននាំចូលទេ។ ប៊ូតុងលេខ ៤ ពិនិត្យ Native Runtime របស់ KHM R8 ដាច់ដោយឡែក។ KHM R8 Runtime ពិតប្រាកដមិនទាន់បានបញ្ចូលទេ។");
        note.setTextSize(14);
        content.addView(note);
        scroll.addView(content);
        root.addView(scroll);
        setContentView(root);
        refreshRuntimeStatus();
    }

    private void refreshRuntimeStatus() {
        if (runtimeStatus == null) return;
        main.post(() -> {
            if (runtimeStatus != null) runtimeStatus.setText("កំពុងពិនិត្យ...");
        });
        new Thread(() -> {
            KhmerR8Runtime.Status runtime = KhmerR8Runtime.inspect(getFilesDir());
            StringBuilder report = new StringBuilder();
            report.append(runtime.modelPresent
                    ? "✓ កញ្ចប់ទិន្នន័យ KHM R8៖ បានដំឡើង និងផ្ទៀងផ្ទាត់\n"
                    : "✗ កញ្ចប់ទិន្នន័យ KHM R8៖ មិនទាន់មាន ឬមិនពេញលេញ\n");
            report.append(runtime.nativeLoaded
                    ? "✓ Native Library៖ បានផ្ទុក\n"
                    : "✗ Native Library៖ មិនអាចផ្ទុកបាន\n");
            report.append(runtime.ready
                    ? "✓ Native Runtime៖ រាយការណ៍ថារួចរាល់ (ត្រូវសាកល្បងសំឡេងជាក់ស្ដែង)\n"
                    : "✗ ម៉ាស៊ីនសំយោគ KHM R8៖ មិនទាន់រួចរាល់\n");
            boolean neuralReady = KhmerNeuralTtsRuntime.isReady(getFilesDir());
            report.append(neuralReady
                    ? "\n✓ Khmer Neural VITS៖ ម៉ូដែលបានដំឡើងរួចរាល់ (22050 Hz)"
                    : "\n✗ Khmer Neural VITS៖ មិនទាន់បានទាញយកម៉ូដែល");
            report.append("\nព័ត៌មាន R8៖ ").append(runtime.detail);
            main.post(() -> {
                if (runtimeStatus != null) runtimeStatus.setText(report.toString());
            });
        }, "khm-r8-status").start();
    }

    private void registerDownloadReceiver() {
        if (receiverRegistered) return;
        IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        // DownloadManager sends this completion broadcast from its own package.
        // EXPORTED is required on Android versions that treat it as an external sender;
        // the receiver still accepts only the exact active download ID.
        ContextCompat.registerReceiver(
                this, downloadReceiver, filter, ContextCompat.RECEIVER_EXPORTED);
        receiverRegistered = true;
    }

    private void show(String s) { main.post(() -> status.setText("ស្ថានភាព៖ " + s)); }

    private void testConnection() {
        show("កំពុងសាកល្បងតំណ Google R8...");
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(VOICE_URL).openConnection();
                c.setRequestMethod("GET");
                c.setConnectTimeout(30000);
                c.setReadTimeout(30000);
                c.setInstanceFollowRedirects(true);
                c.setRequestProperty("Range", "bytes=0-0");
                c.setRequestProperty("User-Agent", "AndroidDownloadManager/KhmerVoiceR8");
                c.setRequestProperty("Accept-Encoding", "identity");
                int code = c.getResponseCode();
                show("HTTP " + code + " | Server: " + c.getURL().getHost()
                    + " | Type: " + c.getContentType());
            } catch (Exception e) {
                show("តេស្តតំណបរាជ័យ៖ " + e.getClass().getSimpleName() + " - " + e.getMessage()
                    + "។ ការទាញយកពេញលេញប្រើ Android Download Manager ដាច់ដោយឡែក។");
            } finally { if (c != null) c.disconnect(); }
        }).start();
    }

    private void downloadVoice() {
        try {
            if (activeDownloadId != -1L) {
                show("មានការទាញយកកំពុងដំណើរការ។ សូមរង់ចាំ...");
                return;
            }
            File folder = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (folder == null) throw new IllegalStateException("Android download storage unavailable");
            File old = new File(folder, "km-kh-x-khm-r8.zvoice");
            if (old.exists()) old.delete();
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(VOICE_URL));
            request.setTitle("Khmer Voice R8");
            request.setDescription("ទាញយកទិន្នន័យសំឡេងខ្មែរ Google R8");
            request.setMimeType("application/zip");
            request.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI
                | DownloadManager.Request.NETWORK_MOBILE);
            request.setAllowedOverRoaming(false);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS,
                "km-kh-x-khm-r8.zvoice");
            activeDownloadId = downloadManager.enqueue(request);
            show("បានចាប់ផ្ដើមការទាញយក។ កម្មវិធីនឹងបង្ហាញវឌ្ឍនភាព និងលទ្ធផលដោយស្វ័យប្រវត្តិ។");
            main.removeCallbacks(downloadPoll);
            main.post(downloadPoll);
        } catch (Exception e) {
            activeDownloadId = -1L;
            show("ចាប់ផ្ដើមទាញយកមិនបាន៖ " + e.getClass().getSimpleName() + " - " + e.getMessage());
        }
    }

    private void finishVoiceDownload(long id) {
        // Stop polling while the completed archive is copied and validated in the background.
        main.removeCallbacks(downloadPoll);
        final String localUri;
        try (Cursor cursor = downloadManager.query(
                new DownloadManager.Query().setFilterById(id))) {
            if (cursor == null || !cursor.moveToFirst()) {
                throw new IllegalStateException("Download record not found");
            }
            int statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
            int reasonCol = cursor.getColumnIndex(DownloadManager.COLUMN_REASON);
            int localCol = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI);
            int statusValue = cursor.getInt(statusCol);
            if (statusValue != DownloadManager.STATUS_SUCCESSFUL) {
                int reason = cursor.getInt(reasonCol);
                activeDownloadId = -1L;
                processingDownload = false;
                show("Android Download Manager បរាជ័យ។ Error code: " + reason
                    + "។ សូមសាកម្ដងទៀត ឬនាំចូល khm.zip ពីទូរស័ព្ទ។");
                return;
            }
            localUri = cursor.getString(localCol);
            if (localUri == null) {
                throw new IllegalStateException("Download Manager returned no local URI");
            }
        } catch (Exception e) {
            activeDownloadId = -1L;
            processingDownload = false;
            show("មិនអាចអានលទ្ធផលទាញយក៖ " + e.getClass().getSimpleName()
                + " - " + e.getMessage());
            return;
        }

        show("ទាញយកចប់ហើយ។ កំពុងពិនិត្យ និងនាំចូល Khmer R8...");
        new Thread(() -> {
            File downloaded = new File(getCacheDir(), "downloaded-khm-r8.zvoice");
            try {
                // DownloadManager may expose a content:// URI on modern Android.
                // Stream it via ContentResolver instead of treating its path as a File.
                Uri downloadedUri = Uri.parse(localUri);
                long size = 0L;
                try (InputStream in = getContentResolver().openInputStream(downloadedUri);
                     FileOutputStream out = new FileOutputStream(downloaded)) {
                    if (in == null) {
                        throw new IllegalStateException("Cannot open Download Manager result URI");
                    }
                    byte[] buffer = new byte[16384];
                    int count;
                    while ((count = in.read(buffer)) != -1) {
                        size += count;
                        if (size > 64L * 1024L * 1024L) {
                            throw new IllegalArgumentException("Downloaded voice archive exceeds size limit");
                        }
                        out.write(buffer, 0, count);
                    }
                    out.getFD().sync();
                }
                if (size < 1024L) {
                    throw new IllegalStateException("Downloaded voice file is empty or too small");
                }

                int files = VoicePackageInstaller.install(downloaded, getFilesDir());
                final long installedSize = size;
                main.post(() -> {
                    activeDownloadId = -1L;
                    processingDownload = false;
                    show("ទាញយក និងនាំចូលបានជោគជ័យ។ Files: " + files
                        + " | " + installedSize + " bytes។");
                    refreshRuntimeStatus();
                    if (downloaded.exists()) downloaded.delete();
                });
            } catch (Exception e) {
                final String error = e.getClass().getSimpleName() + " - " + e.getMessage();
                main.post(() -> {
                    activeDownloadId = -1L;
                    processingDownload = false;
                    show("ទាញយកបាន ប៉ុន្តែនាំចូលមិនបាន៖ " + error);
                    if (downloaded.exists()) downloaded.delete();
                });
            }
        }, "khmer-r8-import").start();
    }

    private void testKhmerVoice() {
        KhmerR8Runtime.Status runtime = KhmerR8Runtime.inspect(getFilesDir());
        if (!runtime.modelPresent) {
            show("មិនទាន់មានទិន្នន័យ Khmer R8 ត្រឹមត្រូវទេ៖ " + runtime.detail);
            return;
        }
        if (!runtime.nativeLoaded) {
            show("ទិន្នន័យ Khmer R8 ត្រូវបានដំឡើងហើយ ប៉ុន្តែ Native Synthesis Engine មិនទាន់មាន៖ "
                    + runtime.detail);
            return;
        }
        if (!runtime.ready) {
            show("បានរកឃើញទិន្នន័យ KHM R8 និង Native Library ប៉ុន្តែម៉ាស៊ីនបង្កើតសំឡេង R8 មិនទាន់មាន។ "
                    + "ស្ថានភាពលម្អិត៖ " + runtime.detail);
            return;
        }

        byte[] pcm = KhmerR8Runtime.synthesize(
                "សួស្តី ខ្ញុំស្រឡាញ់ភាសាខ្មែរ។",
                new File(getFilesDir(), "voice/km-kh-x-khm_8"));
        if (pcm == null || pcm.length < 2 || (pcm.length & 1) != 0) {
            show("Native Runtime មិនបានបង្កើតទិន្នន័យ PCM16 ត្រឹមត្រូវទេ។");
            return;
        }
        show("Runtime បានបង្កើតទិន្នន័យ PCM16 ចំនួន " + pcm.length
                + " bytes។ ត្រូវសាកល្បងសំឡេងលើឧបករណ៍ជាក់ស្ដែងបន្តទៀត។");
    }

    private void saveNeuralWav() {
        byte[] pcm = lastNeuralPcm;
        if (pcm == null || pcm.length < 2) {
            show("សូមបង្កើតសំឡេងជាមុនសិន ទើបអាចរក្សាទុក WAV បាន។");
            return;
        }
        File music = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        if (music == null) {
            show("មិនអាចចូលទីតាំងរក្សាទុកសំឡេងបានទេ។");
            return;
        }
        File folder = new File(music, "KhmerVoice");
        if (!folder.exists() && !folder.mkdirs()) {
            show("មិនអាចបង្កើតថត KhmerVoice សម្រាប់ WAV បានទេ។");
            return;
        }
        File output = new File(folder, "khmer-tts-" + System.currentTimeMillis() + ".wav");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            writeAscii(stream, "RIFF");
            writeIntLittleEndian(stream, 36 + pcm.length);
            writeAscii(stream, "WAVE");
            writeAscii(stream, "fmt ");
            writeIntLittleEndian(stream, 16);
            writeShortLittleEndian(stream, 1);
            writeShortLittleEndian(stream, 1);
            writeIntLittleEndian(stream, KhmerNeuralTtsRuntime.SAMPLE_RATE);
            writeIntLittleEndian(stream, KhmerNeuralTtsRuntime.SAMPLE_RATE * 2);
            writeShortLittleEndian(stream, 2);
            writeShortLittleEndian(stream, 16);
            writeAscii(stream, "data");
            writeIntLittleEndian(stream, pcm.length);
            stream.write(pcm);
            stream.getFD().sync();
            show("បានរក្សាទុក WAV រួចរាល់៖ " + output.getAbsolutePath());
        } catch (Exception error) {
            show("រក្សាទុក WAV បរាជ័យ៖ " + error.getMessage());
        }
    }

    private static void writeAscii(FileOutputStream stream, String value) throws Exception {
        stream.write(value.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    private static void writeIntLittleEndian(FileOutputStream stream, int value) throws Exception {
        stream.write(value & 0xff);
        stream.write((value >>> 8) & 0xff);
        stream.write((value >>> 16) & 0xff);
        stream.write((value >>> 24) & 0xff);
    }

    private static void writeShortLittleEndian(FileOutputStream stream, int value) throws Exception {
        stream.write(value & 0xff);
        stream.write((value >>> 8) & 0xff);
    }

    private void downloadNeuralModel() {
        show("កំពុងទាញយកម៉ូដែល Khmer Neural 115 MB...");
        new Thread(() -> {
            try {
                KhmerNeuralTtsRuntime.ensureDownloaded(getFilesDir(), (downloaded, total) -> {
                    if (downloaded % (1024L * 1024L) < 65536L) {
                        long percent = total > 0 ? downloaded * 100L / total : -1L;
                        show("កំពុងទាញយក Khmer Neural៖ "
                                + (percent >= 0 ? percent + "%" : downloaded + " bytes"));
                    }
                });
                show("ទាញយក និងផ្ទៀងផ្ទាត់ម៉ូដែលបានជោគជ័យ។ អាចសាកល្បងសំឡេងបានហើយ។");
                refreshRuntimeStatus();
            } catch (Exception error) {
                show("ទាញយកម៉ូដែលមិនបាន៖ " + error.getClass().getSimpleName()
                        + " - " + error.getMessage());
            }
        }, "khmer-neural-download").start();
    }

    private void testNeuralVoice() {
        show("កំពុងបង្កើតសំឡេងខ្មែរ...");
        new Thread(() -> {
            try {
                String text = neuralText.getText().toString();
                byte[] pcm = KhmerNeuralTtsRuntime.synthesize(text, getFilesDir());
                if (pcm == null || pcm.length < 2 || (pcm.length & 1) != 0) {
                    throw new IllegalStateException("ម៉ាស៊ីនមិនបានបង្កើត PCM16 ត្រឹមត្រូវ");
                }
                main.post(() -> {
                    try {
                        lastNeuralPcm = pcm;
                        if (neuralTrack != null) {
                            neuralTrack.stop();
                            neuralTrack.release();
                        }
                        neuralTrack = new android.media.AudioTrack(
                                android.media.AudioManager.STREAM_MUSIC,
                                KhmerNeuralTtsRuntime.SAMPLE_RATE,
                                android.media.AudioFormat.CHANNEL_OUT_MONO,
                                android.media.AudioFormat.ENCODING_PCM_16BIT,
                                pcm.length,
                                android.media.AudioTrack.MODE_STATIC);
                        int written = neuralTrack.write(pcm, 0, pcm.length);
                        if (written != pcm.length) {
                            throw new IllegalStateException("AudioTrack accepted only "
                                    + written + " of " + pcm.length + " bytes");
                        }
                        neuralTrack.play();
                        show("បានបង្កើតសំឡេង PCM16 ពិត " + pcm.length
                                + " bytes និងកំពុងចាក់សំឡេង។");
                    } catch (Exception playbackError) {
                        show("បង្កើតបាន ប៉ុន្តែចាក់សំឡេងមិនបាន៖ "
                                + playbackError.getMessage());
                    }
                });
            } catch (Exception error) {
                show("សំយោគសំឡេងបរាជ័យ៖ " + error.getClass().getSimpleName()
                        + " - " + error.getMessage()
                        + "។ សូមទាញយកម៉ូដែលមុន ប្រសិនបើមិនទាន់បានទាញយក។");
            }
        }, "khmer-neural-synthesis").start();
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
            show("នាំចូល Khmer R8 បានជោគជ័យ។ Files: " + files + " | " + bytes + " bytes។");
            refreshRuntimeStatus();
        } catch (Exception e) {
            show("នាំចូលមិនបាន៖ " + e.getClass().getSimpleName() + " - " + e.getMessage()
                + "។ ត្រូវជ្រើស ZIP ដែលមាន km-kh-x-khm_8/voice_metadata។");
        } finally { if (temp.exists()) temp.delete(); }
    }

    @Override protected void onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(downloadReceiver); } catch (IllegalArgumentException ignored) {}
            receiverRegistered = false;
        }
        if (googleTtsBridge != null) googleTtsBridge.shutdown();
        if (neuralTrack != null) { neuralTrack.release(); neuralTrack = null; }
        KhmerNeuralTtsRuntime.close();
        super.onDestroy();
    }
}