package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class HomeFeedTest {
    private static HomeFeed.Item item(String app, String title, int done, long when) {
        return new HomeFeed.Item(app, title, null, null, "app://" + title, done, 0, when, 16f / 9f);
    }

    private static String titles(List<HomeFeed.Item> items) {
        List<String> out = new ArrayList<>();
        for (HomeFeed.Item one : items) out.add(one.title);
        return String.join(" ", out);
    }

    @Test
    public void whatHasNoDateGoesByWhenItsAppWasOpened() {
        List<HomeFeed.Item> all = Arrays.asList(item("anime", "new", 300, 9_000), item("anime", "old", 300, 1_000),
                item("films", "first", 300, 0), item("films", "second", 300, 0));
        assertEquals("new first second old", titles(HomeFeed.latestFirst(all, app -> 5_000)));
        assertEquals("the app was never opened from Home", "new old first second", titles(HomeFeed.latestFirst(all, app -> 0)));
    }

    @Test
    public void theRowIsDrawnAgainOnlyWhenSomethingInItIsAnother() {
        List<HomeFeed.Item> one = Arrays.asList(item("a", "x", 300, 1), item("a", "y", 100, 1));
        assertTrue(HomeContent.same(one, Arrays.asList(item("a", "x", 300, 5), item("a", "y", 100, 5))));
        assertFalse(HomeContent.same(one, Arrays.asList(item("a", "x", 310, 1), item("a", "y", 100, 1))));
        assertFalse(HomeContent.same(one, Arrays.asList(item("a", "y", 100, 1), item("a", "x", 300, 1))));
        assertFalse(HomeContent.same(one, Collections.emptyList()));
    }

    @Test
    public void whatIsLeftIsSaidInMinutes() {
        assertEquals("the app does not say", 0, HomeContent.minutes(0));
        assertEquals(1, HomeContent.minutes(20_000));
        assertEquals(18, HomeContent.minutes(18 * 60_000 + 10_000));
        assertEquals(65, HomeContent.minutes(65 * 60_000));
    }
}
