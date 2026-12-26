package io.github.shiruiliu.floatingclock;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.Test;

public class FloatingClockViewTest {

    @Test
    public void tensOfSecondsCarriesSmoothlyAcrossBoundary() {
        float[] out = new float[3];

        // Mid-tens (01:15:25.0): no carry.
        assertFalse(FloatingClockView.carryState(4, 1 * 3600 + 15 * 60 + 25f, true, out));
        assertEquals(2f, out[0], 0.001f);

        // 0.8 s before 29 -> 30 carry: approaching 2 -> 3.
        assertTrue(FloatingClockView.carryState(4, 1 * 3600 + 15 * 60 + 29.2f, true, out));
        assertEquals(2f, out[0], 0.001f);
        assertEquals(3f, out[1], 0.001f);
        assertTrue(out[2] > 0f && out[2] < 0.5f);

        // Exactly at 30.0 s: halfway between 2 and 3.
        assertTrue(FloatingClockView.carryState(4, 1 * 3600 + 15 * 60 + 30f, true, out));
        assertEquals(2f, out[0], 0.001f);
        assertEquals(3f, out[1], 0.001f);
        assertEquals(0.5f, out[2], 0.001f);

        // 0.8 s after 30.0 s: finishing 2 -> 3.
        assertTrue(FloatingClockView.carryState(4, 1 * 3600 + 15 * 60 + 30.8f, true, out));
        assertEquals(2f, out[0], 0.001f);
        assertEquals(3f, out[1], 0.001f);
        assertTrue(out[2] > 0.5f && out[2] < 1f);
    }

    @Test
    public void midnightWrapsHoursFrom23To00() {
        float[] out = new float[3];

        // 23:59:59.5 -> approaching 00:00:00
        float sec = 23 * 3600 + 59 * 60 + 59.5f;
        assertTrue(FloatingClockView.carryState(0, sec, true, out));
        assertEquals(2f, out[0], 0.001f);
        assertEquals(0f, out[1], 0.001f);

        assertTrue(FloatingClockView.carryState(1, sec, true, out));
        assertEquals(3f, out[0], 0.001f);
        assertEquals(0f, out[1], 0.001f);

        // 00:00:00.5 -> completing 23 -> 00
        assertTrue(FloatingClockView.carryState(0, 0.5f, true, out));
        assertEquals(2f, out[0], 0.001f);
        assertEquals(0f, out[1], 0.001f);

        assertTrue(FloatingClockView.carryState(1, 0.5f, true, out));
        assertEquals(3f, out[0], 0.001f);
        assertEquals(0f, out[1], 0.001f);
    }

    @Test
    public void twelveHourClockReadsTwelveAtMidnightAndNoon() {
        assertEquals(12, FloatingClockView.hour(0, false));
        assertEquals(12, FloatingClockView.hour(12, false));
        assertEquals(1, FloatingClockView.hour(13, false));
        assertEquals(11, FloatingClockView.hour(23, false));
        assertEquals(0, FloatingClockView.hour(0, true));
        assertEquals(23, FloatingClockView.hour(23, true));
    }

    @Test
    public void twelveHourClockCarriesFromTwelveToOne() {
        float[] out = new float[3];
        float sec = 12 * 3600 + 59 * 60 + 59.5f;
        assertTrue(FloatingClockView.carryState(0, sec, false, out));
        assertEquals(1f, out[0], 0.001f);
        assertEquals(0f, out[1], 0.001f);
        assertTrue(FloatingClockView.carryState(1, sec, false, out));
        assertEquals(2f, out[0], 0.001f);
        assertEquals(1f, out[1], 0.001f);
    }

    @Test
    public void picturesAreNeverSampledBelowTheScreen() {
        assertEquals(1, HomeFeed.sampleSize(1280f / 1920));
        assertEquals(2, HomeFeed.sampleSize(0.5f));
        assertEquals(2, HomeFeed.sampleSize(1280f / 3840));
        assertEquals(1, HomeFeed.sampleSize(2f));
    }

    @Test
    public void aPicturesNameComesUpStaysAndGoes() {
        assertEquals(0f, FloatingClockView.titleAlpha(-1), 0f);
        assertEquals(0f, FloatingClockView.titleAlpha(0), 0f);
        assertEquals(0.5f, FloatingClockView.titleAlpha(175), 0.001f);
        assertEquals(1f, FloatingClockView.titleAlpha(1_500), 0f);
        assertEquals(0.5f, FloatingClockView.titleAlpha(3_325), 0.001f);
        assertEquals(0f, FloatingClockView.titleAlpha(3_500), 0f);
        assertEquals(0f, FloatingClockView.titleAlpha(Long.MAX_VALUE / 2), 0f);
    }

    @Test
    public void onlyTheChannelKeysGoThroughThePictures() {
        assertEquals(1, FloatingClockView.way(KeyEvent.KEYCODE_CHANNEL_UP));
        assertEquals(-1, FloatingClockView.way(KeyEvent.KEYCODE_CHANNEL_DOWN));
        for (int key : new int[] {KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BACK}) {
            assertEquals(0, FloatingClockView.way(key));
        }
    }

    @Test
    public void theWeatherIsDrawnByItsCodeAndByNight() {
        assertEquals(R.drawable.sky_clear, FloatingClockView.sky(0, true));
        assertEquals(R.drawable.sky_night, FloatingClockView.sky(0, false));
        assertEquals(R.drawable.sky_rain, FloatingClockView.sky(61, true));
        assertEquals(R.drawable.sky_snow, FloatingClockView.sky(85, true));
        assertEquals(R.drawable.sky_storm, FloatingClockView.sky(99, false));
    }
}
