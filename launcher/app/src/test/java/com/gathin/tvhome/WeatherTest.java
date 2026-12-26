package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WeatherTest {
    @Test
    public void nightHasItsOwnClearAndPartlyCloudySky() {
        assertEquals(R.drawable.ic_sky_clear, Weather.icon(0, true));
        assertEquals(R.drawable.ic_sky_night, Weather.icon(1, false));
        assertEquals(R.drawable.ic_sky_partly_night, Weather.icon(2, false));
        assertEquals(R.drawable.ic_sky_cloudy, Weather.icon(3, false));
    }

    @Test
    public void everyKindOfWeatherIsDrawnAndSaid() {
        int[][] all = {{45, R.drawable.ic_sky_fog, R.string.sky_fog}, {53, R.drawable.ic_sky_rain, R.string.sky_drizzle},
                {63, R.drawable.ic_sky_rain, R.string.sky_rain}, {75, R.drawable.ic_sky_snow, R.string.sky_snow},
                {81, R.drawable.ic_sky_rain, R.string.sky_showers}, {86, R.drawable.ic_sky_snow, R.string.sky_snow},
                {95, R.drawable.ic_sky_storm, R.string.sky_storm}};
        for (int[] one : all) {
            assertEquals("code " + one[0], one[1], Weather.icon(one[0], true));
            assertEquals("code " + one[0], one[2], Weather.words(one[0]));
        }
        assertEquals(R.string.sky_snow_soon, Weather.soon(71));
        assertEquals(R.string.sky_storm_soon, Weather.soon(96));
        assertEquals(R.string.sky_rain_soon, Weather.soon(80));
    }
}
