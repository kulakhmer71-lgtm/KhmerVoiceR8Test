package com.kula.khmervoicer8;

import org.junit.Test;
import static org.junit.Assert.*;

public class Pcm16ValidatorTest {
    @Test public void acceptsNonSilentPcm16() {
        byte[] pcm = new byte[2200];
        for (int i = 0; i < pcm.length / 2; i++) {
            short sample = (short) (12000.0 * Math.sin(2.0 * Math.PI * 440.0 * i / 22050.0));
            pcm[i * 2] = (byte) (sample & 0xff);
            pcm[i * 2 + 1] = (byte) ((sample >>> 8) & 0xff);
        }
        Pcm16Validator.Result result = Pcm16Validator.validate(pcm);
        assertTrue(result.detail, result.valid);
        assertEquals(1100, result.sampleCount);
    }

    @Test public void rejectsNullEmptyAndOddLengthBuffers() {
        assertFalse(Pcm16Validator.validate(null).valid);
        assertFalse(Pcm16Validator.validate(new byte[0]).valid);
        assertFalse(Pcm16Validator.validate(new byte[] {1, 2, 3}).valid);
    }

    @Test public void rejectsDigitalSilence() {
        assertFalse(Pcm16Validator.validate(new byte[2048]).valid);
    }

    @Test public void rejectsSeverelyClippedPcm() {
        byte[] pcm = new byte[2048];
        for (int i = 0; i < pcm.length; i += 2) {
            pcm[i] = (byte) 0xff;
            pcm[i + 1] = (byte) 0x7f;
        }
        assertFalse(Pcm16Validator.validate(pcm).valid);
    }
}
