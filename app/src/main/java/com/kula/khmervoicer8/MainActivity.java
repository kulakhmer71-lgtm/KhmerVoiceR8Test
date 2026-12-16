package com.kula.khmervoicer8;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.app.DownloadManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.IBinder;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.content.ComponentName;
import android.content.ServiceConnection;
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
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.io.File;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    private static final String VOICE_URL = "https://dl.google.com/edgedl/android/tts/v15/km-kh-x-khm-r8.zvoice";
    private TextView status;
    private TextView runtimeStatus;
    private EditText googleText;
    private GoogleTtsBridge googleTtsBridge;
    private final Handler main = new Handler(Looper.getMainLooper());
    private DownloadManager downloadManager;
    private long activeDownloadId = -1L;
    private boolean receiverRegistered = false;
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
        voiceTest.setText("៤. ពិនិត្យ Native Engine និង R8 Pipeline (ដំណាក់កាល ១)");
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
        note.setText("\nចំណាំ៖ ប៊ូតុងលេខ ៤ សាកតែការផ្ទុក Native Engine និង R8 Pipeline ក្នុង process ដាច់ដោយឡែក ដើម្បីកុំឱ្យការគាំង native បិទកម្មវិធីមេ។ វាមិនទាន់បង្កើតសំឡេង PCM ទេ។ ប៊ូតុងលេខ ៥ ប្រើ Google TTS របស់ទូរស័ព្ទដាច់ដោយឡែក មិនមែន KHM R8 ទេ។");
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
            KhmerR8Runtime.Status runtime = KhmerR8Runtime.inspect(this);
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
            report.append("ព័ត៌មាន៖ ").append(runtime.detail);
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
        KhmerR8Runtime.Status runtime = KhmerR8Runtime.inspect(this);
        if (!runtime.modelPresent) {
            show("មិនទាន់មានទិន្នន័យ Khmer R8 ត្រឹមត្រូវទេ៖ " + runtime.detail);
            return;
        }
        if (engineProbeBound) {
            show("ការពិនិត្យ Native Engine កំពុងដំណើរការ។ សូមរង់ចាំ...");
            return;
        }
        Intent intent = new Intent(this, LegacyEngineProbeService.class);
        engineProbeBound = bindService(intent, engineProbeConnection, Context.BIND_AUTO_CREATE);
        if (!engineProbeBound) {
            show("មិនអាចចាប់ផ្ដើម Native Engine Probe ដាច់ដោយឡែកបានទេ។");
        } else {
            show("បានចាប់ផ្ដើមការពិនិត្យ Native Engine ដាច់ដោយឡែក។ វានឹងពិនិត្យ Library និង R8 Pipeline ប៉ុណ្ណោះ មិនទាន់បង្កើតសំឡេងទេ។");
        }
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
        if (engineProbeBound) {
            try { unbindService(engineProbeConnection); } catch (IllegalArgumentException ignored) {}
            engineProbeBound = false;
        }
        if (googleTtsBridge != null) googleTtsBridge.shutdown();
        super.onDestroy();
    }
}