package com.kula.khmervoicer8;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class KhmerR8PausePolicyTest {
    @Test public void sentenceEndingGetsNaturalPause() {
        assertEquals(260, KhmerR8PausePolicy.pauseAfterSentenceMs("សួស្តី។"));
        assertEquals(260, KhmerR8PausePolicy.pauseAfterSentenceMs("Hello."));
        assertEquals(260, KhmerR8PausePolicy.pauseAfterSentenceMs("Really?"));
        assertEquals(260, KhmerR8PausePolicy.pauseAfterSentenceMs("Great!"));
    }

    @Test public void clausePunctuationGetsShorterPause() {
        assertEquals(180, KhmerR8PausePolicy.pauseAfterSentenceMs("ដូច្នេះ៖"));
        assertEquals(180, KhmerR8PausePolicy.pauseAfterSentenceMs("First;"));
        assertEquals(120, KhmerR8PausePolicy.pauseAfterSentenceMs("Hello,"));
    }

    @Test public void unknownOrEmptyBoundaryUsesSmallFallback() {
        assertEquals(100, KhmerR8PausePolicy.pauseAfterSentenceMs("word"));
        assertEquals(100, KhmerR8PausePolicy.pauseAfterSentenceMs(""));
        assertEquals(100, KhmerR8PausePolicy.pauseAfterSentenceMs(null));
    }
}
