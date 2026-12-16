package com.kula.khmervoicer8;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class KhmerR8PausePolicyTest {
    @Test public void sentenceEndingGetsNaturalPause() {
        assertEquals(260, KhmerR8Runtime.pauseAfterSentenceMs("សួស្តី។"));
        assertEquals(260, KhmerR8Runtime.pauseAfterSentenceMs("Hello."));
        assertEquals(260, KhmerR8Runtime.pauseAfterSentenceMs("Really?"));
        assertEquals(260, KhmerR8Runtime.pauseAfterSentenceMs("Great!"));
    }

    @Test public void clausePunctuationGetsShorterPause() {
        assertEquals(180, KhmerR8Runtime.pauseAfterSentenceMs("ដូច្នេះ៖"));
        assertEquals(180, KhmerR8Runtime.pauseAfterSentenceMs("First;"));
        assertEquals(120, KhmerR8Runtime.pauseAfterSentenceMs("Hello,"));
    }

    @Test public void unknownOrEmptyBoundaryUsesSmallFallback() {
        assertEquals(100, KhmerR8Runtime.pauseAfterSentenceMs("word"));
        assertEquals(100, KhmerR8Runtime.pauseAfterSentenceMs(""));
        assertEquals(100, KhmerR8Runtime.pauseAfterSentenceMs(null));
    }
}
