package com.gathin.tvhome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.After;
import org.junit.Test;

/** Plain JVM tests for wallpaper_tint: a picture's main colour and what it does to the glass. */
public class ToneTest {
    private static final int ICE = 0xFFF0FAFF, RIM = 0xFFCFE6F7;

    @After
    public void ownBlueAgain() {
        Tone.use(null);
    }

    private static int[] picture(int color, int other, int others) {
        int[] pixels = new int[Tone.WIDTH * Tone.HEIGHT];
        Arrays.fill(pixels, color);
        Arrays.fill(pixels, 0, others, other);
        return pixels;
    }

    private static float light(int argb) {
        return 0.213f * (argb >> 16 & 0xFF) + 0.715f * (argb >> 8 & 0xFF) + 0.072f * (argb & 0xFF);
    }

    private static float apart(float a, float b) {
        return Math.abs((a - b + 540f) % 360f - 180f);
    }

    @Test
    public void withoutATintTheGlassKeepsItsColors() {
        assertEquals(ICE, Tone.of(ICE));
        assertArrayEquals(new int[] {ICE, 0x59CFE6F7}, Tone.of(new int[] {ICE, 0x59CFE6F7}));
        assertNull(Tone.filter());
    }

    @Test
    public void theHueThatCoversMostWins() {
        // Mostly a deep pink, with a small patch of vivid green.
        float[] main = Tone.main(picture(0xFFB0307A, 0xFF20FF20, 60));
        assertTrue("hue " + main[0], apart(main[0], Tone.hue(0xFFB0307A)) < 3f);
        assertEquals(1f, main[1], 0f);
    }

    @Test
    public void redOnBothSidesOfZeroIsStillRed() {
        float[] main = Tone.main(picture(0xFFD02030, 0xFFD03020, Tone.WIDTH * Tone.HEIGHT / 2));
        assertTrue("hue " + main[0], apart(main[0], 0f) < 8f);
    }

    @Test
    public void greyAndNearlyBlackPicturesLeaveTheGlassAlone() {
        assertNull(Tone.from(Tone.main(picture(0xFF808080, 0xFFFFFFFF, 200))));
        assertNull(Tone.from(Tone.main(picture(0xFF000000, 0xFF0A1420, 300))));
        // A few coloured dots on black are not the picture's colour either.
        assertNull(Tone.from(Tone.main(picture(0xFF000000, 0xFFFF8000, 6))));
    }

    @Test
    public void theGlassTurnsToTheHueAndKeepsItsLightness() {
        for (int color : new int[] {0xFFE03060, 0xFFE08020, 0xFF30B060, 0xFF8040E0}) {
            Tone tone = Tone.from(Tone.main(picture(color, color, 0)));
            assertNotNull(tone);
            Tone.use(tone);
            int rim = Tone.of(RIM), ice = Tone.of(ICE);
            assertTrue(Integer.toHexString(rim) + " for " + Integer.toHexString(color), apart(Tone.hue(rim), Tone.hue(color)) < 25f);
            assertEquals(light(RIM), light(rim), 14f);
            // Dark writing stands on the highlight: it has to stay almost white.
            assertTrue(Integer.toHexString(ice), light(ice) > 236f);
        }
    }

    @Test
    public void whiteBlackAndTransparencyStayAsTheyAre() {
        Tone.use(Tone.from(new float[] {330f, 1f}));
        assertEquals(0xFFFFFFFF, Tone.of(0xFFFFFFFF));
        assertEquals(0xFF000000, Tone.of(0xFF000000));
        assertEquals(0x59, Tone.of(0x59CFE6F7) >>> 24);
        assertEquals(0, Tone.of(0x00FFFFFF) >>> 24);
    }
}
