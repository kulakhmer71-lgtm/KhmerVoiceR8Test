package com.google.speech.tts.engine;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

/**
 * Compatibility surface expected by the legacy Khmer Voice 6.5 native engine.
 * Keep the exact package, class name and byte[] method descriptors for JNI.
 */
public final class StringHandler {
    public StringHandler() {
        // The original class exposes a public no-argument constructor.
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
