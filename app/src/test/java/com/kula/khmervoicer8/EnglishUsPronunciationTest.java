package com.kula.khmervoicer8;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class EnglishUsPronunciationTest {
    @Test public void englishWordsRemainLatinAndUnchanged() {
        String input = "Welcome to Khmer TTS settings";
        assertEquals(input, EnglishUsPronunciation.prepare(input));
    }

    @Test public void mixedKhmerAndEnglishTextIsPreservedExactly() {
        String input = "សួស្តី Samsung Galaxy A57 និង Android 14";
        assertEquals(input, EnglishUsPronunciation.prepare(input));
    }

    @Test public void abbreviationsAndPunctuationArePreserved() {
        String input = "CPU, USB, GPS. Don't change these.";
        assertEquals(input, EnglishUsPronunciation.prepare(input));
    }

    @Test public void nullAndEmptyInputAreSafe() {
        assertEquals(null, EnglishUsPronunciation.prepare(null));
        assertEquals("", EnglishUsPronunciation.prepare(""));
    }
}
