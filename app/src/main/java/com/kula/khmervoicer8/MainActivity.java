package com.kula.khmervoicer8;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipEntry;

public class MainActivity extends Activity {
    private static final String VOICE_URL = "https://redirector.gvt1.com/edgedl/android/tts/v15/km-kh-x-khm-r8.zvoice";
    private TextView status;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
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
        intro.setText("អាចនាំចូលកញ្ចប់ Khmer R8 ពីឯកសារក្នុងទូរស័ព្ទ ដោយមិនចាំបាច់ភ្ជាប់ម៉ាស៊ីនមេ។");
        intro.setTextSize(17);
        content.addView(intro);
        Button connect = new Button(this);
        connect.setText("១. សាកល្បងការតភ្ជាប់ម៉ាស៊ីនមេ");
        connect.setOnClickListener(v -> testConnection());
        content.addView(connect);
        Button download = new Button(this);
        download.setText("២. ទាញយក Khmer R8 ពីម៉ាស៊ីនមេ");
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
        status = new TextView(this);
        status.setTextSize(16);
        status.setText("ស្ថានភាព៖ រង់ចាំការសាកល្បង");
        content.addView(status);
        TextView note = new TextView(this);
        note.setText("\nចំណាំ៖ ការនាំចូលទិន្នន័យបាន មិនមានន័យថា TTS អាចសំយោគសំឡេងបានទេ។ Runtime សំយោគ Khmer R8 នៅមិនទាន់មាន។");
        note.setTextSize(14);
        content.addView(note);
        scroll.addView(content);
        root.addView(scroll);
        setContentView(root);
    }

    private void show(String s) { main.post(() -> status.setText("ស្ថានភាព៖ " + s)); }

    private HttpURLConnection openConnection(String method) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(VOICE_URL).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(25000);
        c.setReadTimeout(45000);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("User-Agent", "KhmerVoiceR8/0.2 (Android)");
        c.setRequestProperty("Accept", "*/*");
        c.setRequestProperty("Accept-Encoding", "identity");
        return c;
    }

    private void testConnection() {
        show("កំពុងសាកល្បង GET Range ទៅម៉ាស៊ីនមេ...");
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = openConnection("GET");
                c.setRequestProperty("Range", "bytes=0-0");
                int code = c.getResponseCode();
                String type = c.getContentType();
                String host = c.getURL().getHost();
                show("HTTP " + code + " | Server: " + host + " | Type: " + type);
            } catch (Exception e) {
                show("ភ្ជាប់ម៉ាស៊ីនមេមិនបាន៖ " + e.getClass().getSimpleName() + " - " + e.getMessage()
                    + "។ អ្នកអាចប្រើប៊ូតុងទី៣ នាំចូល ZIP ពីទូរស័ព្ទបាន។");
            } finally { if (c != null) c.disconnect(); }
        }).start();
    }

    private void downloadVoice() {
        show("កំពុងទាញយក Khmer R8...");
        new Thread(() -> {
            Exception last = null;
            for (int attempt = 1; attempt <= 3; attempt++) {
                HttpURLConnection c = null;
                try {
                    show("ការទាញយកលើកទី " + attempt + "/3...");
                    c = openConnection("GET");
                    int code = c.getResponseCode();
                    if (code < 200 || code >= 300) throw new Exception("HTTP " + code + " from " + c.getURL().getHost());
                    String type = c.getContentType();
                    if (type != null && type.toLowerCase().contains("text/html"))
                        throw new Exception("Server returned HTML instead of voice ZIP");
                    File out = new File(getFilesDir(), "km-kh-x-khm-r8.zvoice");
                    long total = 0;
                    try (InputStream in = c.getInputStream(); FileOutputStream fos = new FileOutputStream(out)) {
                        byte[] buf = new byte[16384]; int n;
                        while ((n = in.read(buf)) != -1) { fos.write(buf, 0, n); total += n; }
                        fos.getFD().sync();
                    }
                    if (total < 1024) throw new Exception("Downloaded file is too small: " + total + " bytes");
                    int files = VoicePackageInstaller.install(out, getFilesDir());
                    show("ទាញយក និងនាំចូលបាន។ Files: " + files + " | " + total + " bytes។");
                    return;
                } catch (Exception e) {
                    last = e;
                    if (attempt < 3) {
                        try { Thread.sleep(1200L * attempt); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
                    }
                } finally { if (c != null) c.disconnect(); }
            }
            show("ទាញយកពីម៉ាស៊ីនមេមិនបាន បន្ទាប់ពីសាកល្បង ៣ ដង៖ "
                + (last == null ? "Unknown error" : last.getClass().getSimpleName() + " - " + last.getMessage())
                + "។ សូមប្រើប៊ូតុងទី៣ ដើម្បីនាំចូល khm.zip ដោយផ្ទាល់។");
        }).start();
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
        } catch (Exception e) {
            show("នាំចូលមិនបាន៖ " + e.getClass().getSimpleName() + " - " + e.getMessage()
                + "។ ត្រូវជ្រើស ZIP ដែលមាន km-kh-x-khm_8/voice_metadata។");
        } finally { if (temp.exists()) temp.delete(); }
    }
}
