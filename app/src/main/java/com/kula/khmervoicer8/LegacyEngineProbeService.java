package com.kula.khmervoicer8;

import android.app.Service;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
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
 * Runs initialization and a real PCM synthesis/playback attempt in an isolated
 * process so a native crash cannot terminate MainActivity.
 */
public final class LegacyEngineProbeService extends Service {
    static final int MSG_PROBE = 1;
    static final int MSG_RESULT = 2;

    private static final String TEST_TEXT =
            "សួស្តី។ នេះជាការសាកល្បងសំឡេងខ្មែររបស់ KHM R8។";
    private static final int SAMPLE_RATE = 22050;

    private AndroidTtsController controller;

    private final Messenger messenger = new Messenger(
            new Handler(Looper.getMainLooper()) {
                @Override public void handleMessage(Message message) {
                    if (message.what != MSG_PROBE) return;
                    final Messenger replyTo = message.replyTo;
                    new Thread(() -> runProbe(replyTo), "khm-r8-native-synthesis-test").start();
                }
            });

    @Override public IBinder onBind(Intent intent) {
        return messenger.getBinder();
    }

    private void runProbe(Messenger replyTo) {
        String detail;
        boolean initialized = false;
        boolean pcmGenerated = false;
        boolean playbackStarted = false;
        int pcmBytes = 0;
        markStage("ចាប់ផ្ដើម Probe");
        try {
            markStage("ពិនិត្យទីតាំងទិន្នន័យ KHM R8");
            File voice = new File(new File(getFilesDir(), "voice"),
                    KhmerR8Runtime.VOICE_FOLDER);
            File hmm = new File(voice, "hmm");
            File pipeline = new File(hmm, "pipeline");
            if (!pipeline.isFile() || pipeline.length() == 0) {
                throw new IllegalStateException("KHM R8 hmm/pipeline is missing");
            }

            markStage("បង្កើត AndroidTtsController");
            synchronized (this) {
                if (controller == null) controller = new AndroidTtsController(this);
                markStage("ផ្ទុក Native Library និង init KHM R8");
                initialized = controller.isInitialized()
                        || controller.init(pipeline.getAbsolutePath(), hmm.getAbsolutePath());
            }
            if (!initialized) {
                throw new IllegalStateException("6.5 native engine rejected KHM R8 pipeline");
            }

            markStage("ចាប់ផ្ដើមការសំយោគ PCM ខ្មែរ");
            byte[] pcm = LegacyTtsSynthesizer.synthesize(
                    controller, hmm, TEST_TEXT, this::markStage);
            pcmBytes = pcm.length;
            pcmGenerated = pcmBytes > 0;

            markStage("រៀបចំ AudioTrack សម្រាប់ចាក់ PCM");
            int minBuffer = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minBuffer <= 0) {
                throw new IllegalStateException("AudioTrack rejected 22050 Hz mono PCM format: " + minBuffer);
            }
            int bufferSize = Math.max(minBuffer, 4096);
            AudioTrack track = new AudioTrack(
                    AudioManager.STREAM_MUSIC, SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize, AudioTrack.MODE_STREAM);
            try {
                if (track.getState() != AudioTrack.STATE_INITIALIZED) {
                    throw new IllegalStateException("Android AudioTrack failed to initialize");
                }
                markStage("ចាក់សំឡេង PCM");
                track.play();
                int offset = 0;
                while (offset < pcm.length) {
                    int written = track.write(pcm, offset, pcm.length - offset);
                    if (written <= 0) {
                        throw new IllegalStateException("AudioTrack PCM write failed: " + written);
                    }
                    offset += written;
                }
                playbackStarted = true;
                long frames = pcm.length / 2L;
                long deadline = android.os.SystemClock.elapsedRealtime()
                        + Math.max(5000L, frames * 1000L / SAMPLE_RATE + 3000L);
                while (Integer.toUnsignedLong(track.getPlaybackHeadPosition()) < frames
                        && android.os.SystemClock.elapsedRealtime() < deadline) {
                    Thread.sleep(40L);
                }
            } finally {
                try { track.stop(); } catch (Throwable ignored) {}
                track.release();
            }

            markStage("សាកល្បងចប់ដោយជោគជ័យ");
            detail = "KHM R8 PCM synthesis succeeded: " + pcmBytes
                    + " bytes at 22050 Hz. Audio playback was sent to the device. "
                    + "Please confirm whether you heard Khmer speech.";
        } catch (Throwable error) {
            markStage("Java exception: " + error.getClass().getSimpleName());
            detail = "KHM R8 synthesis/playback test failed: "
                    + error.getClass().getSimpleName()
                    + (error.getMessage() == null ? "" : " - " + error.getMessage())
                    + ". PCM generated=" + pcmGenerated + ", bytes=" + pcmBytes
                    + ", playback started=" + playbackStarted;
        }

        if (replyTo != null) {
            Message response = Message.obtain(null, MSG_RESULT);
            Bundle data = new Bundle();
            data.putBoolean("initialized", initialized);
            data.putBoolean("pcmGenerated", pcmGenerated);
            data.putBoolean("playbackStarted", playbackStarted);
            data.putInt("pcmBytes", pcmBytes);
            data.putString("detail", detail);
            response.setData(data);
            try {
                replyTo.send(response);
            } catch (RemoteException ignored) {
                // The Activity may have closed while the test was running.
            }
        }
    }

    private void markStage(String stage) {
        // Commit before each risky JNI boundary so a native SIGSEGV leaves a
        // precise breadcrumb that the main process can read after the crash.
        getSharedPreferences("khm_r8_probe", MODE_PRIVATE)
                .edit().putString("last_stage", stage).commit();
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
