package io.github.shiruiliu.floatingclock;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Test;

public class HorizonTest {
    private static float[] flat(float y) {
        float[] line = new float[1280];
        Arrays.fill(line, y);
        return line;
    }

    @Test
    public void aThemesLineIsReadFromBase36() {
        assertArrayEquals(new float[] {0f, 1f, 648f / 1295f, 1f}, Horizon.read("00zzi0zz"), 0.0001f);
        assertNull(Horizon.read(null));
        assertNull(Horizon.read("00"));
        assertNull("half a place", Horizon.read("00zz00zz0"));
        assertNull(Horizon.read("00zz00!!"));
    }

    @Test
    public void theLineFallsWhereThePictureDoes() {
        float[] line = Horizon.onScreen(new float[] {0.5f, 0.5f, 0.5f, 0.5f}, 1332, 750, 1280, 720);
        assertEquals(1280, line.length);
        assertEquals("the picture sticks out fifteen pixels over the screen", 360f, line[0], 0.01f);
        float[] slope = Horizon.onScreen(new float[] {0f, 1f}, 1280, 720, 1280, 720);
        assertEquals(0f, slope[0], 0.01f);
        assertEquals(720f, slope[1279], 0.01f);
    }

    @Test
    public void aFifthOfTheDigitsIsBehindAFlatHorizon() {
        float tall = 90f, middle = Horizon.middle(flat(400f), 200, 1080, 7, tall, 720);
        assertEquals(tall / 5f, middle + tall / 2f - 400f, 0.01f);
    }

    @Test
    public void aPeakNeverHidesHalfOfADigit() {
        float[] line = flat(400f);
        Arrays.fill(line, 600, 760, 250f);
        assertTrue(Horizon.middle(line, 200, 1080, 7, 90f, 720) + 45f - 300f < 45f);
    }

    @Test
    public void theClockStaysOnTheScreen() {
        assertEquals(0.2f * 720, Horizon.middle(flat(30f), 200, 1080, 7, 90f, 720), 0.01f);
        assertEquals(0.66f * 720, Horizon.middle(flat(700f), 200, 1080, 7, 90f, 720), 0.01f);
    }
}
