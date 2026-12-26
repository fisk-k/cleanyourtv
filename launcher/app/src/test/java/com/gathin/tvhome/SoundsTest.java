package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.junit.Test;

/** Plain JVM tests for nav_sounds: that what is played begins and ends in silence and never clips. */
public class SoundsTest {
    private static void soft(String name, float[] samples, float seconds) {
        assertEquals(name, seconds, samples.length / (float) Sounds.RATE, 0.001f);
        assertEquals(name, 0f, samples[0], 0f);
        assertEquals(name, 0f, samples[samples.length - 1], 0f);
        float peak = 0f, step = 0f;
        for (int i = 1; i < samples.length; i++) {
            peak = Math.max(peak, Math.abs(samples[i]));
            step = Math.max(step, Math.abs(samples[i] - samples[i - 1]));
        }
        assertTrue(name + " peak " + peak, peak > 0.15f && peak < 0.95f);
        assertTrue(name + " jumps by " + step, step < 0.35f);
    }

    @Test
    public void bothBeginAndEndInSilence() {
        soft("tick", Sounds.tick(), 0.05f);
        soft("notes", Sounds.notes(), 0.32f);
    }

    @Test
    public void theFileSaysWhatItHolds() {
        byte[] file = Sounds.wav(new float[] {0f, 0.5f, -1f, 2f});
        ByteBuffer in = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(44 + 8, file.length);
        assertEquals("RIFF", new String(file, 0, 4));
        assertEquals(file.length - 8, in.getInt(4));
        assertEquals("WAVEfmt ", new String(file, 8, 8));
        assertEquals(1, in.getShort(22));
        assertEquals(Sounds.RATE, in.getInt(24));
        assertEquals(16, in.getShort(34));
        assertEquals("data", new String(file, 36, 4));
        assertEquals(8, in.getInt(40));
        assertEquals(0, in.getShort(44));
        assertEquals(16384, in.getShort(46));
        assertEquals(-32767, in.getShort(48));
        assertEquals("too loud is held at the most there is", 32767, in.getShort(50));
    }

    @Test
    public void aSoundComesFromTheSideFocusGoesTo() {
        assertEquals(1f, Sounds.left(0f), 0f);
        assertEquals(1f, Sounds.left(-1f), 0f);
        assertEquals(0.55f, Sounds.left(1f), 0.001f);
        assertEquals("past the edge of the screen", 0.55f, Sounds.left(3f), 0.001f);
    }
}
