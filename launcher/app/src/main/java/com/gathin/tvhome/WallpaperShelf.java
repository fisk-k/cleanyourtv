package com.gathin.tvhome;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Every picture this TV can put on Home: the theme's wallpapers/ and, after them, the ones added from Launcher
 * settings. Those have a folder of their own, my-wallpapers/, because pushing a theme empties wallpapers/ first.
 */
final class WallpaperShelf {
    static final String MINE = "my-wallpapers";
    static final int MOST = 100;
    private static final int MOST_BYTES = 10 * 1024 * 1024;
    private static final int MOST_LETTERS = 60;

    private WallpaperShelf() { }

    /** The theme's pictures, then the added ones. When there is no room for all of them the theme's give way. */
    static List<File> pictures(File dir) {
        if (dir == null) return new ArrayList<>();
        List<File> all = WallpaperRotation.images(new File(dir, ThemeFiles.WALLPAPERS));
        List<File> mine = WallpaperRotation.images(new File(dir, MINE));
        while (all.size() + mine.size() > MOST) all.remove(all.size() - 1);
        all.addAll(mine);
        return all;
    }

    /** What captions.txt calls the theme's pictures; an added one is called what its file is. */
    static Map<String, String> names(File dir) {
        Map<String, String> names = new HashMap<>();
        if (dir == null) return names;
        names.putAll(WallpaperCaptions.read(new File(dir, ThemeFiles.WALLPAPERS)));
        for (File picture : WallpaperRotation.images(new File(dir, MINE))) {
            names.put(picture.getName(), WallpaperCaptions.title(picture.getName(), Collections.emptyMap()));
        }
        return names;
    }

    /**
     * Keeps a copy of a picture under {@code name}, with a number after it when another has that name.
     *
     * @throws IOException when it is no JPEG, PNG or WebP, is over 10 MB, or there is no room for one more
     */
    static File add(File dir, InputStream from, String name) throws IOException {
        List<File> there = pictures(dir);
        if (there.size() >= MOST) throw new IOException("There are " + MOST + " pictures already");
        File folder = new File(dir, MINE);
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("No folder for added pictures");
        File part = new File(folder, "part.tmp");
        try {
            String type = copy(from, part);
            File picture = new File(folder, freeName(name, there) + type);
            if (!part.renameTo(picture)) throw new IOException("Could not keep " + picture.getName());
            return picture;
        } finally {
            part.delete();
        }
    }

    /** Deletes one of this TV's pictures, and nothing that is not one. */
    static boolean remove(File dir, File picture) {
        File folder = picture.getParentFile();
        boolean ours = new File(dir, ThemeFiles.WALLPAPERS).equals(folder) || new File(dir, MINE).equals(folder)
                || new File(dir, Config.WALLPAPER_NAME).equals(picture);
        return ours && picture.isFile() && picture.delete();
    }

    /** The picture nearest to {@code from} that is not {@code going}, first those after it; null when all of them go. */
    static File nearest(List<File> pictures, int from, Set<File> going) {
        for (int i = from; i < pictures.size(); i++) if (!going.contains(pictures.get(i))) return pictures.get(i);
        for (int i = from - 1; i >= 0; i--) if (!going.contains(pictures.get(i))) return pictures.get(i);
        return null;
    }

    /** {@code wanted} as a file name without its extension: letters, digits and light punctuation, and not taken. */
    static String freeName(String wanted, List<File> there) {
        StringBuilder clean = new StringBuilder();
        int letters = 0;
        for (int i = 0; i < wanted.length() && letters < MOST_LETTERS; letters++) {
            int c = wanted.codePointAt(i);
            i += Character.charCount(c);
            int kind = Character.getType(c);
            boolean keep = Character.isLetterOrDigit(c) || kind == Character.NON_SPACING_MARK
                    || kind == Character.COMBINING_SPACING_MARK || "'(),.-_!".indexOf(c) >= 0;
            clean.appendCodePoint(keep ? c : ' ');
        }
        String base = clean.toString().replaceAll(" +", " ").replaceAll("^[ .]+|[ .]+$", "");
        if (base.isEmpty()) base = "Picture";
        Set<String> taken = new HashSet<>();
        taken.add(plain(Config.WALLPAPER_NAME));
        for (File picture : there) taken.add(plain(picture.getName()));
        String name = base;
        for (int n = 2; taken.contains(name.toLowerCase(Locale.ROOT)); n++) name = base + " " + n;
        return name;
    }

    private static String plain(String file) {
        return WallpaperCaptions.title(file, Collections.emptyMap()).toLowerCase(Locale.ROOT);
    }

    /** Copies the picture and tells its extension from its first bytes, whatever its sender called it. */
    private static String copy(InputStream from, File to) throws IOException {
        byte[] head = new byte[12];
        for (int got = 0; got < head.length; ) {
            int n = from.read(head, got, head.length - got);
            if (n < 0) throw new IOException("Not a picture");
            got += n;
        }
        String type = type(head);
        if (type == null) throw new IOException("Not a JPEG, PNG or WebP picture");
        try (OutputStream out = new FileOutputStream(to)) {
            out.write(head);
            byte[] block = new byte[16 * 1024];
            int total = head.length;
            for (int n; (n = from.read(block)) > 0; ) {
                total += n;
                if (total > MOST_BYTES) throw new IOException("Over 10 MB");
                out.write(block, 0, n);
            }
        }
        return type;
    }

    private static String type(byte[] head) {
        if (head[0] == (byte) 0xFF && head[1] == (byte) 0xD8 && head[2] == (byte) 0xFF) return ".jpg";
        if (head[0] == (byte) 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G') return ".png";
        boolean riff = head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F';
        return riff && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P' ? ".webp" : null;
    }
}
