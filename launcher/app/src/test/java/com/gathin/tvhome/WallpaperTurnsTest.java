package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.Test;

/** Plain JVM tests for the turns of a rotating collection. */
public class WallpaperTurnsTest {
    private static final String SHUFFLE = WallpaperRotation.ORDER_SHUFFLE, IN_ORDER = WallpaperRotation.ORDER_SEQUENTIAL;

    private static List<File> files(int count) {
        List<File> out = new ArrayList<>();
        for (int i = 0; i < count; i++) out.add(new File("/walls", String.format("p%02d.jpg", i)));
        return out;
    }

    private static Set<String> names(List<File> files) {
        Set<String> out = new HashSet<>();
        for (File file : files) out.add(file.getName());
        return out;
    }

    /** What is shown over {@code turns} turns, from {@code shown} on. */
    private static List<String> show(List<File> files, String shown, String order, List<Set<String>> suited, int turns) {
        Random random = new Random(7);
        Set<String> seen = WallpaperTurns.after(new HashSet<>(), files, shown);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < turns; i++) {
            shown = WallpaperTurns.next(files, seen, shown, order, suited, random).getName();
            seen = WallpaperTurns.after(seen, files, shown);
            out.add(shown);
        }
        return out;
    }

    @Test
    public void shuffledEveryPictureComesBeforeAnyComesBack() {
        List<File> files = files(45);
        List<String> shown = show(files, "p10.jpg", SHUFFLE, Collections.emptyList(), 44 + 45);
        Set<String> first = new HashSet<>(shown.subList(0, 44));
        first.add("p10.jpg");
        assertEquals("the first round", names(files), first);
        // The last picture of a round opens the next one's count, so that one has 44 more.
        Set<String> second = new HashSet<>(shown.subList(43, 43 + 45));
        assertEquals("the second round", names(files), second);
        for (int i = 1; i < shown.size(); i++) assertNotEquals("the same one twice running", shown.get(i - 1), shown.get(i));
    }

    @Test
    public void inOrderItGoesOnFromThePictureOnScreen() {
        assertEquals(Arrays.asList("p03.jpg", "p04.jpg", "p00.jpg", "p01.jpg", "p02.jpg", "p03.jpg"),
                show(files(5), "p02.jpg", IN_ORDER, Collections.emptyList(), 6));
    }

    @Test
    public void theOnesThatSuitTheHourGoFirstAndTheRestFollow() {
        Map<String, Set<String>> groups = new HashMap<>();
        groups.put(WallpaperMood.MORNING, new HashSet<>(Arrays.asList("p00.jpg", "p01.jpg", "p02.jpg")));
        groups.put(WallpaperMood.EVENING, new HashSet<>(Arrays.asList("p03.jpg", "p04.jpg", "p05.jpg")));
        groups.put(WallpaperMood.NIGHT, new HashSet<>(Arrays.asList("p06.jpg", "p07.jpg", "p08.jpg")));
        List<File> files = files(9);
        // A light one was chosen by hand at night: it stays until its turn is over, then the dark ones come.
        List<String> night = show(files, "p01.jpg", SHUFFLE, WallpaperTurns.suited(groups, WallpaperMood.NIGHT), 8);
        assertEquals(groups.get(WallpaperMood.NIGHT), new HashSet<>(night.subList(0, 3)));
        assertEquals(groups.get(WallpaperMood.EVENING), new HashSet<>(night.subList(3, 6)));
        assertEquals(new HashSet<>(Arrays.asList("p00.jpg", "p02.jpg")), new HashSet<>(night.subList(6, 8)));
        List<String> morning = show(files, "p08.jpg", SHUFFLE, WallpaperTurns.suited(groups, WallpaperMood.MORNING), 3);
        assertEquals(groups.get(WallpaperMood.MORNING), new HashSet<>(morning));
    }

    @Test
    public void aPictureAddedMeanwhileGetsItsTurn() {
        List<File> files = files(4);
        Set<String> seen = new HashSet<>(Arrays.asList("p00.jpg", "p01.jpg", "p02.jpg", "gone.jpg"));
        assertEquals("p03.jpg", WallpaperTurns.next(files, seen, "p02.jpg", SHUFFLE, Collections.emptyList(), new Random(1)).getName());
        // With the last one seen the round is over, and names of deleted pictures do not keep it open.
        assertEquals(new HashSet<>(Arrays.asList("p03.jpg", "gone.jpg")), WallpaperTurns.after(seen, files, "p03.jpg"));
    }

    @Test
    public void nothingToGoToWithOnePictureOrNone() {
        assertNull(WallpaperTurns.next(files(1), new HashSet<>(), "p00.jpg", SHUFFLE, Collections.emptyList(), new Random(1)));
        assertNull(WallpaperTurns.next(files(0), new HashSet<>(), "", IN_ORDER, Collections.emptyList(), new Random(1)));
        assertEquals("p00.jpg", WallpaperTurns.next(files(1), new HashSet<>(), "", IN_ORDER, Collections.emptyList(), new Random(1)).getName());
        assertTrue(WallpaperTurns.suited(Collections.emptyMap(), WallpaperMood.NIGHT).isEmpty());
    }
}
