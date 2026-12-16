package com.google.speech.tts.engine;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

/**
 * Compatibility surface expected by the legacy Khmer Voice 6.5 native engine.
 *
 * The original engine looks up this exact class and these static method
 * descriptors through JNI. Keep the package, names and byte[] signatures
 * stable. Input and output are UTF-8 byte sequences.
 */
public final class StringHandler {
    private StringHandler() {
        // Static utility class; the legacy JNI lookup may still request <init>()V.
    }

    public static byte[] normalizeNFC(byte[] input) {
        return normalize(input, Normalizer.Form.NFC);
    }

    public static byte[] normalizeNFKC(byte[] input) {
        return normalize(input, Normalizer.Form.NFKC);
    }

    private static byte[] normalize(byte[] input, Normalizer.Form form) {
        if (input == null) {
            return null;
        }
        String text = new String(input, StandardCharsets.UTF_8);
        return Normalizer.normalize(text, form).getBytes(StandardCharsets.UTF_8);
    }
}
