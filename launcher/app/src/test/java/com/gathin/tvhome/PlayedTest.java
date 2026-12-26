package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class PlayedTest {
    private static Played.Entry entry(String title, String by, String group, String picture, long when) {
        return new Played.Entry(title, by, "app://" + title, group, picture, -1, 0, when, 1f);
    }

    private static String titles(List<Played.Entry> all) {
        List<String> out = new ArrayList<>();
        for (Played.Entry one : all) out.add(one.title);
        return String.join(" ", out);
    }

    private static HomeFeed.Item item(String title, int done) {
        return new HomeFeed.Item("app", title, null, null, "app://" + title, done, 0, 0, 1f);
    }

    private static String names(List<HomeFeed.Item> all) {
        List<String> out = new ArrayList<>();
        for (HomeFeed.Item one : all) out.add(one.title);
        return String.join(" ", out);
    }

    @Test
    public void whatIsWrittenIsReadBack() {
        Played.Entry one = new Played.Entry("A\ttitle\nin two lines", "Someone", "https://example.org/x?y=1", "list:1", "a.jpg", 420, 61_000, 1234L, 1.5f);
        Played.Entry back = Played.read(Played.write(Collections.singletonList(one))).get(0);
        assertEquals("tabs and line ends are the file's own", "A title in two lines", back.title);
        assertEquals("Someone", back.by);
        assertEquals("https://example.org/x?y=1", back.link);
        assertEquals("list:1", back.group);
        assertEquals("a.jpg", back.picture);
        assertEquals(420, back.done);
        assertEquals(61_000, back.left);
        assertEquals(1234L, back.when);
        assertEquals(1.5f, back.ratio, 0f);
        assertEquals("a damaged line is passed over", "", titles(Played.read("half a line\nand another")));
        assertEquals("", titles(Played.read(null)));
    }

    @Test
    public void theSameThingMovesToTheFront() {
        List<Played.Entry> all = Played.with(new ArrayList<>(), entry("one", "a", "", "1.jpg", 1));
        all = Played.with(all, entry("two", "a", "", "2.jpg", 2));
        all = Played.with(all, entry("One", "A", "", "", 3));
        assertEquals("One two", titles(all));
        assertEquals("without a picture of its own it keeps the one it had", "1.jpg", all.get(0).picture);
        assertEquals("another one's by the same name is another thing", "one One two", titles(Played.with(all, entry("one", "b", "", "", 4))));
    }

    @Test
    public void aPlaylistIsOneCardWithItsLatestSong() {
        List<Played.Entry> all = Played.with(new ArrayList<>(), entry("first", "a", "list:1", "1.jpg", 1));
        all = Played.with(all, entry("other", "b", "list:2", "2.jpg", 2));
        all = Played.with(all, entry("second", "c", "list:1", "", 3));
        assertEquals("second other", titles(all));
        assertEquals("not another song's cover", "", all.get(0).picture);
    }

    @Test
    public void onlySoManyAreKept() {
        List<Played.Entry> all = new ArrayList<>();
        for (int i = 0; i < Played.MOST + 5; i++) all = Played.with(all, entry("t" + i, "", "", "", i));
        assertEquals(Played.MOST, all.size());
        assertEquals("t" + (Played.MOST + 4), all.get(0).title);
    }

    @Test
    public void howFarIsSaidOfLongThingsOnly() {
        long hour = 60 * 60_000L;
        assertEquals(500, Played.done(hour / 2, hour));
        assertEquals("a song", -1, Played.done(90_000, 180_000));
        assertEquals("hardly begun", -1, Played.done(30_000, hour));
        assertEquals("over", -1, Played.done(hour - 60_000, hour));
        assertEquals("the app does not say where it is", -1, Played.done(0, hour));
        assertEquals("nor how long it is", -1, Played.done(5_000, 0));
    }

    @Test
    public void aThingOpensByItsOwnAddressOrIsLookedFor() {
        assertEquals("spotify:track:1", Played.link("spotify:track:1", "spotify:track:2", true, "Song", "Band"));
        assertEquals("https://example.org/v/2", Played.link(null, "https://example.org/v/2", false, "Film", null));
        assertNull("a number is no address", Played.link(null, "81234", false, "Film", null));
        assertEquals("https://www.youtube.com/results?search_query=Caf%C3%A9%20%26%20more%20A%20channel",
                Played.link(null, null, true, "Caf\u00E9 & more", "A channel"));
        String looked = Played.link("", "7", true, "Alone", null);
        assertEquals("https://www.youtube.com/results?search_query=Alone", looked);
        assertTrue(Played.lookedFor(new HomeFeed.Item("app", "Alone", null, null, looked, -1, 0, 0, 1f)));
        assertFalse(Played.lookedFor(new HomeFeed.Item("app", "Song", null, null, "spotify:track:1", -1, 0, 0, 1f)));
    }

    @Test
    public void anAppThatKeepsCountItselfIsLeftToIt() {
        List<HomeFeed.Item> listed = Arrays.asList(item("Series", 300), item("Film", -1));
        assertSame(listed, Played.together(listed, Collections.singletonList(item("Played", -1)), 16));
        assertEquals("what was played comes first, and nothing twice", "Song Band Radio",
                names(Played.together(Arrays.asList(item("Radio", -1), item("song", -1)), Arrays.asList(item("Song", -1), item("Band", -1)), 16)));
        assertEquals("Song", names(Played.together(new ArrayList<>(), Collections.singletonList(item("Song", -1)), 16)));
        assertEquals("a b", names(Played.together(Arrays.asList(item("b", -1), item("c", -1)), Collections.singletonList(item("a", -1)), 2)));
    }
}
