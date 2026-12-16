package com.kula.khmervoicer8;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EnglishUsPronunciationTest {
    @Test public void commonWordsAreReadAsWholeWordsEvenWhenUppercase() {
        String result = EnglishUsPronunciation.prepare("HELLO WORLD");
        assertTrue(result.contains("ហេឡូ"));
        assertTrue(result.contains("វើលដ"));
        assertFalse(result.contains("អេច អ៊ី អែល អែល អូ"));
    }

    @Test public void singleUppercaseLettersUseTheirEnglishLetterNames() {
        String result = EnglishUsPronunciation.prepare("A B C");
        assertTrue(result.contains("អេ"));
        assertTrue(result.contains("ប៊ី"));
        assertTrue(result.contains("ស៊ី"));
    }

    @Test public void commonTechnicalInitialismsAreSpokenByLetterName() {
        String result = EnglishUsPronunciation.prepare("CPU USB GPS");
        assertTrue(result.contains("ស៊ី ភី យូ"));
        assertTrue(result.contains("យូ អេស ប៊ី"));
        assertTrue(result.contains("ជី ភី អេស"));
    }

    @Test public void ordinaryUnknownUppercaseWordIsNotAutomaticallySpelled() {
        String result = EnglishUsPronunciation.prepare("WELCOME");
        assertFalse(result.contains("ដាប់បលយូ"));
        assertFalse(result.contains("អែល"));
        assertTrue(result.contains("WELCOME"));
    }

    @Test public void mixedKhmerAndEnglishKeepsKhmerText() {
        String result = EnglishUsPronunciation.prepare("សួស្តី Samsung Galaxy A57 និង Android 14");
        assertTrue(result.startsWith("សួស្តី "));
        assertTrue(result.contains("សែមសាំង"));
        assertTrue(result.contains("ហ្គែឡាក់ស៊ី"));
        assertTrue(result.contains("អែនដ្រយដ"));
    }

    @Test public void contractionsAndCurlyApostrophesAreHandled() {
        String straight = EnglishUsPronunciation.prepare("don't");
        String curly = EnglishUsPronunciation.prepare("don’t");
        assertTrue(straight.contains("ដោនត"));
        assertTrue(curly.contains("ដោនត"));
    }

    @Test public void punctuationIsPreserved() {
        String result = EnglishUsPronunciation.prepare("Hello, how are you?");
        assertTrue(result.contains(","));
        assertTrue(result.endsWith("?"));
    }
}
