package io.github.fiskk.homefeed;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.content.SharedPreferences;

import org.junit.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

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

    private static final long NOW = 1_800_000_000_000L, MINUTE = 60_000;

    /** What was written down {@code ago} ms before NOW, or after it when negative. */
    private static Kept kept(long ago) {
        Kept kept = new Kept();
        kept.edit().putString("place", "Paris").putInt("degrees", 24).putInt("code", 51).putBoolean("day", true).putLong("at", NOW - ago).apply();
        return kept;
    }

    @Test
    public void whatWasJustFetchedIsTold() {
        Kept kept = kept(26 * MINUTE);
        long read = NOW + 800;   // the network takes a while: it is written down later than it was asked for
        long[] said = Weather.now(kept, true, NOW, prefs -> prefs.edit().putInt("degrees", 26).putInt("code", 2).putLong("at", read).apply());
        assertArrayEquals(new long[] {26, 2, 1, 0, 0, read}, said);
    }

    @Test
    public void withoutTheNetworkTheLastOneIsTold() {
        long[] said = Weather.now(kept(26 * MINUTE), true, NOW, prefs -> {
            throw new IOException("offline");
        });
        assertEquals(24, said[0]);
    }

    @Test
    public void neitherAnOldOneNorOneOfAClockSetBackIsTold() {
        assertNull(Weather.now(kept(4 * 60 * MINUTE), false, NOW, null));
        assertNull(Weather.now(kept(-24 * 60 * MINUTE), false, NOW, null));
        assertNull("no city", Weather.now(new Kept(), true, NOW, null));
    }

    /** Preferences that are only in memory. */
    private static final class Kept implements SharedPreferences, SharedPreferences.Editor {
        private final Map<String, Object> all = new HashMap<>();

        @SuppressWarnings("unchecked")
        private <T> T get(String key, T other) {
            return all.containsKey(key) ? (T) all.get(key) : other;
        }

        private Editor put(String key, Object value) {
            all.put(key, value);
            return this;
        }

        @Override public Map<String, ?> getAll() { return all; }
        @Override public String getString(String key, String other) { return get(key, other); }
        @Override public Set<String> getStringSet(String key, Set<String> other) { return get(key, other); }
        @Override public int getInt(String key, int other) { return get(key, other); }
        @Override public long getLong(String key, long other) { return get(key, other); }
        @Override public float getFloat(String key, float other) { return get(key, other); }
        @Override public boolean getBoolean(String key, boolean other) { return get(key, other); }
        @Override public boolean contains(String key) { return all.containsKey(key); }
        @Override public Editor edit() { return this; }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) { }
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) { }
        @Override public Editor putString(String key, String value) { return put(key, value); }
        @Override public Editor putStringSet(String key, Set<String> value) { return put(key, value); }
        @Override public Editor putInt(String key, int value) { return put(key, value); }
        @Override public Editor putLong(String key, long value) { return put(key, value); }
        @Override public Editor putFloat(String key, float value) { return put(key, value); }
        @Override public Editor putBoolean(String key, boolean value) { return put(key, value); }
        @Override public Editor remove(String key) { all.remove(key); return this; }
        @Override public Editor clear() { all.clear(); return this; }
        @Override public boolean commit() { return true; }
        @Override public void apply() { }
    }
}
