package com.kula.khmervoicer8;

import static org.junit.Assert.*;
import org.junit.Test;

public class LegacySynthesisProtoTest {
    @Test public void textRequestUsesNestedBixAndBiwFieldOne() {
        byte[] request = LegacySynthesisProto.textRequest("ខ្មែរ");
        assertArrayEquals(new byte[] {
                10, 17, 10, 15,
                (byte)0xe1, (byte)0x9e, (byte)0x81,
                (byte)0xe1, (byte)0x9f, (byte)0x92,
                (byte)0xe1, (byte)0x9e, (byte)0x98,
                (byte)0xe1, (byte)0x9f, (byte)0x82,
                (byte)0xe1, (byte)0x9e, (byte)0x9a
        }, request);
    }

    @Test public void engineRequestContainsAudioConfigExtensionAnd22050Hz() {
        byte[] request = LegacySynthesisProto.engineRequest22050Hz();
        assertTrue(request.length > 10);
        assertEquals(16, request[0] & 0xff);
        assertEquals(1, request[1] & 0xff);
        assertEquals(24, request[2] & 0xff);
        assertEquals(0x80, request[3] & 0xff);
        assertEquals(0x04, request[4] & 0xff);
    }

    @Test public void decodesPcm16AndSampleRateFromGrecoResponse() throws Exception {
        // Recovered bgl field 1 status=1; field 4 beh { field 1 PCM [1,2], field 2 rate 22050 }.
        byte[] response = new byte[] {8, 1, 34, 8, 10, 2, 1, 2, 16, (byte)0xA2, (byte)0xAC, 1};
        LegacySynthesisProto.Response decoded = LegacySynthesisProto.decodeResponse(response);
        assertEquals(Integer.valueOf(1), decoded.status);
        assertArrayEquals(new byte[] {1, 2}, decoded.pcm);
        assertEquals(Integer.valueOf(22050), decoded.sampleRate);
    }
}
