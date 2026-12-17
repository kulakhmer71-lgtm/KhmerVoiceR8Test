package com.kula.khmervoicer8;

/**
 * Strict validation for PCM returned by the native KHM R8 backend.
 *
 * Contract: mono, signed 16-bit little-endian PCM at 22,050 Hz.
 * This class does not synthesize or repair audio; it rejects malformed,
 * empty, silent, or severely clipped output before Android TTS receives it.
 */
final class Pcm16Validator {
    static final int SAMPLE_RATE_HZ = 22050;
    private static final int MIN_PEAK = 64;
    private static final double MIN_RMS = 8.0;
    private static final double MAX_CLIPPED_FRACTION = 0.05;

    static final class Result {
        final boolean valid;
        final String detail;
        final int sampleCount;
        final int peak;
        final double rms;
        final double clippedFraction;

        Result(boolean valid, String detail, int sampleCount, int peak,
               double rms, double clippedFraction) {
            this.valid = valid;
            this.detail = detail;
            this.sampleCount = sampleCount;
            this.peak = peak;
            this.rms = rms;
            this.clippedFraction = clippedFraction;
        }
    }

    private Pcm16Validator() {}

    static Result validate(byte[] pcm) {
        if (pcm == null) return invalid("PCM is null", 0, 0, 0.0, 0.0);
        if (pcm.length == 0) return invalid("PCM is empty", 0, 0, 0.0, 0.0);
        if ((pcm.length & 1) != 0) {
            return invalid("PCM16 byte count must be even", 0, 0, 0.0, 0.0);
        }

        int count = pcm.length / 2;
        long sumSquares = 0L;
        int peak = 0;
        int clipped = 0;
        for (int i = 0; i < pcm.length; i += 2) {
            int unsigned = (pcm[i] & 0xff) | ((pcm[i + 1] & 0xff) << 8);
            int sample = (short) unsigned;
            int magnitude = Math.abs(sample);
            if (magnitude > peak) peak = magnitude;
            if (magnitude >= 32760) clipped++;
            sumSquares += (long) sample * sample;
        }

        double rms = Math.sqrt((double) sumSquares / count);
        double clippedFraction = (double) clipped / count;
        if (peak < MIN_PEAK || rms < MIN_RMS) {
            return invalid("PCM is silent or below minimum signal level",
                    count, peak, rms, clippedFraction);
        }
        if (clippedFraction > MAX_CLIPPED_FRACTION) {
            return invalid("PCM clipping exceeds 5 percent of samples",
                    count, peak, rms, clippedFraction);
        }

        return new Result(true, "PCM16 mono candidate passed signal checks",
                count, peak, rms, clippedFraction);
    }

    private static Result invalid(String detail, int count, int peak,
                                  double rms, double clippedFraction) {
        return new Result(false, detail, count, peak, rms, clippedFraction);
    }
}
