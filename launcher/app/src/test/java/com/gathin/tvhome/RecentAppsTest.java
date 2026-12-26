package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

/** Plain JVM tests for recent_apps: which ones, from where, and what counts as pressing Home twice. */
public class RecentAppsTest {
    @Test
    public void theLatestFirstAndOnlyThoseStillThere() {
        Map<String, Object> opened = new HashMap<>();
        opened.put("a.old", 100L);
        opened.put("b.latest", 900L);
        opened.put("c.gone", 800L);
        opened.put("d.middle", 500L);
        opened.put("not a time", "text");
        assertEquals(Arrays.asList("b.latest", "d.middle", "a.old"), RecentApps.latest(opened, app -> !app.equals("c.gone"), 8));
        assertEquals("no more than asked for", Arrays.asList("b.latest", "c.gone"), RecentApps.latest(opened, app -> true, 2));
        assertEquals(Collections.emptyList(), RecentApps.latest(new HashMap<>(), app -> true, 8));
    }

    @Test
    public void twoPressesOfHome() {
        assertTrue(RecentApps.twice(1_000, 1_250));
        assertTrue(RecentApps.twice(1_000, 1_500));
        assertFalse("too slow to be one gesture", RecentApps.twice(1_000, 1_501));
        assertFalse("no press before", RecentApps.twice(0, 300));
    }

    @Test
    public void fromInsideAnAppItStartsOnTheOneBefore() {
        assertEquals(1, RecentApps.first(true, 4));
        assertEquals("nowhere else to go", 0, RecentApps.first(true, 1));
        assertEquals(0, RecentApps.first(false, 4));
    }
}
