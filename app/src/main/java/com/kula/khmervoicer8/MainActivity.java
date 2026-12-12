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
import android.widget.Toast;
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
        title.setText("សាកល្បង Khmer Voice R8");
        title.setTextSize(25);
        content.addView(title);
        TextView intro = new TextView(this);
        intro.setText("កម្មវិធីសាកល្បងទាញយក និងពិនិត្យកញ្ចប់សំឡេង Khmer R8 ប៉ុណ្ណោះ។");
        intro.setTextSize(17);
        content.addView(intro);
        Button connect = new Button(this);
        connect.setText("១. សាកល្បងការតភ្ជាប់");
        connect.setOnClickListener(v -> testConnection());
        content.addView(connect);
        Button download = new Button(this);
        download.setText("២. ទាញយក Khmer R8");
        download.setOnClickListener(v -> downloadVoice());
        content.addView(download);
        Button choose = new Button(this);
        choose.setText("៣. ជ្រើស ZIP / ZVOICE ដើម្បីពិនិត្យ");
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
        note.setText("\nចំណាំ៖ កម្មវិធីនេះមិនមែនជា TTS engine ទេ ហើយមិនអាចអានអត្ថបទជាសំឡេងបាននៅឡើយ។");
        note.setTextSize(14);
        content.addView(note);
        scroll.addView(content);
        root.addView(scroll);
        setContentView(root);
    }

    private void show(String s) { main.post(() -> status.setText("ស្ថានភាព៖ " + s)); }

    private void testConnection() {
        show("កំពុងពិនិត្យការតភ្ជាប់...");
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(VOICE_URL).openConnection();
                c.setRequestMethod("HEAD");
                c.setConnectTimeout(15000);
                c.setReadTimeout(15000);
                c.setInstanceFollowRedirects(true);
                int code = c.getResponseCode();
                String type = c.getContentType();
                show("HTTP " + code + " | Content-Type: " + type + " | URL: " + c.getURL());
            } catch (Exception e) { show("ការតភ្ជាប់បរាជ័យ៖ " + e.getClass().getSimpleName() + " - " + e.getMessage()); }
            finally { if (c != null) c.disconnect(); }
        }).start();
    }

    private void downloadVoice() {
        show("កំពុងទាញយក Khmer R8...");
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(VOICE_URL).openConnection();
                c.setConnectTimeout(20000);
                c.setReadTimeout(30000);
                c.setInstanceFollowRedirects(true);
                int code = c.getResponseCode();
                if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
                File out = new File(getFilesDir(), "km-kh-x-khm-r8.zvoice");
                try (InputStream in = c.getInputStream(); FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[8192]; int n; long total = 0;
                    while ((n = in.read(buf)) != -1) { fos.write(buf, 0, n); total += n; }
                    fos.flush();
                }
                int files = VoicePackageInstaller.install(out, getFilesDir());
                show("ទាញយក និងដំឡើងទិន្នន័យ Khmer R8 បាន។ Files: " + files + " | ទំហំ " + out.length() + " bytes។");
            } catch (Exception e) { show("ទាញយក/ដំឡើងមិនបាន៖ " + e.getClass().getSimpleName() + " - " + e.getMessage()); }
            finally { if (c != null) c.disconnect(); }
        }).start();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 41 && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            show("កំពុងពិនិត្យឯកសារ...");
            new Thread(() -> inspectZip(uri)).start();
        }
    }

    private void inspectZip(Uri uri) {
        boolean marker = false; int entries = 0;
        try (InputStream raw = getContentResolver().openInputStream(uri);
             ZipInputStream zin = new ZipInputStream(raw)) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                entries++;
                String name = e.getName().replace('\\', '/');
                if (name.endsWith("km-kh-x-khm_8/voice_metadata") || name.equals("km-kh-x-khm_8/voice_metadata")) marker = true;
                zin.closeEntry();
            }
            final boolean found = marker; final int count = entries;
            show(found ? "រកឃើញ voice_metadata សម្រាប់ Khmer R8។ Entries: " + count : "មិនឃើញ marker voice_metadata។ Entries: " + count + "។ សូមពិនិត្យ ZIP។");
        } catch (Exception e) { show("ពិនិត្យឯកសារមិនបាន៖ " + e.getClass().getSimpleName() + " - " + e.getMessage()); }
    }
}
