package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

/** Plain JVM tests for wallpaper_by_light: the groups made from how light the pictures are. */
public class WallpaperLightTest {
    private static Set<String> set(String... names) {
        return new HashSet<>(Arrays.asList(names));
    }

    private static Map<String, Integer> light(Object... pairs) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put((String) pairs[i], (Integer) pairs[i + 1]);
        return out;
    }

    @Test
    public void lightestInTheMorningAndDarkestAtNight() {
        Map<String, Set<String>> groups = WallpaperLight.thirds(light("a", 10, "b", 200, "c", 90, "d", 30, "e", 180, "f", 70));
        assertEquals(set("b", "e"), groups.get(WallpaperMood.MORNING));
        assertEquals(set("c", "f"), groups.get(WallpaperMood.EVENING));
        assertEquals(set("a", "d"), groups.get(WallpaperMood.NIGHT));
    }

    @Test
    public void everyPictureIsInOneGroupAndNoGroupIsEmpty() {
        for (int n = 3; n < 20; n++) {
            Map<String, Integer> light = new LinkedHashMap<>();
            for (int i = 0; i < n; i++) light.put("p" + i, 7 * i % 5);   // many as light as each other
            Map<String, Set<String>> groups = WallpaperLight.thirds(light);
            int all = 0;
            for (String mood : WallpaperMood.ALL) {
                int size = groups.get(mood).size();
                assertTrue(n + " " + mood, size >= n / 3 && size <= n / 3 + 1);
                all += size;
            }
            assertEquals(n, all);
        }
    }

    @Test
    public void aCollectionTooSmallToDivideHasNoGroups() {
        assertTrue(WallpaperLight.thirds(light()).isEmpty());
        assertTrue(WallpaperLight.thirds(light("a", 10, "b", 200)).isEmpty());
    }

    @Test
    public void meanLightness() {
        assertEquals(0, WallpaperLight.mean(new int[0]));
        assertEquals(0, WallpaperLight.mean(new int[] {0xFF000000}));
        assertEquals(255, WallpaperLight.mean(new int[] {0xFFFFFFFF, 0xFFFFFFFF}));
        assertEquals(127, WallpaperLight.mean(new int[] {0xFFFFFFFF, 0xFF000000}));
        // Green looks lighter than blue.
        assertTrue(WallpaperLight.mean(new int[] {0xFF00FF00}) > WallpaperLight.mean(new int[] {0xFF0000FF}));
    }
}
