package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;

public class WallpaperShelfTest {
    private File dir;

    @Before
    public void aThemeWithThreePictures() throws IOException {
        dir = Files.createTempDirectory("shelf").toFile();
        File theme = new File(dir, "wallpapers");
        assertTrue(theme.mkdir());
        for (String name : new String[]{"01-dusk.jpg", "02-dawn.png", "neon.webp"}) {
            Files.write(new File(theme, name).toPath(), new byte[]{1, 2, 3});
        }
        Files.write(new File(theme, "captions.txt").toPath(), "01-dusk.jpg\tDusk over the bay\n".getBytes(StandardCharsets.UTF_8));
        Files.write(new File(dir, "wallpaper.jpg").toPath(), new byte[]{1});
        Files.write(new File(dir, "config.json").toPath(), new byte[]{'{', '}'});
    }

    private static InputStream jpeg(int bytes) {
        byte[] picture = new byte[bytes];
        picture[0] = (byte) 0xFF;
        picture[1] = (byte) 0xD8;
        picture[2] = (byte) 0xFF;
        return new ByteArrayInputStream(picture);
    }

    private static List<String> names(List<File> files) {
        List<String> names = new ArrayList<>();
        for (File file : files) names.add(file.getName());
        return names;
    }

    @Test
    public void addedPicturesComeAfterTheThemesAndInAFolderAThemePushLeavesAlone() throws IOException {
        File added = WallpaperShelf.add(dir, jpeg(400), "Playa de noche");
        assertEquals("my-wallpapers", added.getParentFile().getName());
        assertEquals(400, added.length());
        assertEquals(Arrays.asList("01-dusk.jpg", "02-dawn.png", "neon.webp", "Playa de noche.jpg"),
                names(WallpaperShelf.pictures(dir)));
        assertFalse(new File(dir, "my-wallpapers/part.tmp").exists());
        assertTrue(WallpaperShelf.pictures(null).isEmpty());
    }

    @Test
    public void anAddedPictureIsCalledWhatItsFileIs() throws IOException {
        WallpaperShelf.add(dir, jpeg(20), "Playa de noche");
        Map<String, String> names = WallpaperShelf.names(dir);
        assertEquals("Dusk over the bay", names.get("01-dusk.jpg"));
        assertEquals("Playa de noche", names.get("Playa de noche.jpg"));
        assertFalse(names.containsKey("neon.webp"));
        assertTrue(WallpaperShelf.names(null).isEmpty());
    }

    @Test
    public void theTypeComesFromThePictureNotFromItsName() throws IOException {
        byte[] png = Arrays.copyOf(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}, 40);
        byte[] webp = Arrays.copyOf("RIFF1234WEBPVP8 ".getBytes(StandardCharsets.US_ASCII), 40);
        assertEquals("a.jpg.png", WallpaperShelf.add(dir, new ByteArrayInputStream(png), "a.jpg").getName());
        assertEquals("b.webp", WallpaperShelf.add(dir, new ByteArrayInputStream(webp), "b").getName());
    }

    @Test
    public void whatIsNoPictureOrIsTooBigLeavesNothingBehind() {
        InputStream page = new ByteArrayInputStream("<!doctype html><title>x</title>".getBytes(StandardCharsets.UTF_8));
        assertThrows(IOException.class, () -> WallpaperShelf.add(dir, page, "page"));
        assertThrows(IOException.class, () -> WallpaperShelf.add(dir, new ByteArrayInputStream(new byte[3]), "short"));
        assertThrows(IOException.class, () -> WallpaperShelf.add(dir, jpeg(10 * 1024 * 1024 + 1), "big"));
        assertEquals(3, WallpaperShelf.pictures(dir).size());
        assertEquals(0, new File(dir, "my-wallpapers").list().length);
    }

    @Test
    public void aHundredPicturesAreTheMost() throws IOException {
        for (int i = 0; i < 97; i++) WallpaperShelf.add(dir, jpeg(20), "p");
        assertEquals(100, WallpaperShelf.pictures(dir).size());
        assertThrows(IOException.class, () -> WallpaperShelf.add(dir, jpeg(20), "one more"));
        // A bigger theme pushed later must not hide the pictures added on the TV.
        Files.write(new File(dir, "wallpapers/zz.jpg").toPath(), new byte[]{1});
        List<String> all = names(WallpaperShelf.pictures(dir));
        assertEquals(100, all.size());
        assertTrue(all.contains("p 97.jpg"));
        assertFalse(all.contains("zz.jpg"));
    }

    @Test
    public void namesAreCleanedAndNeverTakenTwice() {
        List<File> there = Arrays.asList(new File("Neón.jpg"), new File("neón 2.png"));
        assertEquals("Neón 3", WallpaperShelf.freeName("Neón", there));
        assertEquals("a b c", WallpaperShelf.freeName("a/b\\c", there));
        assertEquals("etc passwd", WallpaperShelf.freeName("../../etc/passwd", there));
        assertEquals("Picture", WallpaperShelf.freeName(" ..?\n ", there));
        assertEquals("wallpaper 2", WallpaperShelf.freeName("wallpaper", Collections.emptyList()));
        assertEquals("\u6D77\u8FBA", WallpaperShelf.freeName("\u6D77\u8FBA", there));
        assertEquals(60, WallpaperShelf.freeName(String.join("", Collections.nCopies(90, "x")), there).length());
    }

    @Test
    public void theNearestThatStaysTakesTheirPlace() {
        List<File> pictures = Arrays.asList(new File("0"), new File("1"), new File("2"), new File("3"), new File("4"));
        assertEquals("2", WallpaperShelf.nearest(pictures, 2, Collections.emptySet()).getName());
        assertEquals("4", WallpaperShelf.nearest(pictures, 2, new HashSet<>(pictures.subList(1, 4))).getName());
        assertEquals("not round to the first", "2", WallpaperShelf.nearest(pictures, 4, new HashSet<>(pictures.subList(3, 5))).getName());
        assertNull(WallpaperShelf.nearest(pictures, 2, new HashSet<>(pictures)));
    }

    @Test
    public void onlyPicturesAreDeleted() throws IOException {
        File added = WallpaperShelf.add(dir, jpeg(20), "mine");
        assertTrue(WallpaperShelf.remove(dir, added));
        assertTrue(WallpaperShelf.remove(dir, new File(dir, "wallpapers/neon.webp")));
        assertTrue(WallpaperShelf.remove(dir, new File(dir, "wallpaper.jpg")));
        assertFalse(WallpaperShelf.remove(dir, new File(dir, "config.json")));
        assertFalse(WallpaperShelf.remove(dir, new File(dir, "wallpapers")));
        assertFalse(WallpaperShelf.remove(dir, new File(dir, "wallpapers/neon.webp")));
        assertEquals(Arrays.asList("01-dusk.jpg", "02-dawn.png"), names(WallpaperShelf.pictures(dir)));
        assertTrue(new File(dir, "config.json").isFile());
    }
}
