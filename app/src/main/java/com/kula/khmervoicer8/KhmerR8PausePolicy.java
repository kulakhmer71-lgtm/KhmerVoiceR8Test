package com.kula.khmervoicer8;

/**
 * Pure-Java punctuation timing policy.
 *
 * Kept independent from Android and JNI so its behavior can be tested on the
 * host JVM without initializing the native speech runtime.
 */
final class KhmerR8PausePolicy {
    private KhmerR8PausePolicy() {}

    static int pauseAfterSentenceMs(String sentence) {
        if (sentence == null || sentence.trim().isEmpty()) return 100;
        String value = sentence.trim();
        char last = value.charAt(value.length() - 1);
        if (last == '។' || last == '៕' || last == '.' || last == '!' || last == '?'
                || last == '…') return 260;
        if (last == ';' || last == ':' || last == '៖') return 180;
        if (last == ',' || last == '،') return 120;
        return 100;
    }
}
