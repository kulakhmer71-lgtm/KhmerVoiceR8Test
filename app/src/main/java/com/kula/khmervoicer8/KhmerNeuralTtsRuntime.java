package com.kula.khmervoicer8;

import android.util.Log;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.OrtException;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Offline Khmer neural TTS runtime using the published VITS ONNX export.
 *
 * This is a real acoustic model, separate from the Google KHM R8 HMM assets.
 * The model is downloaded once, verified by SHA-256, and then inferred locally.
 */
final class KhmerNeuralTtsRuntime {
    static final int SAMPLE_RATE = 22050;
    static final String MODEL_ID = "sengtha/khmer-tts-female-v2";
    private static final String MODEL_URL =
            "https://huggingface.co/sengtha/khmer-tts-female-v2/resolve/main/khmer_tts_v3.onnx";
    private static final String META_URL =
            "https://huggingface.co/sengtha/khmer-tts-female-v2/resolve/main/tts_meta.json";
    private static final String MODEL_SHA256 =
            "4a7dbd45b74892c83d95bf742d380725c977db481f0163701b519c568d206a12";
    private static final long MODEL_SIZE_LIMIT = 130L * 1024L * 1024L;
    private static final long MODEL_MIN_SIZE = 100L * 1024L * 1024L;
    private static final String MODEL_FILE = "khmer_tts_v3.onnx";
    private static final String META_FILE = "tts_meta.json";
    private static final String TAG = "KhmerNeuralTTS";

    interface Progress {
        void onProgress(long downloaded, long total);
    }

    private static OrtEnvironment environment;
    private static OrtSession session;
    private static Map<Integer, Long> tokenIds;
    private static long blankId = -1;
    private static boolean addBlank = true;

    private KhmerNeuralTtsRuntime() {}

    static File modelDirectory(File filesDir) {
        return new File(filesDir, "khmer-neural-model");
    }

    static boolean isReady(File filesDir) {
        File directory = modelDirectory(filesDir);
        File model = new File(directory, MODEL_FILE);
        File meta = new File(directory, META_FILE);
        return model.isFile() && model.length() >= MODEL_MIN_SIZE
                && meta.isFile() && meta.length() > 0;
    }

    static synchronized void ensureDownloaded(File filesDir, Progress progress) throws Exception {
        File directory = modelDirectory(filesDir);
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException("Cannot create Khmer model directory");
        }
        File model = new File(directory, MODEL_FILE);
        if (model.exists() && model.length() >= MODEL_MIN_SIZE
                && MODEL_SHA256.equals(sha256(model))) {
            ensureMetadata(directory);
            return;
        }
        if (model.exists() && !model.delete()) {
            throw new IllegalStateException("Cannot remove incomplete Khmer ONNX model");
        }

        File temporary = new File(directory, MODEL_FILE + ".download");
        if (temporary.exists()) temporary.delete();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(MODEL_URL).openConnection();
            connection.setConnectTimeout(30000);
            connection.setReadTimeout(90000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "KhmerVoice-Android/0.3");
            connection.setRequestProperty("Accept-Encoding", "identity");
            int response = connection.getResponseCode();
            if (response != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("Model server returned HTTP " + response);
            }
            long total = connection.getContentLengthLong();
            if (total > MODEL_SIZE_LIMIT || (total > 0 && total < MODEL_MIN_SIZE)) {
                throw new IllegalStateException("Unexpected Khmer model size: " + total);
            }
            long count = 0;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 FileOutputStream output = new FileOutputStream(temporary)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    count += read;
                    if (count > MODEL_SIZE_LIMIT) {
                        throw new IllegalStateException("Khmer model exceeds size limit");
                    }
                    digest.update(buffer, 0, read);
                    output.write(buffer, 0, read);
                    if (progress != null) progress.onProgress(count, total);
                }
                output.getFD().sync();
            }
            String actualHash = toHex(digest.digest());
            if (count < MODEL_MIN_SIZE || !MODEL_SHA256.equals(actualHash)) {
                throw new SecurityException("Khmer ONNX model SHA-256 mismatch");
            }
            if (!temporary.renameTo(model)) {
                throw new IllegalStateException("Cannot activate downloaded Khmer model");
            }
            ensureMetadata(directory);
        } catch (Exception error) {
            if (temporary.exists()) temporary.delete();
            throw error;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void ensureMetadata(File directory) throws Exception {
        File meta = new File(directory, META_FILE);
        if (meta.isFile() && meta.length() > 0) {
            readMetadata(meta);
            return;
        }
        File temporary = new File(directory, META_FILE + ".download");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(META_URL).openConnection();
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "KhmerVoice-Android/0.3");
            int response = connection.getResponseCode();
            if (response != HttpURLConnection.HTTP_OK) {
                throw new IllegalStateException("Khmer metadata server returned HTTP " + response);
            }
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(temporary)) {
                byte[] buffer = new byte[4096];
                int read;
                int total = 0;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > 16384) throw new IllegalStateException("Metadata is too large");
                    output.write(buffer, 0, read);
                }
                output.getFD().sync();
            }
            readMetadata(temporary);
            if (!temporary.renameTo(meta)) {
                throw new IllegalStateException("Cannot save Khmer model metadata");
            }
        } finally {
            if (connection != null) connection.disconnect();
            if (temporary.exists()) temporary.delete();
        }
    }

    private static synchronized void readMetadata(File file) throws Exception {
        StringBuilder json = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) json.append(line);
        }
        JSONObject metadata = new JSONObject(json.toString());
        JSONArray vocab = metadata.getJSONArray("vocab");
        Map<Integer, Long> ids = new HashMap<>();
        long blank = -1;
        for (int i = 0; i < vocab.length(); i++) {
            String token = vocab.getString(i);
            int[] points = token.codePoints().toArray();
            if (points.length == 1) ids.put(points[0], (long) i);
            if (token.equals(metadata.optString("blank", "@"))) blank = i;
        }
        if (blank < 0 || ids.isEmpty() || metadata.optInt("sample_rate") != SAMPLE_RATE) {
            throw new IllegalArgumentException("Unsupported Khmer TTS metadata");
        }
        tokenIds = ids;
        blankId = blank;
        addBlank = metadata.optBoolean("add_blank", true);
    }

    static synchronized byte[] synthesize(String text, File filesDir) throws Exception {
        if (text == null || text.trim().isEmpty()) return null;
        File directory = modelDirectory(filesDir);
        File model = new File(directory, MODEL_FILE);
        File meta = new File(directory, META_FILE);
        if (!model.isFile() || !meta.isFile()) {
            throw new IllegalStateException("Khmer neural voice has not been downloaded");
        }
        if (tokenIds == null) readMetadata(meta);

        ArrayList<Long> sequence = new ArrayList<>();
        int[] codePoints = text.codePoints().toArray();
        for (int codePoint : codePoints) {
            Long id = tokenIds.get(codePoint);
            if (id == null) continue;
            if (addBlank) sequence.add(blankId);
            sequence.add(id);
        }
        if (addBlank && !sequence.isEmpty()) sequence.add(blankId);
        if (sequence.isEmpty()) {
            throw new IllegalArgumentException("Text contains no supported Khmer TTS characters");
        }

        long[] ids = new long[sequence.size()];
        for (int i = 0; i < sequence.size(); i++) ids[i] = sequence.get(i);
        long[] lengths = new long[] { ids.length };

        if (environment == null) environment = OrtEnvironment.getEnvironment();
        if (session == null) {
            OrtSession.SessionOptions options = new OrtSession.SessionOptions();
            options.setIntraOpNumThreads(2);
            session = environment.createSession(model.getAbsolutePath(), options);
            options.close();
        }

        try (OnnxTensor input = OnnxTensor.createTensor(
                     environment, LongBuffer.wrap(ids), new long[] {1, ids.length});
             OnnxTensor inputLength = OnnxTensor.createTensor(
                     environment, LongBuffer.wrap(lengths), new long[] {1});
             OrtSession.Result result = session.run(createInputs(input, inputLength))) {
            Object value = result.get(0).getValue();
            ArrayList<Float> samples = new ArrayList<>();
            flattenFloat(value, samples);
            if (samples.isEmpty()) throw new IllegalStateException("Khmer TTS returned empty audio");
            byte[] pcm = new byte[samples.size() * 2];
            for (int i = 0; i < samples.size(); i++) {
                float sample = samples.get(i);
                if (Float.isNaN(sample) || Float.isInfinite(sample)) sample = 0f;
                sample = Math.max(-1f, Math.min(1f, sample));
                int value16 = Math.round(sample * (sample < 0 ? 32768f : 32767f));
                pcm[i * 2] = (byte) (value16 & 0xff);
                pcm[i * 2 + 1] = (byte) ((value16 >>> 8) & 0xff);
            }
            return pcm;
        }
    }

    private static Map<String, OnnxTensor> createInputs(
            OnnxTensor input, OnnxTensor inputLength) {
        Map<String, OnnxTensor> values = new HashMap<>();
        values.put("x", input);
        values.put("x_lengths", inputLength);
        return values;
    }

    private static void flattenFloat(Object value, ArrayList<Float> output) {
        if (value == null) return;
        if (value instanceof float[]) {
            for (float sample : (float[]) value) output.add(sample);
            return;
        }
        if (value.getClass().isArray()) {
            int length = java.lang.reflect.Array.getLength(value);
            for (int i = 0; i < length; i++) {
                flattenFloat(java.lang.reflect.Array.get(value, i), output);
            }
            return;
        }
        throw new IllegalStateException("Unexpected ONNX audio output type: "
                + value.getClass().getName());
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int count;
            while ((count = input.read(buffer)) != -1) digest.update(buffer, 0, count);
        }
        return toHex(digest.digest());
    }

    private static String toHex(byte[] bytes) {
        StringBuilder output = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) output.append(String.format("%02x", value & 0xff));
        return output.toString();
    }

    static synchronized void close() {
        if (session != null) {
            try { session.close(); } catch (Exception ignored) {}
            session = null;
        }
        tokenIds = null;
    }
}
