package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * app_content, for apps that put nothing half watched on the TV's list: what was last played in each of them on this TV, as
 * the app itself told Android while it played (title, who by, cover, how far). The notification listener hears that, the way
 * now_playing does, and it is written down here. It stays on the TV, and goes when app_content is switched off.
 */
final class Played {
    /** Where a picture kept here is, among the addresses of {@link HomeFeed.Item#picture}. */
    static final String KEPT = "played:";
    static final int MOST = 10;
    /** What played for less than this was only passed by. */
    static final long COUNTS_MS = 20_000;
    /** Anything shorter is a song: how much of it was heard says nothing. */
    static final long LONG_MS = 8 * 60_000;
    private static final int HIGH = 220;
    private static final String SEARCH = "https://www.youtube.com/results?search_query=";

    /** One thing that was played. */
    static final class Entry {
        final String title, by, link, group, picture;
        /** As in {@link HomeFeed.Item}. */
        final int done;
        final long left, when;
        final float ratio;

        /**
         * @param link  what opens it in its app
         * @param group what it was played as a part of, a playlist for one: only its latest is kept; empty without
         */
        Entry(String title, String by, String link, String group, String picture, int done, long left, long when, float ratio) {
            this.title = plain(title);
            this.by = plain(by);
            this.link = plain(link);
            this.group = plain(group);
            this.picture = plain(picture);
            this.done = done;
            this.left = left;
            this.when = when;
            this.ratio = ratio;
        }

        private static String plain(String text) {
            return text == null ? "" : text.replaceAll("[\\t\\n\\r]+", " ").trim();
        }

        String line() {
            return String.join("\t", title, by, link, group, picture, String.valueOf(done), String.valueOf(left), String.valueOf(when), String.valueOf(ratio));
        }

        static Entry of(String line) {
            String[] part = line.split("\t", -1);
            if (part.length != 9 || part[0].isEmpty()) return null;
            try {
                return new Entry(part[0], part[1], part[2], part[3], part[4], Integer.parseInt(part[5]), Long.parseLong(part[6]),
                        Long.parseLong(part[7]), Float.parseFloat(part[8]));
            } catch (NumberFormatException damaged) {
                return null;
            }
        }

        boolean sameThing(Entry other) {
            return title.equalsIgnoreCase(other.title) && by.equalsIgnoreCase(other.by) || !group.isEmpty() && group.equals(other.group);
        }

        /** The same one with the picture it had before, for the times its app says nothing of a cover. */
        private Entry pictured(Entry before) {
            return new Entry(title, by, link, group, before.picture, done, left, when, before.ratio);
        }
    }

    /** Whether it opens on a search that this launcher made up, for want of an address. */
    static boolean lookedFor(HomeFeed.Item item) {
        return item.intent.startsWith(SEARCH);
    }

    // ---- what is written down -----------------------------------------------------------------------

    static List<Entry> read(String lines) {
        List<Entry> out = new ArrayList<>();
        for (String line : lines == null ? new String[0] : lines.split("\n")) {
            Entry one = Entry.of(line);
            if (one != null) out.add(one);
        }
        return out;
    }

    static String write(List<Entry> all) {
        StringBuilder out = new StringBuilder();
        for (Entry one : all) out.append(one.line()).append('\n');
        return out.toString();
    }

    /** {@code now} in front, in the place of the same thing before, and no more of them than are shown. */
    static List<Entry> with(List<Entry> before, Entry now) {
        List<Entry> out = new ArrayList<>();
        for (Entry one : before) {
            if (!one.sameThing(now)) out.add(one);
            else if (now.picture.isEmpty() && one.title.equalsIgnoreCase(now.title)) now = now.pictured(one);
        }
        out.add(0, now);
        return out.size() > MOST ? new ArrayList<>(out.subList(0, MOST)) : out;
    }

    /** How far, in thousandths, and only for what is long enough and neither just begun nor over; -1 otherwise. */
    static int done(long position, long duration) {
        if (duration < LONG_MS || position <= 0) return -1;
        int done = (int) Math.min(1000, position * 1000 / duration);
        return done < 20 || done > 950 ? -1 : done;
    }

    /**
     * What opens a thing again, out of what its app said of it.
     *
     * @param searches whether the app answers to YouTube's addresses: with only a title to go by, it is looked for there
     * @return null when nothing but the app itself can be opened
     */
    static String link(String uri, String id, boolean searches, String title, String by) {
        for (String one : new String[] {uri, id}) if (one != null && one.matches("[A-Za-z][A-Za-z0-9+.-]+:\\S+")) return one;
        return searches ? SEARCH + encoded(by == null ? title : title + " " + by) : null;
    }

    /** As an address takes it; android.net.Uri does the same, but not in a test off the TV. */
    static String encoded(String text) {
        StringBuilder out = new StringBuilder();
        for (byte one : text.getBytes(StandardCharsets.UTF_8)) {
            boolean plain = one >= 'a' && one <= 'z' || one >= 'A' && one <= 'Z' || one >= '0' && one <= '9' || "-_.~".indexOf(one) >= 0;
            if (plain) out.append((char) one);
            else out.append(String.format(Locale.ROOT, "%%%02X", one & 0xFF));
        }
        return out.toString();
    }

    /** What an app lists and what was played in it. One that says how far one got keeps count by itself, and better. */
    static List<HomeFeed.Item> together(List<HomeFeed.Item> listed, List<HomeFeed.Item> played, int most) {
        for (HomeFeed.Item one : listed) if (one.done > 0) return listed;
        List<HomeFeed.Item> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (List<HomeFeed.Item> some : java.util.Arrays.asList(played, listed)) {
            for (HomeFeed.Item one : some) if (out.size() < most && seen.add(one.title.trim().toLowerCase(Locale.ROOT))) out.add(one);
        }
        return out;
    }

    // ---- for the row over the dock ------------------------------------------------------------------

    static List<HomeFeed.Item> of(Context ctx, String app) {
        List<HomeFeed.Item> out = new ArrayList<>();
        for (Entry one : read(kept(ctx).getString(app, null))) {
            out.add(new HomeFeed.Item(app, one.title, one.by.isEmpty() ? null : one.by, one.picture.isEmpty() ? null : KEPT + one.picture,
                    one.link, one.done, one.left, one.when, one.ratio));
        }
        return out;
    }

    /** Takes it off for good; false when it is not one of these. */
    static boolean remove(Context ctx, HomeFeed.Item item) {
        synchronized (Played.class) {
            List<Entry> all = read(kept(ctx).getString(item.app, null));
            if (!all.removeIf(one -> one.title.equals(item.title) && one.link.equals(item.intent))) return false;
            keep(ctx, item.app, all);
            return true;
        }
    }

    /** One of its pictures, {@code high} pixels tall; null when it is gone. */
    static Bitmap picture(Context ctx, String address, int high) {
        Bitmap whole = BitmapFactory.decodeFile(new File(folder(ctx), address.substring(KEPT.length())).getPath());
        return whole == null ? null : tall(whole, high);
    }

    private static Bitmap tall(Bitmap picture, int high) {
        if (picture.getHeight() <= high) return picture;
        return Bitmap.createScaledBitmap(picture, Math.max(1, Math.round(picture.getWidth() * high / (float) picture.getHeight())), high, true);
    }

    private static SharedPreferences kept(Context ctx) {
        return ctx.getSharedPreferences("played", Context.MODE_PRIVATE);
    }

    private static File folder(Context ctx) {
        return new File(ctx.getFilesDir(), "played");
    }

    /** Writes an app's list, and drops the pictures that nothing on any list shows any more. */
    private static void keep(Context ctx, String app, List<Entry> all) {
        SharedPreferences kept = kept(ctx);
        if (all.isEmpty()) kept.edit().remove(app).apply();
        else kept.edit().putString(app, write(all)).apply();
        Set<String> used = new HashSet<>();
        for (Object lines : kept.getAll().values()) for (Entry one : read(String.valueOf(lines))) used.add(one.picture);
        File[] files = folder(ctx).listFiles();
        for (File file : files == null ? new File[0] : files) if (!used.contains(file.getName())) file.delete();
    }

    private static void save(Context ctx, String app, Entry entry, Bitmap art) {
        synchronized (Played.class) {
            if (!Config.current(ctx).extras.appContent) return;   // switched off meanwhile
            if (art != null) {
                File file = new File(folder(ctx), Integer.toHexString((app + "\n" + entry.title + "\n" + entry.by).hashCode()) + "-" + entry.when + ".jpg");
                file.getParentFile().mkdirs();
                Bitmap small = tall(art, HIGH);
                try (FileOutputStream out = new FileOutputStream(file)) {
                    small.compress(Bitmap.CompressFormat.JPEG, 88, out);
                    entry = new Entry(entry.title, entry.by, entry.link, entry.group, file.getName(), entry.done, entry.left, entry.when,
                            small.getWidth() / (float) small.getHeight());
                } catch (IOException full) {
                    file.delete();   // without its picture, then
                }
            }
            keep(ctx, app, with(read(kept(ctx).getString(app, null)), entry));
        }
        Consumer<String> told = watcher;
        if (told != null) told.accept(app);
    }

    // ---- listening ----------------------------------------------------------------------------------

    /** Told the app's package, away from the main thread, when something of it was written down: Home, while it is in front. */
    private static volatile Consumer<String> watcher;
    private static volatile Played running;
    private static ThreadPoolExecutor io;

    private final Context ctx;
    private final MediaSessionManager manager;
    private final ComponentName access;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Watch> watches = new ArrayList<>();
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = this::follow;

    private Played(Context ctx) {
        this.ctx = ctx;
        manager = ctx.getSystemService(MediaSessionManager.class);
        access = new ComponentName(ctx, GuardRevival.class);
    }

    static void watch(Consumer<String> onChange) {
        watcher = onChange;
    }

    /** Listens, or stops and forgets, as app_content says now. On the main thread, once the user has unlocked the TV. */
    static void prepare(Context context) {
        Context app = context.getApplicationContext();
        boolean on = Config.current(app).extras.appContent && NowPlaying.allowed(app);
        if (on && running == null) {
            Played now = new Played(app);
            if (now.start()) running = now;
        } else if (!on) {
            rest();
            synchronized (Played.class) {
                if (!kept(app).getAll().isEmpty()) kept(app).edit().clear().apply();
                File[] files = folder(app).listFiles();
                for (File file : files == null ? new File[0] : files) file.delete();
            }
        }
    }

    /** Whether an app has something of its own on, by name. A YouTube client's front page plays things too, and does not name them. */
    static boolean busy(String app) {
        Played now = running;
        if (now != null) for (Watch one : now.watches) if (one.title != null && one.app.equals(app)) return true;
        return false;
    }

    /** The listener has gone, or its access has. */
    static void rest() {
        Played was = running;
        running = null;
        if (was != null) was.stop();
    }

    private boolean start() {
        if (manager == null) return false;
        try {
            manager.addOnActiveSessionsChangedListener(sessions, access, main);
            follow(manager.getActiveSessions(access));
            return true;
        } catch (SecurityException noAccess) {
            return false;
        }
    }

    private void stop() {
        manager.removeOnActiveSessionsChangedListener(sessions);
        for (Watch one : new ArrayList<>(watches)) one.end();
    }

    private void follow(List<MediaController> active) {
        List<MediaController> now = active == null ? new ArrayList<>() : active;
        for (Watch one : new ArrayList<>(watches)) {
            boolean still = false;
            for (MediaController controller : now) still |= controller.getSessionToken().equals(one.controller.getSessionToken());
            if (!still) one.end();
        }
        for (MediaController controller : now) {
            boolean known = false;
            for (Watch one : watches) known |= controller.getSessionToken().equals(one.controller.getSessionToken());
            if (!known && opens(controller.getPackageName())) watches.add(new Watch(controller));
        }
    }

    /** Only what has a tile of its own: neither this launcher, nor a phone that plays over Bluetooth, nor Chromecast. */
    private boolean opens(String app) {
        return !app.equals(ctx.getPackageName()) && launch(app) != null;
    }

    private Intent launch(String app) {
        PackageManager pm = ctx.getPackageManager();
        Intent tile = pm.getLeanbackLaunchIntentForPackage(app);
        return tile != null ? tile : pm.getLaunchIntentForPackage(app);
    }

    private static synchronized void later(Runnable work) {
        if (io == null) {
            io = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), job -> new Thread(() -> {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                job.run();
            }, "played"));
            io.allowCoreThreadTimeOut(true);
        }
        io.execute(work);
    }

    /** One app's session: tells what is being played from what is only passed by. */
    private final class Watch extends MediaController.Callback {
        final MediaController controller;
        private final String app;
        private final Runnable enough = this::writeDown;
        private MediaMetadata about;
        private PlaybackState state;
        /** The last word on how far it is that was not a goodbye. */
        private PlaybackState place;
        private String title;
        /** When it began to play, 0 while it does not, and for how long it had played before that. */
        private long from, heard;
        private boolean written, pictured;

        Watch(MediaController controller) {
            this.controller = controller;
            app = controller.getPackageName();
            controller.registerCallback(this, main);
            state = controller.getPlaybackState();
            onMetadataChanged(controller.getMetadata());
        }

        @Override
        public void onMetadataChanged(MediaMetadata now) {
            String next = now == null || advert(now) ? null : words(now);
            if (!Objects.equals(next, title)) {
                pause();
                title = next;
                heard = 0;
                written = pictured = false;
                place = null;
            }
            about = now;
            look();
            if (written && !pictured && NowPlaying.cover(about) != null) writeDown();   // it often comes after the title
        }

        @Override
        public void onPlaybackStateChanged(PlaybackState now) {
            state = now;
            look();
        }

        @Override
        public void onSessionDestroyed() {
            end();
        }

        /** The support libraries' key, which the system's own list of them does not have. */
        @SuppressLint("WrongConstant")
        private boolean advert(MediaMetadata now) {
            return now.getLong("android.media.metadata.ADVERTISEMENT") != 0;
        }

        /** The playlist or the album a song is played from, which only Spotify says, under a key of its own. */
        @SuppressLint("WrongConstant")
        private String context(MediaMetadata now) {
            return now.getString("com.spotify.music.extra.CONTEXT_URI");
        }

        private String words(MediaMetadata now) {
            String title = NowPlaying.title(now);
            return title == null ? null : title + "\n" + NowPlaying.by(now);
        }

        private void look() {
            boolean plays = title != null && state != null && state.getState() == PlaybackState.STATE_PLAYING;
            if (plays || state != null && state.getState() == PlaybackState.STATE_PAUSED && state.getPosition() > 0) place = state;
            if (!plays) pause();
            if (!plays || from != 0) return;
            from = SystemClock.elapsedRealtime();
            if (!written) main.postDelayed(enough, Math.max(0, COUNTS_MS - heard));
        }

        private void pause() {
            if (from == 0) return;
            heard += SystemClock.elapsedRealtime() - from;
            if (written) writeDown();   // how far it got
            from = 0;
            main.removeCallbacks(enough);
        }

        void end() {
            pause();
            controller.unregisterCallback(this);
            watches.remove(this);
        }

        private void writeDown() {
            if (about == null || title == null) return;
            String name = NowPlaying.title(about), by = NowPlaying.by(about);
            long duration = about.getLong(MediaMetadata.METADATA_KEY_DURATION), position = position();
            int done = done(position, duration);
            Bitmap cover = pictured ? null : NowPlaying.cover(about);
            Entry entry = new Entry(name, by, opener(name, by), context(about), null, done,
                    done < 0 ? 0 : duration - position, System.currentTimeMillis(), 1f);
            written = true;
            pictured |= cover != null;
            later(() -> save(ctx, app, entry, cover));
        }

        private long position() {
            if (place == null) return 0;
            if (place.getState() != PlaybackState.STATE_PLAYING || from == 0) return place.getPosition();
            long told = place.getLastPositionUpdateTime();   // 0 from an app that does not say when
            return place.getPosition() + (long) ((SystemClock.elapsedRealtime() - (told > 0 ? told : from)) * place.getPlaybackSpeed());
        }

        private String opener(String name, String by) {
            String link = link(about.getString(MediaMetadata.METADATA_KEY_MEDIA_URI), about.getString(MediaMetadata.METADATA_KEY_MEDIA_ID),
                    answers(SEARCH + "x"), name, by);
            return link != null && answers(link) ? link : launch(app).toUri(Intent.URI_INTENT_SCHEME);
        }

        private boolean answers(String link) {
            return new Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(app).resolveActivity(ctx.getPackageManager()) != null;
        }
    }
}
