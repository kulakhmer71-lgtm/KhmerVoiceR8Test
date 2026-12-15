package com.kula.khmervoicer8;

import static org.junit.Assert.*;
import org.junit.Test;
import java.io.ByteArrayOutputStream;

public class LegacySynthesisProtoTest {
    @Test public void textRequestUsesNestedBixAndBiwFieldOne() {
        byte[] request = LegacySynthesisProto.textRequest("ខ្មែរ");
        assertArrayEquals(new byte[] {10, 9, 10, 7, (byte)0xe1, (byte)0x9e, (byte)0x81,
                (byte)0xe1, (byte)0x9f, (byte)0x92, (byte)0xe1, (byte)0x9e, (byte)0x9a}, request);
    }

    @Test public void engineRequestContainsAudioConfigExtensionAnd22050Hz() {
        byte[] request = LegacySynthesisProto.engineRequest22050Hz();
        assertTrue(request.length > 10);
        assertEquals(16, request[0] & 0xff); // field 2, bool
        assertEquals(1, request[1] & 0xff);
        assertEquals(24, request[2] & 0xff); // field 3, integer
        assertEquals(0x80, request[3] & 0xff);
        assertEquals(0x04, request[4] & 0xff);
    }

    @Test public void decodesPcm16AndSampleRateFromGrecoResponse() throws Exception {
        // bgl field 5 status=1; field 4 beh { field 1 PCM [1,2], field 2 rate 22050 }.
        byte[] response = new byte[] {40, 1, 34, 7, 10, 2, 1, 2, 16, (byte)0xA2, (byte)0xAC, 1};
        LegacySynthesisProto.Response decoded = LegacySynthesisProto.decodeResponse(response);
        assertEquals(Integer.valueOf(1), decoded.status);
        assertArrayEquals(new byte[] {1, 2}, decoded.pcm);
        assertEquals(Integer.valueOf(22050), decoded.sampleRate);
    }
}
