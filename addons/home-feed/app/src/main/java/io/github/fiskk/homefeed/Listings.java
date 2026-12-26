package io.github.fiskk.homefeed;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What apps publish on the TV: Android's Watch Next, and each app's own rows ("preview channels"). It is read whole and
 * sorted out here, because the provider lets nobody but the system ask for a part of it (docs/watch-next.md).
 */
final class Listings {
    private static final String TV = "content://android.media.tv/";
    private static final String[] WATCH_NEXT = {"package_name", "title", "episode_title", "season_display_number", "episode_display_number",
            "short_description", "poster_art_uri", "thumbnail_uri", "poster_art_aspect_ratio", "intent_uri", "last_playback_position_millis",
            "duration_millis", "watch_next_type", "last_engagement_time_utc_millis"};
    private static final String[] PROGRAM = {"package_name", "title", "episode_title", "season_display_number", "episode_display_number",
            "short_description", "poster_art_uri", "thumbnail_uri", "poster_art_aspect_ratio", "intent_uri", "last_playback_position_millis",
            "duration_millis", "channel_id"};
    private static final int MOST_GOING = 14, MOST_OF_APP = 16;
    /** Rows are never cleared away by some apps: what nobody has touched in this long is not being watched. */
    private static final long STALE_MS = 90L * 24 * 60 * 60 * 1000;
    /** An app's own row of what is half watched has no mark but its name. */
    private static final String[] GOING_NAMES = {"continue watching", "keep watching", "continuar viendo", "seguir viendo", "continuar assistindo",
            "reprendre", "continuer", "weiterschauen", "weiter ansehen", "continua a guardare", "verder kijken"};

    private Listings() {
    }

    /** What is half watched in every app, the latest first; what has no date keeps its app's order at the end. */
    static List<Listing> going(ContentResolver tv, long now) {
        List<Listing> dated = new ArrayList<>(), loose = new ArrayList<>();
        for (Listing one : watchNext(tv)) if (stillGoing(one, now)) (one.when > 0 ? dated : loose).add(one);
        dated.sort((a, b) -> Long.compare(b.when, a.when));
        Map<Long, String> channels = channels(tv, null);
        for (Map.Entry<Long, List<Listing>> channel : programs(tv, channels.keySet()).entrySet()) {
            if (!saysGoing(channels.get(channel.getKey()))) continue;
            for (Listing one : channel.getValue()) if (stillGoing(one, now)) loose.add(one);
        }
        dated.addAll(loose);
        return once(dated, MOST_GOING);
    }

    /** What one app publishes: first what is half watched in it, then its rows in its own order. */
    static List<Listing> of(ContentResolver tv, String app, long now) {
        List<Listing> all = new ArrayList<>();
        for (Listing one : watchNext(tv)) if (app.equals(one.app) && stillGoing(one, now)) all.add(one);
        all.sort((a, b) -> Long.compare(b.when, a.when));
        Map<Long, String> channels = channels(tv, app);
        Map<Long, List<Listing>> rows = programs(tv, channels.keySet());
        for (boolean going : new boolean[] {true, false}) {
            for (Map.Entry<Long, String> channel : channels.entrySet()) {
                List<Listing> row = rows.get(channel.getKey());
                if (row != null && saysGoing(channel.getValue()) == going) all.addAll(row);
            }
        }
        return once(all, MOST_OF_APP);
    }

    /**
     * Tells an app that lists nothing to put its first row on the TV's list. The TV's own home screen does that for each app it
     * installs; where another launcher has taken its place nobody does, and such an app stays silent for good. Once for each
     * version of the app: it answers when it wants to, and some never do.
     */
    static void invite(Context context, String app) {
        SharedPreferences told = context.getSharedPreferences("invited", Context.MODE_PRIVATE);
        Intent begin = new Intent("android.media.tv.action.INITIALIZE_PROGRAMS").setPackage(app).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
        try {
            PackageManager pm = context.getPackageManager();
            long version = pm.getPackageInfo(app, 0).lastUpdateTime;
            if (told.getLong(app, 0) == version || pm.queryBroadcastReceivers(begin, 0).isEmpty()) return;
            told.edit().putLong(app, version).apply();
            context.sendBroadcast(begin);
        } catch (PackageManager.NameNotFoundException | RuntimeException gone) {
            // Taken off the TV, or a system that keeps this for itself: it lists nothing, as before.
        }
    }

    // ---- what is worth showing ----------------------------------------------------------------------

    static boolean saysGoing(String channel) {
        if (channel == null) return false;
        String name = channel.toLowerCase(Locale.ROOT);
        for (String one : GOING_NAMES) if (name.contains(one)) return true;
        return false;
    }

    /** Neither over, nor something the app only suggests, nor forgotten long ago. */
    static boolean stillGoing(Listing one, long now) {
        if (one.kind == Listing.OTHER || one.when > 0 && now - one.when > STALE_MS) return false;
        return one.kind == Listing.NEXT || one.done < 950;
    }

    /** The first of each: an app lists the same series in several rows, and one episode after another. */
    static List<Listing> once(List<Listing> all, int most) {
        List<Listing> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Listing one : all) {
            if (out.size() == most) break;
            if (one.intent == null || one.title == null) continue;
            if (seen.add(one.app + "\n" + one.title.toLowerCase(Locale.ROOT))) out.add(one);
        }
        return out;
    }

    /** "S2 E5 · The name of the episode", from whatever part of that there is; the description when there is none. */
    static String detail(String season, String episode, String name, String about) {
        StringBuilder out = new StringBuilder();
        if (filled(season) && filled(episode)) out.append('S').append(season.trim()).append(" E").append(episode.trim());
        else if (filled(episode)) out.append('E').append(episode.trim());
        if (filled(name)) out.append(out.length() > 0 ? " \u00B7 " : "").append(name.trim());
        if (out.length() == 0 && filled(about)) out.append(about.trim().replaceAll("\\s+", " "));
        return out.length() == 0 ? null : out.toString();
    }

    private static boolean filled(String text) {
        return text != null && !text.trim().isEmpty();
    }

    static int done(long position, long duration) {
        return duration <= 0 || position < 0 ? -1 : (int) Math.min(1000, position * 1000 / duration);
    }

    /** TvContract's ASPECT_RATIO_ constants, as width over height. */
    static float ratio(String said) {
        switch (said == null ? "" : said.trim()) {
            case "1": return 3f / 2f;
            case "2": return 4f / 3f;
            case "3": return 1f;
            case "4": return 2f / 3f;
            case "5": return 1f / 1.441f;
            default: return 16f / 9f;
        }
    }

    // ---- reading ------------------------------------------------------------------------------------

    private static List<Listing> watchNext(ContentResolver tv) {
        List<Listing> out = new ArrayList<>();
        try (Cursor c = tv.query(Uri.parse(TV + "watch_next_program"), WATCH_NEXT, null, null, null)) {
            while (c != null && c.moveToNext()) {
                int type = c.isNull(12) ? 0 : c.getInt(12);
                out.add(listing(c, type == 0 ? Listing.GOING : type == 1 ? Listing.NEXT : Listing.OTHER, c.getLong(13)));
            }
        } catch (RuntimeException unavailable) {
            // No permission yet, or a TV whose table lacks a column: nothing to show from here.
        }
        return out;
    }

    /** The rows of {@code app}, or of every app for null, in the order they were made: id and name. */
    private static Map<Long, String> channels(ContentResolver tv, String app) {
        Map<Long, String> out = new java.util.LinkedHashMap<>();
        try (Cursor c = tv.query(Uri.parse(TV + "channel"), new String[] {"_id", "package_name", "display_name", "type"}, null, null, null)) {
            while (c != null && c.moveToNext()) {
                if ("TYPE_PREVIEW".equals(c.getString(3)) && (app == null || app.equals(c.getString(1)))) out.put(c.getLong(0), c.getString(2));
            }
        } catch (RuntimeException unavailable) {
            // As above.
        }
        return out;
    }

    private static Map<Long, List<Listing>> programs(ContentResolver tv, Set<Long> channels) {
        Map<Long, List<Listing>> out = new HashMap<>();
        if (channels.isEmpty()) return out;
        try (Cursor c = tv.query(Uri.parse(TV + "preview_program"), PROGRAM, null, null, null)) {
            while (c != null && c.moveToNext()) {
                long channel = c.getLong(12);
                if (channels.contains(channel)) out.computeIfAbsent(channel, id -> new ArrayList<>()).add(listing(c, Listing.GOING, 0));
            }
        } catch (RuntimeException unavailable) {
            // As above.
        }
        return out;
    }

    private static Listing listing(Cursor c, int kind, long when) {
        long position = c.isNull(10) ? -1 : c.getLong(10), duration = c.getLong(11);
        String picture = c.getString(6);
        return new Listing(c.getString(0), c.getString(1), detail(c.getString(3), c.getString(4), c.getString(2), c.getString(5)),
                filled(picture) ? picture : c.getString(7), c.getString(9), kind, position <= 0 ? -1 : done(position, duration),
                position > 0 && duration > position ? duration - position : 0, ratio(c.getString(8)), when);
    }
}
