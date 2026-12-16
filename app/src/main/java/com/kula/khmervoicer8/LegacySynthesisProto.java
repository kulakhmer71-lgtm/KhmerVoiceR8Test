package com.kula.khmervoicer8;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Clean-room protobuf wire codec for the message fields recovered from the
 * supplied Khmer Voice 6.5 DEX. Field numbers and call sequence were checked
 * against bix, biw, bfw, bhb, bha, bjc, bgl and beh in that APK.
 */
final class LegacySynthesisProto {
    private static final int ENGINE_AUDIO_CONFIG_EXTENSION_TAG = 1178638122;

    static final class Response {
        // bgl field 5: continuation/status code; 0 ends the buffered session.
        final Integer status;
        // bgl field 4 -> beh field 1: PCM16 bytes.
        final byte[] pcm;
        // bgl field 4 -> beh field 2: sample rate in Hz.
        final Integer sampleRate;

        Response(Integer status, byte[] pcm, Integer sampleRate) {
            this.status = status;
            this.pcm = pcm;
            this.sampleRate = sampleRate;
        }
    }

    private LegacySynthesisProto() {}

    /**
     * Original call path builds one biw plain-text item (field 1), then places
     * it in bix.repeated biw field 1. This is the serialized bix request.
     */
    static byte[] textRequest(String text) {
        return textRequest(text, 1.0f, 1.0f, 1.0f);
    }

    /**
     * Mirrors original 6.5 ati/apg request construction:
     * biw.field20 carries bjd { pitch=field2, speech-rate=field3, gain=field6 };
     * bix.field8 carries request gain and bix.field9 is explicitly false.
     */
    static byte[] textRequest(String text, float speechRateFactor,
                              float pitchFactor, float gain) {
        if (text == null) throw new IllegalArgumentException("Text is required");
        // Match the original 6.5 UTF-16 validation: never let UTF-8 encoding
        // silently replace an unpaired surrogate and alter the spoken request.
        if (!java.nio.charset.StandardCharsets.UTF_16.newEncoder().canEncode(text)) {
            throw new IllegalArgumentException("Input contains invalid UTF-16");
        }
        if (!Float.isFinite(speechRateFactor) || !Float.isFinite(pitchFactor)
                || !Float.isFinite(gain) || speechRateFactor <= 0
                || pitchFactor <= 0 || gain <= 0) {
            throw new IllegalArgumentException("Invalid native speech parameters");
        }
        byte[] textUtf8 = text.getBytes(StandardCharsets.UTF_8);

        ByteArrayOutputStream bjd = new ByteArrayOutputStream();
        writeFloatField(bjd, 2, pitchFactor);
        writeFloatField(bjd, 3, speechRateFactor);
        writeFloatField(bjd, 6, gain);

        ByteArrayOutputStream biw = new ByteArrayOutputStream();
        byte[] textField = messageField(1, textUtf8);
        biw.write(textField, 0, textField.length);
        byte[] settingsField = messageField(20, bjd.toByteArray());
        biw.write(settingsField, 0, settingsField.length);

        ByteArrayOutputStream bix = new ByteArrayOutputStream();
        byte[] itemField = messageField(1, biw.toByteArray());
        bix.write(itemField, 0, itemField.length);
        writeFloatField(bix, 8, gain);
        writeVarintField(bix, 9, 0);
        return bix.toByteArray();
    }

    /**
     * Mirrors ape.a(): bfw.field2=true, field3=512, and extension 1178638122
     * containing bhb.field1 -> bha.field1 -> bjc.field15=float(22050.0).
     */
    static byte[] engineRequest22050Hz() {
        ByteArrayOutputStream bfw = new ByteArrayOutputStream();
        writeVarintField(bfw, 2, 1);
        writeVarintField(bfw, 3, 512);

        ByteArrayOutputStream bjc = new ByteArrayOutputStream();
        writeFloatField(bjc, 15, 22050.0f);
        byte[] bha = messageField(1, bjc.toByteArray());
        byte[] bhb = messageField(1, bha);
        writeVarint(bfw, ENGINE_AUDIO_CONFIG_EXTENSION_TAG);
        writeVarint(bfw, bhb.length);
        bfw.write(bhb, 0, bhb.length);
        return bfw.toByteArray();
    }

    /**
     * Mirrors bgl parsing: field 5 is the status consumed by the original
     * synthesizer; field 4 is beh { field 1 PCM bytes, field 2 sample rate }.
     * bgl field 1 is a different required enum and is NOT the completion flag.
     */
    static Response decodeResponse(byte[] data) throws IOException {
        if (data == null) throw new IOException("Native response is null");
        Integer status = null;
        byte[] pcm = null;
        Integer sampleRate = null;
        Cursor cursor = new Cursor(data);
        while (!cursor.done()) {
            long tag = cursor.varint();
            if (tag == 0) throw new IOException("Invalid protobuf tag 0");
            int field = (int) (tag >>> 3);
            int wire = (int) (tag & 7);
            if (field == 5 && wire == 0) {
                status = checkedInt(cursor.varint(), "response status");
            } else if (field == 4 && wire == 2) {
                AudioFields fields = decodeAudio(cursor.bytes());
                pcm = fields.pcm;
                sampleRate = fields.sampleRate;
            } else {
                cursor.skip(wire);
            }
        }
        return new Response(status, pcm, sampleRate);
    }

    private static final class AudioFields {
        final byte[] pcm;
        final Integer sampleRate;
        AudioFields(byte[] pcm, Integer sampleRate) {
            this.pcm = pcm;
            this.sampleRate = sampleRate;
        }
    }

    private static AudioFields decodeAudio(byte[] data) throws IOException {
        byte[] pcm = null;
        Integer rate = null;
        Cursor cursor = new Cursor(data);
        while (!cursor.done()) {
            long tag = cursor.varint();
            if (tag == 0) throw new IOException("Invalid audio protobuf tag 0");
            int field = (int) (tag >>> 3);
            int wire = (int) (tag & 7);
            if (field == 1 && wire == 2) pcm = cursor.bytes();
            else if (field == 2 && wire == 0) rate = checkedInt(cursor.varint(), "sample rate");
            else cursor.skip(wire);
        }
        return new AudioFields(pcm, rate);
    }

    private static byte[] messageField(int field, byte[] message) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeVarint(out, ((long) field << 3) | 2);
        writeVarint(out, message.length);
        out.write(message, 0, message.length);
        return out.toByteArray();
    }

    private static void writeVarintField(ByteArrayOutputStream out, int field, long value) {
        writeVarint(out, (long) field << 3);
        writeVarint(out, value);
    }

    private static void writeFloatField(ByteArrayOutputStream out, int field, float value) {
        writeVarint(out, ((long) field << 3) | 5);
        int bits = Float.floatToIntBits(value);
        out.write(bits & 0xff);
        out.write((bits >>> 8) & 0xff);
        out.write((bits >>> 16) & 0xff);
        out.write((bits >>> 24) & 0xff);
    }

    private static void writeVarint(ByteArrayOutputStream out, long value) {
        while ((value & ~0x7fL) != 0) {
            out.write(((int) value & 0x7f) | 0x80);
            value >>>= 7;
        }
        out.write((int) value);
    }

    private static int checkedInt(long value, String label) throws IOException {
        if (value < 0 || value > Integer.MAX_VALUE) throw new IOException("Invalid " + label);
        return (int) value;
    }

    private static final class Cursor {
        final byte[] data;
        int position;
        Cursor(byte[] data) { this.data = data; }
        boolean done() { return position == data.length; }

        long varint() throws IOException {
            long value = 0;
            for (int shift = 0; shift < 64; shift += 7) {
                if (position >= data.length) throw new IOException("Truncated protobuf varint");
                int b = data[position++] & 0xff;
                value |= (long) (b & 0x7f) << shift;
                if ((b & 0x80) == 0) return value;
            }
            throw new IOException("Malformed protobuf varint");
        }

        byte[] bytes() throws IOException {
            long length = varint();
            if (length < 0 || length > data.length - position) {
                throw new IOException("Invalid protobuf byte length");
            }
            int count = (int) length;
            byte[] result = new byte[count];
            System.arraycopy(data, position, result, 0, count);
            position += count;
            return result;
        }

        void skip(int wire) throws IOException {
            switch (wire) {
                case 0: varint(); return;
                case 1: advance(8); return;
                case 2:
                    long length = varint();
                    if (length < 0 || length > Integer.MAX_VALUE) throw new IOException("Invalid field length");
                    advance((int) length);
                    return;
                case 5: advance(4); return;
                default: throw new IOException("Unsupported protobuf wire type " + wire);
            }
        }

        void advance(int count) throws IOException {
            if (count < 0 || count > data.length - position) throw new IOException("Truncated protobuf field");
            position += count;
        }
    }
}
