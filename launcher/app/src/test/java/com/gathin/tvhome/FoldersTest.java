package com.gathin.tvhome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class FoldersTest {
    @Test
    public void foldersAreReadAsTheyWereWritten() {
        List<Folders.Folder> all = new ArrayList<>();
        Folders.Folder films = Folders.add(all, "Pelis, y más", "com.a");
        Folders.put(all, films, "com.b");
        Folders.add(all, "Tab\there", "com.c");
        List<Folders.Folder> read = Folders.read(Folders.write(all));
        assertEquals(2, read.size());
        assertEquals("Pelis, y más", read.get(0).name);
        assertEquals(Arrays.asList("com.a", "com.b"), read.get(0).apps);
        assertEquals("Tab here", read.get(1).name);
        assertEquals(2, read.get(1).id);
    }

    @Test
    public void whatIsNotAFolderIsPassedOver() {
        assertTrue(Folders.read("").isEmpty());
        assertTrue(Folders.read("x\tName\tcom.a\n1\tName\n\n2\tName\t\n").isEmpty());
        assertEquals(1, Folders.read("rubbish\n3\tName\tcom.a\n").size());
    }

    @Test
    public void anAppIsInOneFolderAtMostAndAnEmptyOneGoes() {
        List<Folders.Folder> all = new ArrayList<>();
        Folders.Folder one = Folders.add(all, "One", "com.a"), two = Folders.add(all, "Two", "com.b");
        Folders.put(all, two, "com.a");
        assertEquals(Collections.singletonList(two), all);
        assertEquals(Arrays.asList("com.b", "com.a"), two.apps);
        assertTrue(one.apps.isEmpty());
        assertEquals("a number still in use is not given again", 3, Folders.add(all, "Three", "com.c").id);
    }

    @Test
    public void aFolderTakesItsAppsPlaceAndGivesItBack() {
        List<String> home = Arrays.asList("a", "b", "c", "d");
        List<String> with = Folders.order(home, "b", "folder", Collections.emptyList());
        assertEquals(Arrays.asList("a", "folder", "c", "d"), with);
        assertEquals("the first one in its place, the others after everything", Arrays.asList("a", "b", "c", "d", "e"),
                Folders.order(with, "folder", "b", Collections.singletonList("e")));
        assertEquals("an app that was never moved", Arrays.asList("a", "folder"), Folders.order(Collections.singletonList("a"), "x", "folder", Collections.emptyList()));
    }

    @Test
    public void aPictureIsCutToATilesShapeFromItsMiddle() {
        assertArrayEquals(new int[] {0, 0, 360, 202}, AppPictures.middle(360, 202));
        int[] tall = AppPictures.middle(720, 1280), wide = AppPictures.middle(2000, 202);
        assertEquals(720, tall[2]);
        assertEquals(404, tall[3] - tall[1]);
        assertEquals(438, tall[1]);
        assertArrayEquals(new int[] {820, 0, 1180, 202}, wide);
    }
}
