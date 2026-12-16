package com.kula.khmervoicer8;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EnglishUsPronunciationTest {
    @Test
    public void commonWordsAreReadAsWholeWordsEvenWhenUppercase() {
        String result = EnglishUsPronunciation.prepare("HELLO WORLD");
        assertTrue(result.contains("ហេឡូ"));
        assertTrue(result.contains("វើលដ"));
        assertFalse(result.contains("អេច អ៊ី អែល អែល អូ"));
    }

    @Test
    public void ordinaryUnknownUppercaseWordIsNotAutomaticallySpelled() {
        String result = EnglishUsPronunciation.prepare("WELCOME");
        assertFalse(result.contains("ដាប់បលយូ"));
        assertFalse(result.contains("អែល"));
    }

    @Test
    public void knownInitialismCanStillBeSpelledAsLetterNames() {
        String result = EnglishUsPronunciation.prepare("CPU");
        assertTrue(result.contains("ស៊ី ភី យូ"));
    }

    @Test
    public void mixedKhmerAndEnglishKeepsKhmerText() {
        String result = EnglishUsPronunciation.prepare("សួស្តី Hello");
        assertTrue(result.startsWith("សួស្តី "));
        assertTrue(result.endsWith("ហេឡូ"));
    }

    @Test
    public void punctuationIsPreserved() {
        String result = EnglishUsPronunciation.prepare("Hello, how are you?");
        assertTrue(result.contains(","));
        assertTrue(result.endsWith("?"));
    }
}
