package com.kula.khmervoicer8;

import android.app.Service;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

import com.google.android.tts.local.greco3.AndroidTtsController;

import java.io.File;

/**
 * Runs the experimental 6.5 native-library initialization in a separate app
 * process. A native SIGSEGV/abort will terminate this process, not MainActivity.
 * This service only probes library loading and KHM R8 pipeline initialization;
 * it does not claim that PCM synthesis works.
 */
public final class LegacyEngineProbeService extends Service {
    static final int MSG_PROBE = 1;
    static final int MSG_RESULT = 2;

    private AndroidTtsController controller;

    private final Messenger messenger = new Messenger(
            new Handler(Looper.getMainLooper()) {
                @Override public void handleMessage(Message message) {
                    if (message.what != MSG_PROBE) return;
                    final Messenger replyTo = message.replyTo;
                    new Thread(() -> runProbe(replyTo), "khm-r8-native-probe").start();
                }
            });

    @Override public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }

    private void runProbe(Messenger replyTo) {
        String detail;
        boolean initialized = false;
        try {
            File voice = new File(new File(getFilesDir(), "voice"),
                    KhmerR8Runtime.VOICE_FOLDER);
            File hmm = new File(voice, "hmm");
            File pipeline = new File(hmm, "pipeline");
            if (!pipeline.isFile() || pipeline.length() == 0) {
                throw new IllegalStateException("KHM R8 hmm/pipeline is missing");
            }

            synchronized (this) {
                if (controller == null) controller = new AndroidTtsController(this);
                initialized = controller.isInitialized()
                        || controller.init(pipeline.getAbsolutePath(), hmm.getAbsolutePath());
            }
            detail = initialized
                    ? "Native library loaded and KHM R8 pipeline initialization succeeded in the isolated test process. PCM synthesis and audible Khmer are NOT verified yet."
                    : "The 6.5 native library or KHM R8 pipeline initialization failed. Check the AndroidTtsController log for details.";
        } catch (Throwable error) {
            detail = "Native engine probe failed: " + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage());
        }

        if (replyTo != null) {
            Message response = Message.obtain(null, MSG_RESULT);
            Bundle data = new Bundle();
            data.putBoolean("initialized", initialized);
            data.putString("detail", detail);
            response.setData(data);
            try {
                replyTo.send(response);
            } catch (RemoteException ignored) {
                // The Activity may have closed while the probe was running.
            }
        }
    }

    @Override public void onDestroy() {
        synchronized (this) {
            if (controller != null) {
                try {
                    controller.close();
                } catch (Throwable ignored) {
                    // Best-effort cleanup; process teardown follows.
                }
                controller = null;
            }
        }
        super.onDestroy();
    }
}
