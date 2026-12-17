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

/**
 * Isolated diagnostic for the clean-room KHM R8 native backend.
 * It intentionally never loads or invokes the legacy Khmer Voice 6.5 engine.
 */
public final class LegacyEngineProbeService extends Service {
    static final int MSG_PROBE = 1;
    static final int MSG_RESULT = 2;

    private final Messenger messenger = new Messenger(
            new Handler(Looper.getMainLooper()) {
                @Override public void handleMessage(Message message) {
                    if (message.what != MSG_PROBE) return;
                    final Messenger replyTo = message.replyTo;
                    new Thread(() -> runProbe(replyTo), "khm-r8-cleanroom-native-probe").start();
                }
            });

    @Override public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }

    private void runProbe(Messenger replyTo) {
        boolean modelPresent = KhmerR8Runtime.hasValidModelFiles(this);
        boolean pcmGenerated = false;
        boolean playbackStarted = false;
        int pcmBytes = 0;
        String detail;
        markStage("ពិនិត្យទិន្នន័យ KHM R8");
        try {
            if (!modelPresent) {
                throw new IllegalStateException("KHM R8 voice resources are missing or invalid");
            }
            markStage("ពិនិត្យ Clean-room Native Runtime");
            if (!KhmerR8Runtime.isAvailable(this)) {
                throw new IllegalStateException(KhmerR8Runtime.lastError());
            }

            markStage("សំយោគសំឡេងតាម Native Runtime ថ្មី");
            byte[] pcm = KhmerR8Runtime.synthesize(
                    "សួស្តី។ នេះជាការសាកល្បងសំឡេងខ្មែររបស់ KHM R8។", this);
            if (pcm == null || pcm.length == 0) {
                throw new IllegalStateException(KhmerR8Runtime.lastError());
            }
            pcmBytes = pcm.length;
            pcmGenerated = true;

            // AudioTrack playback is intentionally deferred until the native
            // backend supplies verified PCM16 at the declared 22050 Hz rate.
            detail = "KHM R8 native synthesis generated " + pcmBytes
                    + " PCM bytes. Playback verification is pending.";
        } catch (Throwable error) {
            markStage("Native runtime diagnostic: " + error.getClass().getSimpleName());
            detail = "KHM R8 clean-room synthesis test not ready: "
                    + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage())
                    + ". Model present=" + modelPresent
                    + ", PCM generated=" + pcmGenerated + ", bytes=" + pcmBytes
                    + ", playback started=" + playbackStarted
                    + ". Legacy 6.5 engine was not called.";
        }

        if (replyTo != null) {
            Message response = Message.obtain(null, MSG_RESULT);
            Bundle data = new Bundle();
            data.putBoolean("initialized", modelPresent);
            data.putBoolean("pcmGenerated", pcmGenerated);
            data.putBoolean("playbackStarted", playbackStarted);
            data.putInt("pcmBytes", pcmBytes);
            data.putString("detail", detail);
            response.setData(data);
            try { replyTo.send(response); } catch (RemoteException ignored) {}
        }
    }

    private void markStage(String stage) {
        getSharedPreferences("khm_r8_probe", MODE_PRIVATE)
                .edit().putString("last_stage", stage).commit();
    }

    @Override public void onDestroy() {
        KhmerR8Runtime.close();
        super.onDestroy();
    }
}
