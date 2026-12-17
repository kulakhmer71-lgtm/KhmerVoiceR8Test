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
import android.util.Log;

import com.google.android.tts.local.greco3.AndroidTtsController;

import java.io.File;
import java.io.FileInputStream;

/**
 * Isolated compatibility probe: use the recovered PATTS JNI controller/runtime
 * with the KHM R8 revision-8 pipeline and voice files. It does NOT load the
 * Khmer 6.5 voice package and does NOT synthesize with the 6.5 voice data.
 */
public final class LegacyEngineProbeService extends Service {
    static final int MSG_PROBE = 1;
    static final int MSG_RESULT = 2;
    private static final String TAG = "KHM-R8-PATTS-Probe";

    private final Messenger messenger = new Messenger(
            new Handler(Looper.getMainLooper()) {
                @Override public void handleMessage(Message message) {
                    if (message.what != MSG_PROBE) return;
                    final Messenger replyTo = message.replyTo;
                    new Thread(() -> runProbe(replyTo), "khm-r8-patts-compatibility-probe").start();
                }
            });

    @Override public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }

    private void runProbe(Messenger replyTo) {
        boolean modelPresent = KhmerR8Runtime.hasValidModelFiles(this);
        boolean jniLoaded = false;
        boolean pipelineInitialized = false;
        boolean pcmGenerated = false;
        int pcmBytes = 0;
        String detail;
        AndroidTtsController controller = new AndroidTtsController(this);
        markStage("ពិនិត្យទិន្នន័យ KHM R8");
        try {
            if (!modelPresent) {
                throw new IllegalStateException("KHM R8 voice resources are missing or invalid");
            }

            File voiceDirectory = new File(
                    new File(getFilesDir(), "voice"), KhmerR8Runtime.VOICE_FOLDER);
            File pipeline = new File(new File(voiceDirectory, "hmm"), "pipeline");
            if (!pipeline.isFile() || pipeline.length() == 0) {
                throw new IllegalStateException("KHM R8 hmm/pipeline is missing");
            }

            markStage("ផ្ទុក PATTS JNI runtime ARM64");
            if (!controller.loadJni()) {
                throw new IllegalStateException("Could not load the ARM64 PATTS JNI library");
            }
            jniLoaded = true;

            markStage("ចាប់ផ្ដើម PATTS runtime ជាមួយ KHM R8 pipeline");
            try (FileInputStream input = new FileInputStream(pipeline)) {
                pipelineInitialized = controller.init(input, voiceDirectory.getAbsolutePath());
            }
            if (!pipelineInitialized) {
                throw new IllegalStateException(
                        "PATTS runtime rejected KHM R8 pipeline or one of its resources; "
                        + "check AndroidTtsController log output for the exact resource error");
            }

            detail = "PATTS runtime loaded and initialized the KHM R8 revision-8 pipeline. "
                    + "This confirms pipeline/resource initialization only; PCM synthesis "
                    + "has not yet been tested because the original protobuf request "
                    + "message graph is not integrated. Model present=" + modelPresent
                    + ", JNI loaded=" + jniLoaded
                    + ", pipeline initialized=" + pipelineInitialized
                    + ", PCM generated=" + pcmGenerated + ", bytes=" + pcmBytes + ".";
            markStage("PATTS បានទទួលយក KHM R8 pipeline; ត្រូវបន្តតេស្ត protobuf synthesis");
        } catch (Throwable error) {
            markStage("PATTS compatibility diagnostic: " + error.getClass().getSimpleName());
            detail = "KHM R8 PATTS compatibility test failed: "
                    + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage())
                    + ". Model present=" + modelPresent
                    + ", JNI loaded=" + jniLoaded
                    + ", pipeline initialized=" + pipelineInitialized
                    + ", PCM generated=" + pcmGenerated + ", bytes=" + pcmBytes + ".";
            Log.e(TAG, detail, error);
        } finally {
            try { controller.delete(); } catch (Throwable error) {
                Log.w(TAG, "Controller cleanup failed", error);
            }
        }

        if (replyTo != null) {
            Message response = Message.obtain(null, MSG_RESULT);
            Bundle data = new Bundle();
            data.putBoolean("initialized", pipelineInitialized);
            data.putBoolean("pcmGenerated", pcmGenerated);
            data.putBoolean("playbackStarted", false);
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
        super.onDestroy();
    }
}
