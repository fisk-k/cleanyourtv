package io.github.fiskk.homefeed;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class ListingsTest {
    private static final long NOW = 1_800_000_000_000L, DAY = 24L * 60 * 60 * 1000;

    private static Listing one(String app, String title, int kind, int done, long when) {
        return new Listing(app, title, null, null, "app://" + title, kind, done, 0, 16f / 9f, when);
    }

    @Test
    public void whatIsHalfWatchedIsNeitherOverNorForgottenNorSuggested() {
        assertTrue(Listings.stillGoing(one("a", "x", Listing.GOING, 300, NOW - DAY), NOW));
        assertTrue("an app may not say how far", Listings.stillGoing(one("a", "x", Listing.GOING, -1, 0), NOW));
        assertFalse(Listings.stillGoing(one("a", "x", Listing.GOING, 990, NOW - DAY), NOW));
        assertTrue("the next episode has not begun", Listings.stillGoing(one("a", "x", Listing.NEXT, 1000, NOW - DAY), NOW));
        assertFalse(Listings.stillGoing(one("a", "x", Listing.GOING, 300, NOW - 100 * DAY), NOW));
        assertFalse(Listings.stillGoing(one("a", "x", Listing.OTHER, 300, NOW), NOW));
    }

    @Test
    public void oneSeriesIsShownOnceForEachApp() {
        List<Listing> all = Arrays.asList(one("a", "Soul Eater", Listing.GOING, 100, 3), one("a", "soul eater", Listing.GOING, 50, 2),
                one("b", "Soul Eater", Listing.GOING, 10, 1), one("b", "Lain", Listing.GOING, 10, 1));
        List<Listing> once = Listings.once(all, 9);
        assertEquals(3, once.size());
        assertEquals(100, once.get(0).done);
        assertEquals(2, Listings.once(all, 2).size());
    }

    @Test
    public void whatCannotBeOpenedOrNamedIsLeftOut() {
        Listing closed = new Listing("a", "x", null, null, null, Listing.GOING, 1, 0, 1f, 0);
        Listing nameless = new Listing("a", null, null, null, "app://1", Listing.GOING, 1, 0, 1f, 0);
        assertTrue(Listings.once(Arrays.asList(closed, nameless), 5).isEmpty());
    }

    @Test
    public void anAppsOwnRowIsKnownByItsName() {
        assertTrue(Listings.saysGoing("Continue Watching"));
        assertTrue(Listings.saysGoing("Seguir viendo"));
        assertFalse(Listings.saysGoing("Library - Movies"));
        assertFalse(Listings.saysGoing(null));
    }

    @Test
    public void theLineUnderATitleSaysTheEpisode() {
        assertEquals("S2 E5 \u00B7 The end", Listings.detail("2", "5", "The end", "About it"));
        assertEquals("E5", Listings.detail(null, "5", " ", null));
        assertEquals("The end", Listings.detail("2", null, "The end", null));
        assertEquals("About it all", Listings.detail(null, null, null, "About it\n  all "));
        assertNull(Listings.detail(null, "", null, " "));
    }

    @Test
    public void howFarItIs() {
        assertEquals(250, Listings.done(250, 1000));
        assertEquals(1000, Listings.done(5000, 1000));
        assertEquals(-1, Listings.done(100, 0));
        assertEquals(-1, Listings.done(-1, 1000));
        assertEquals(2f / 3f, Listings.ratio("4"), 0.001f);
        assertEquals(16f / 9f, Listings.ratio(null), 0.001f);
    }

    @Test
    public void aPictureIsReadNoLargerThanNeeded() {
        assertEquals(1, Pictures.sample(200, 131));
        assertEquals(2, Pictures.sample(338, 131));
        assertEquals(8, Pictures.sample(1100, 131));
        assertEquals(1, Pictures.sample(90, 131));
        assertFalse(Pictures.name("https://a/1", 131).equals(Pictures.name("https://a/1", 132)));
        assertTrue(Pictures.name("https://a/1", 131).matches("[a-z0-9]+-131"));
    }
}
