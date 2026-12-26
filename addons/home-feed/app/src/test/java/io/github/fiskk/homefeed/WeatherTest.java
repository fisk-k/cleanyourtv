package io.github.fiskk.homefeed;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class WeatherTest {
    private static final long[] HOURS = {1000, 2000, 3000, 4000};

    @Test
    public void theNextRainIsTheFirstLikelyOneAhead() {
        int[] codes = {61, 3, 61, 80}, likely = {90, 0, 40, 70};
        assertEquals("the hour that has begun is past, and 40 % is not likely", 3, Weather.next(3, 1500, HOURS, codes, likely));
        assertEquals(-1, Weather.next(3, 1500, HOURS, new int[] {61, 1, 2, 3}, likely));
        assertEquals("it is raining already", -1, Weather.next(61, 500, HOURS, codes, likely));
        assertEquals("fog is not rain", -1, Weather.next(0, 500, HOURS, new int[] {45, 45, 45, 45}, new int[] {90, 90, 90, 90}));
    }

    @Test
    public void aCityIsToldFromAnother() {
        assertEquals("Texas, United States", new Weather.Place("Paris", "Texas", "United States", "US", 33.66, -95.55).where());
        assertEquals("Germany", new Weather.Place("Berlin", "Berlin", "Germany", "DE", 52.5, 13.4).where());
        assertEquals("Monaco", new Weather.Place("Monte-Carlo", "", "Monaco", "MC", 43.7, 7.4).where());
    }

    @Test
    public void aboutAKilometreIsEnough() {
        assertEquals("40.42", Weather.rounded(40.41650));
        assertEquals("-3.70", Weather.rounded(-3.70256));
    }
}
