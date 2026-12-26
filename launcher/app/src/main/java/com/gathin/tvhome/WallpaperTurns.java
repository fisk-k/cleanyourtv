package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Whose turn it is in a rotating collection. Every picture is shown once before any comes back, on Home and on the clock
 * together. With wallpaper_by_light the ones that suit the time of day go first and the others after them.
 */
final class WallpaperTurns {
    private static final String SEEN = "seen";

    private WallpaperTurns() {
    }

    private static SharedPreferences memory(Context context) {
        return context.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE);
    }

    /** The pictures this round has shown. */
    static Set<String> seen(Context context) {
        return new HashSet<>(memory(context).getStringSet(SEEN, Collections.emptySet()));
    }

    /** {@code shown} has had its turn among {@code files}. */
    static void mark(Context context, Collection<File> files, String shown) {
        memory(context).edit().putStringSet(SEEN, after(seen(context), files, shown)).apply();
    }

    /** What has been seen once {@code shown} has: that one alone when it was the last of the round. */
    static Set<String> after(Set<String> seen, Collection<File> files, String shown) {
        Set<String> now = new HashSet<>(seen);
        now.add(shown);
        for (File file : files) if (!now.contains(file.getName())) return now;
        for (File file : files) now.remove(file.getName());
        now.add(shown);
        return now;
    }

    /**
     * The picture after {@code shown}, null when there is no other.
     *
     * @param suited groups of names, the best suited to this moment first; empty when they all are
     */
    static File next(List<File> files, Set<String> seen, String shown, String order, List<Set<String>> suited, Random random) {
        List<File> left = new ArrayList<>(), others = new ArrayList<>();
        for (File file : files) {
            if (file.getName().equals(shown)) continue;
            others.add(file);
            if (!seen.contains(file.getName())) left.add(file);
        }
        if (left.isEmpty()) left = others;
        for (Set<String> group : suited) {
            List<File> fitting = new ArrayList<>();
            for (File file : left) if (group.contains(file.getName())) fitting.add(file);
            if (fitting.isEmpty()) continue;
            left = fitting;
            break;
        }
        if (left.isEmpty()) return null;
        if (!WallpaperRotation.ORDER_SEQUENTIAL.equals(order)) return left.get(random.nextInt(left.size()));
        // In order, from the one on screen on, and round to the first.
        int from = -1;
        for (int i = 0; i < files.size(); i++) if (files.get(i).getName().equals(shown)) from = i;
        for (int step = 1; step <= files.size(); step++) {
            File file = files.get((from + step) % files.size());
            if (left.contains(file)) return file;
        }
        return left.get(0);
    }

    /** wallpaper_by_light's groups, from the one that suits {@code mood} to the one that suits it least. */
    static List<Set<String>> suited(Map<String, Set<String>> groups, String mood) {
        if (groups.isEmpty()) return Collections.emptyList();
        List<String> moods = WallpaperMood.NIGHT.equals(mood) ? Arrays.asList(WallpaperMood.NIGHT, WallpaperMood.EVENING, WallpaperMood.MORNING)
                : WallpaperMood.MORNING.equals(mood) ? Arrays.asList(WallpaperMood.MORNING, WallpaperMood.EVENING, WallpaperMood.NIGHT)
                : Arrays.asList(WallpaperMood.EVENING, WallpaperMood.MORNING, WallpaperMood.NIGHT);
        List<Set<String>> out = new ArrayList<>();
        for (String of : moods) if (groups.containsKey(of)) out.add(groups.get(of));
        return out;
    }
}
