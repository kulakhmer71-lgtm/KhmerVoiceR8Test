package com.google.speech.tts.engine;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class StringHandlerTest {
    @Test
    public void nfcPreservesUtf8KhmerText() {
        byte[] input = "សួស្តី ខ្មែរ".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(input, StringHandler.normalizeNFC(input));
    }

    @Test
    public void nfkcReturnsUtf8Text() {
        byte[] input = "សួស្តី ខ្មែរ".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(input, StringHandler.normalizeNFKC(input));
    }

    @Test
    public void nullInputRemainsNull() {
        assertNull(StringHandler.normalizeNFC(null));
        assertNull(StringHandler.normalizeNFKC(null));
    }

    @Test
    public void exposesPublicNoArgumentConstructor() throws Exception {
        StringHandler.class.getConstructor().newInstance();
    }
}
