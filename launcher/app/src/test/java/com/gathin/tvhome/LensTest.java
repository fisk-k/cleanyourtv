package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class LensTest {
    private static int[] plain(int color) {
        int[] frost = new int[Frost.WIDTH * Frost.HEIGHT];
        Arrays.fill(frost, color);
        return frost;
    }

    private static int light(int p) {
        return (p >> 16 & 0xFF) + (p >> 8 & 0xFF) + (p & 0xFF);
    }

    @Test
    public void theRimIsBrighterThanTheMiddleAndTheTopLeftTheBrightest() {
        int w = 100, h = 60;
        int[] p = new Lens(plain(0xFF406080), 1280, 720, 200, 100, 300, 180, 26, 1.33f).pixels(w, h);
        int middle = light(p[30 * w + 50]), top = light(p[50]), side = light(p[30 * w + 99]);
        assertTrue(top > middle);
        assertTrue(side > middle);
        assertTrue(top > side);
    }

    @Test
    public void aPanelIsSolid() {
        // Nothing sharp may show through: the text of what is behind would mix with the menu's own.
        for (int p : new Lens(plain(0xFFFFFFFF), 1280, 720, 0, 0, 300, 180, 26, 1.33f).pixels(30, 18)) assertEquals(255, p >>> 24);
    }

    @Test
    public void aPanelAtTheScreensEdgeStaysInsideThePicture() {
        // The rim looks past the edge of the screen here: it must find the picture mirrored, not run out of it.
        new Lens(plain(0xFF102030), 1280, 720, -40, 600, 1400, 200, 30, 1.33f).pixels(200, 40);
    }

    @Test
    public void whiteTextStaysReadableOverTheBrightestPicture() {
        int bright = Frost.tone(0xFFFFFFFF);
        int[] p = new Lens(plain(bright), 1280, 720, 200, 100, 300, 180, 26, 1.33f).pixels(100, 60);
        for (int y = 15; y < 45; y++) assertTrue(light(p[y * 100 + 50]) / 3 < 118);   // 4.5:1 against white
    }
}
