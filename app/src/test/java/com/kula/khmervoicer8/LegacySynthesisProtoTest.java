package com.kula.khmervoicer8;

import static org.junit.Assert.*;
import org.junit.Test;

public class LegacySynthesisProtoTest {
    @Test public void textRequestMatchesOriginalBixBiwAndBjdVoiceSettings() {
        byte[] request = LegacySynthesisProto.textRequest("ខ្មែរ");
        assertArrayEquals(new byte[] {
                10, 17, 10, 15,
                (byte)0xe1, (byte)0x9e, (byte)0x81,
                (byte)0xe1, (byte)0x9f, (byte)0x92,
                (byte)0xe1, (byte)0x9e, (byte)0x98,
                (byte)0xe1, (byte)0x9f, (byte)0x82,
                (byte)0xe1, (byte)0x9e, (byte)0x9a,
                (byte)0xa2, 1, 15,
                21, 0, 0, (byte)0x80, 0x3f,
                29, 0, 0, (byte)0x80, 0x3f,
                53, 0, 0, (byte)0x80, 0x3f,
                69, 0, 0, (byte)0x80, 0x3f, 72, 0
        }, request);
    }

    @Test public void engineRequestContainsOriginalAudioConfigExtensionAnd22050Hz() {
        byte[] request = LegacySynthesisProto.engineRequest22050Hz();
        assertTrue(request.length > 10);
        assertEquals(16, request[0] & 0xff); // bfw field 2 = true
        assertEquals(1, request[1] & 0xff);
        assertEquals(24, request[2] & 0xff); // bfw field 3 = 512
        assertEquals(0x80, request[3] & 0xff);
        assertEquals(0x04, request[4] & 0xff);
    }

    @Test public void decodesOriginalBglStatusFieldFiveAndBehPcmFields() throws Exception {
        // bgl field 5 status=1; field 4 beh { field 1 PCM [1,2], field 2 rate 22050 }.
        byte[] response = new byte[] {40, 1, 34, 8, 10, 2, 1, 2, 16, (byte)0xA2, (byte)0xAC, 1};
        LegacySynthesisProto.Response decoded = LegacySynthesisProto.decodeResponse(response);
        assertEquals(Integer.valueOf(1), decoded.status);
        assertArrayEquals(new byte[] {1, 2}, decoded.pcm);
        assertEquals(Integer.valueOf(22050), decoded.sampleRate);
    }

    @Test public void decodesTerminalStatusZeroFromFieldFive() throws Exception {
        LegacySynthesisProto.Response decoded =
                LegacySynthesisProto.decodeResponse(new byte[] {40, 0});
        assertEquals(Integer.valueOf(0), decoded.status);
        assertNull(decoded.pcm);
    }
}
