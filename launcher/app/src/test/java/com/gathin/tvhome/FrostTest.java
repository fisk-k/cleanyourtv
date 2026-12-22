package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class FrostTest {
    @Test
    public void aPlainPictureStaysPlain() {
        int[] in = new int[40 * 30], out = new int[in.length];
        Arrays.fill(in, 0xFF336699);
        Frost.box(in, out, 40, 30);
        for (int p : out) assertEquals(0xFF336699, p);
    }

    @Test
    public void twoPassesSpreadAPointAndKeepItsPlace() {
        int w = 31, h = 21;
        int[] in = new int[w * h], turned = new int[w * h], out = new int[w * h];
        Arrays.fill(in, 0xFF000000);
        in[10 * w + 15] = 0xFFFFFFFF;
        Frost.box(in, turned, w, h);
        Frost.box(turned, out, h, w);
        assertTrue((out[10 * w + 15] & 0xFF) > 0);
        assertEquals(out[10 * w + 11], out[10 * w + 19]);
        assertEquals(out[6 * w + 15], out[14 * w + 15]);
        assertEquals(0xFF000000, out[0]);
    }

    @Test
    public void whiteIsHeldBackForTheTextOverIt() {
        assertTrue((Frost.tone(0xFFFFFFFF) & 0xFF) <= 170);
        assertEquals(0xFF000000, Frost.tone(0xFF000000));
    }
}
