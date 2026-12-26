package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * wallpaper_by_light: the groups of wallpaper_moods made by themselves, from how light each picture is, so that the light
 * ones come in the morning and the dark ones at night. Pictures added on the TV find their place too. Each picture is
 * measured once and its number kept.
 */
final class WallpaperLight {
    private static final String PREFS = "wallpaper_light";

    private WallpaperLight() {
    }

    /** The collection in thirds, from the lightest to the darkest; no groups when it is too small to divide. */
    static Map<String, Set<String>> thirds(Map<String, Integer> light) {
        if (light.size() < WallpaperMood.ALL.length) return Collections.emptyMap();
        List<String> names = new ArrayList<>(light.keySet());
        Collections.sort(names, (a, b) -> {
            int lighter = Integer.compare(light.get(b), light.get(a));
            return lighter != 0 ? lighter : a.compareTo(b);
        });
        Map<String, Set<String>> groups = new HashMap<>();
        for (int i = 0; i < names.size(); i++) {
            String mood = WallpaperMood.ALL[i * WallpaperMood.ALL.length / names.size()];
            groups.computeIfAbsent(mood, m -> new HashSet<>()).add(names.get(i));
        }
        return groups;
    }

    /** The groups for these pictures; none until all of them have been measured. */
    static Map<String, Set<String>> groups(Context context, List<File> pictures) {
        SharedPreferences known = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Map<String, Integer> light = new LinkedHashMap<>();
        for (File picture : pictures) {
            int value = known.getInt(key(picture), -1);
            if (value < 0) return Collections.emptyMap();
            light.put(picture.getName(), value);
        }
        return thirds(light);
    }

    /** Measures the pictures that have no number yet and forgets those that are gone. Takes its time: not for the main thread. */
    static void measure(Context context, List<File> pictures) {
        SharedPreferences known = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = known.edit().clear();
        for (File picture : pictures) {
            int value = known.getInt(key(picture), -1);
            editor.putInt(key(picture), value >= 0 ? value : light(picture));
        }
        editor.apply();
    }

    private static String key(File picture) {
        return picture.getName() + ":" + picture.length();
    }

    /** A picture's mean lightness, 0 to 255; a middling one when it cannot be read. */
    private static int light(File picture) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(picture.getPath(), options);
        options.inJustDecodeBounds = false;
        options.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, options.outWidth / 48)));
        Bitmap small = options.outWidth <= 0 ? null : BitmapFactory.decodeFile(picture.getPath(), options);
        if (small == null) return 128;
        int[] pixels = new int[small.getWidth() * small.getHeight()];
        small.getPixels(pixels, 0, small.getWidth(), 0, 0, small.getWidth(), small.getHeight());
        small.recycle();
        return mean(pixels);
    }

    static int mean(int[] pixels) {
        long sum = 0;
        for (int p : pixels) sum += 299 * (p >> 16 & 0xFF) + 587 * (p >> 8 & 0xFF) + 114 * (p & 0xFF);
        return pixels.length == 0 ? 0 : (int) (sum / 1000 / pixels.length);
    }
}
