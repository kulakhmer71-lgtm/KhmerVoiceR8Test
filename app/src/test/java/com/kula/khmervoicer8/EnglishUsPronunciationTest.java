package com.kula.khmervoicer8;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class EnglishUsPronunciationTest {
    @Test public void commonEnglishWordsAreConvertedForKhmerR8() {
        assertEquals("ហេឡូ វើលដ", EnglishUsPronunciation.prepare("HELLO WORLD"));
        assertEquals("វែលខឹម ធូ ខ្មែរ ធី ធី អេស សេតធីងស.",
                EnglishUsPronunciation.prepare("Welcome to Khmer TTS settings."));
    }

    @Test public void KhmerSpansDigitsAndPunctuationArePreserved() {
        assertEquals("សួស្តី សែមសាំង ហ្គែឡាក់ស៊ី A57 និង អែនដ្រយដ 14!",
                EnglishUsPronunciation.prepare("សួស្តី Samsung Galaxy A57 និង Android 14!"));
    }

    @Test public void commonAbbreviationsAndContractionsArePronounced() {
        assertEquals("ស៊ី ភី យូ, យូ អេស ប៊ី, ជី ភី អេស. ដោនត ឆេនច ឌីស.",
                EnglishUsPronunciation.prepare("CPU, USB, GPS. Don't change these."));
    }

    @Test public void unknownEnglishWordsUseKhmerSoundApproximation() {
        String result = EnglishUsPronunciation.prepare("xylophone");
        assertFalse(result.contains("xylophone"));
        assertTrue(result.matches("[\\u1780-\\u17FF]+"));
    }

    @Test public void nullAndEmptyInputAreSafe() {
        assertEquals(null, EnglishUsPronunciation.prepare(null));
        assertEquals("", EnglishUsPronunciation.prepare(""));
    }
}
