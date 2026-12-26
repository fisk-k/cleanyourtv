package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.util.LruCache;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/**
 * What the Home feed add-on has to tell: the weather, and what other apps have put on the TV's list, with
 * its pictures. The add-on asks and downloads, and this launcher stays offline. It is asked only while something of it is on
 * screen, away from the main thread, and answers there.
 */
final class HomeFeed {
    static final String PACKAGE = "io.github.fiskk.homefeed";
    static final String CITY_ACTION = "com.gathin.tvhome.action.WEATHER_CITY", ACCESS_ACTION = "com.gathin.tvhome.action.READ_LISTINGS";
    private static final int KEPT_PICTURES = 5 << 20, KEPT_REMOVED = 40, MOST_OF_APP = 16;
    private static HomeFeed one;

    /** One thing an app has listed. */
    static final class Item {
        final String app, title, detail, picture, intent;
        /** How much of it has been seen, in thousandths; -1 when the app does not say. */
        final int done;
        /** Milliseconds still to be seen, and when it was last watched; 0 when the app does not say. */
        final long left, when;
        /** Its picture's width over its height, as the app says it is. */
        final float ratio;

        Item(String app, String title, String detail, String picture, String intent, int done, long left, long when, float ratio) {
            this.app = app;
            this.title = title;
            this.detail = detail;
            this.picture = picture;
            this.intent = intent;
            this.done = done;
            this.left = left;
            this.when = when;
            this.ratio = ratio;
        }

        String key() {
            return app + "\n" + title;
        }

        boolean same(Item other) {
            return key().equals(other.key()) && done == other.done && String.valueOf(detail).equals(String.valueOf(other.detail))
                    && String.valueOf(picture).equals(String.valueOf(other.picture)) && String.valueOf(intent).equals(String.valueOf(other.intent));
        }
    }

    /** A picture and the colour that stands out in it. */
    static final class Art {
        final Bitmap picture;
        final int colour;

        Art(Bitmap picture, int colour) {
            this.picture = picture;
            this.colour = colour;
        }
    }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor io;
    private final LruCache<String, Art> arts = new LruCache<String, Art>(KEPT_PICTURES) {
        @Override
        protected int sizeOf(String key, Art art) {
            return art.picture.getByteCount();
        }
    };

    private HomeFeed(Context ctx) {
        this.ctx = ctx;
        io = new ThreadPoolExecutor(3, 3, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), work -> new Thread(() -> {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            work.run();
        }, "home-feed"));
        io.allowCoreThreadTimeOut(true);
    }

    static synchronized HomeFeed of(Context ctx) {
        if (one == null) one = new HomeFeed(ctx.getApplicationContext());
        return one;
    }

    /** Whether the add-on is on this TV, made by whoever made this launcher: it says what is watched here, and opens it. */
    static boolean there(Context ctx) {
        return ctx.getPackageManager().checkSignatures(ctx.getPackageName(), PACKAGE) == PackageManager.SIGNATURE_MATCH;
    }

    private static Uri.Builder address(String what) {
        return new Uri.Builder().scheme("content").authority(PACKAGE).appendPath(what);
    }

    /** {@code then} gets null when the add-on does not answer. */
    private <T> void ask(Uri what, Function<Cursor, T> read, Consumer<T> then) {
        io.execute(() -> {
            T answer = query(ctx, what, read);
            main.post(() -> then.accept(answer));
        });
    }

    private static <T> T query(Context ctx, Uri what, Function<Cursor, T> read) {
        try (Cursor c = ctx.getContentResolver().query(what, null, null, null, null)) {
            return c == null ? null : read.apply(c);
        } catch (RuntimeException gone) {
            return null;   // taken off the TV, or closed half way
        }
    }

    // ---- the weather --------------------------------------------------------------------------------

    /** @param known only what the add-on remembers, at once; otherwise it may go and look, which takes a while */
    void weather(boolean known, Consumer<Weather> then) {
        ask(weatherAddress(known), HomeFeed::readWeather, then);
    }

    /** The same for another add-on's question, on the thread that asks. */
    static Weather weatherNow(Context ctx) {
        return there(ctx) ? query(ctx, weatherAddress(false), HomeFeed::readWeather) : null;
    }

    private static Uri weatherAddress(boolean known) {
        return address("weather").appendQueryParameter("known", String.valueOf(known)).build();
    }

    private static Weather readWeather(Cursor c) {
        return c.moveToFirst() ? new Weather(c.getInt(0), c.getInt(1), c.getInt(2) == 1, c.getInt(3), c.getLong(4)) : null;
    }

    /** Whether the add-on may read what apps list, and the city it tells the weather of or null. */
    static final class State {
        final boolean access;
        final String city;

        State(boolean access, String city) {
            this.access = access;
            this.city = city;
        }
    }

    void state(Consumer<State> then) {
        ask(address("state").build(), c -> c.moveToFirst() ? new State(c.getInt(0) == 1, c.getString(1)) : null, then);
    }

    // ---- what apps list -----------------------------------------------------------------------------

    /** What is half watched in any app, the latest first, without what was taken off the row. */
    void going(Consumer<List<Item>> then) {
        ask(address("going").build(), HomeFeed::readItems, items -> {
            if (items == null) {
                then.accept(null);
                return;
            }
            Set<String> removed = prefs(ctx).getStringSet("removed", new HashSet<>());
            items.removeIf(item -> removed.contains(mark(item)) || item.app.equals(ctx.getPackageName()));
            then.accept(latestFirst(items, app -> LastOpened.get(ctx, app)));
        });
    }

    /** What an app lists on the TV, after what was played in it here when it does not keep count of that itself (Played). */
    void of(String app, Consumer<List<Item>> then) {
        io.execute(() -> {
            List<Item> listed = there(ctx) ? query(ctx, address("app").appendPath(app).build(), HomeFeed::readItems) : null;
            List<Item> played = Played.of(ctx, app);
            boolean silent = listed == null && played.isEmpty();
            List<Item> all = Played.together(listed == null ? new ArrayList<>() : listed, played, MOST_OF_APP);
            Set<String> removed = prefs(ctx).getStringSet("removed", new HashSet<>());
            all.removeIf(item -> removed.contains(mark(item)));
            main.post(() -> then.accept(silent ? null : all));
        });
    }

    private static List<Item> readItems(Cursor c) {
        List<Item> out = new ArrayList<>();
        while (c.moveToNext()) {
            // app, title, detail, kind, done, left, ratio, picture, intent, at
            if (c.isNull(0) || c.isNull(1) || c.isNull(8)) continue;
            out.add(new Item(c.getString(0), c.getString(1), c.getString(2), c.getString(7), c.getString(8), c.getInt(4), c.getLong(5),
                    c.getLong(9), c.getFloat(6)));
        }
        return out;
    }

    /**
     * Some apps do not say when a thing was watched: it goes by when its app was last opened from here, and keeps its place
     * among that app's own.
     */
    static List<Item> latestFirst(List<Item> all, ToLongFunction<String> opened) {
        Map<Item, Long> when = new HashMap<>();
        for (int i = 0; i < all.size(); i++) {
            Item item = all.get(i);
            when.put(item, item.when > 0 ? item.when : Math.max(0, opened.applyAsLong(item.app) - i));
        }
        List<Item> out = new ArrayList<>(all);
        out.sort((a, b) -> Long.compare(when.get(b), when.get(a)));
        return out;
    }

    /** Takes it off the row until more of it has been watched. */
    void remove(Item item) {
        if (Played.remove(ctx, item)) return;
        List<String> removed = new ArrayList<>(prefs(ctx).getStringSet("removed", new HashSet<>()));
        while (removed.size() >= KEPT_REMOVED) removed.remove(0);
        removed.add(mark(item));
        prefs(ctx).edit().putStringSet("removed", new HashSet<>(removed)).apply();
    }

    private static String mark(Item item) {
        return item.key() + "\n" + item.done + "\n" + item.detail;
    }

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("home_feed", Context.MODE_PRIVATE);
    }

    /** What opens it in the app that listed it, and in no other; null when it cannot be opened. */
    static Intent intent(PackageManager pm, Item item) {
        Intent intent;
        try {
            intent = Intent.parseUri(item.intent, Intent.URI_INTENT_SCHEME);
        } catch (Exception unreadable) {
            return null;
        }
        ComponentName named = intent.getComponent();
        if (named != null && !named.getPackageName().equals(item.app)) return null;
        intent.setSelector(null);
        intent.setClipData(null);
        intent.setPackage(item.app);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);   // nothing else it asks for, such as reading this app's files
        return intent.resolveActivity(pm) == null ? null : intent;
    }

    // ---- pictures -----------------------------------------------------------------------------------

    /**
     * The item's picture, {@code high} pixels tall; {@code then} gets null when there is none. One seen before comes at once.
     *
     * @param wanted asked again when its turn comes, on another thread
     */
    void art(Item item, int high, BooleanSupplier wanted, Consumer<Art> then) {
        String key = item.picture + "@" + high;
        Art known = item.picture == null ? null : arts.get(key);
        if (known != null || item.picture == null) {
            then.accept(known);
            return;
        }
        io.execute(() -> {
            if (!wanted.getAsBoolean()) return;
            Art art = open(item.picture, high);
            main.post(() -> {
                if (art != null) arts.put(key, art);
                then.accept(art);
            });
        });
    }

    private Art open(String address, int high) {
        if (address.startsWith(Played.KEPT)) return art(Played.picture(ctx, address, high));
        Uri uri = address("picture").appendQueryParameter("of", address).appendQueryParameter("high", String.valueOf(high)).build();
        try (ParcelFileDescriptor file = ctx.getContentResolver().openFileDescriptor(uri, "r")) {
            return art(file == null ? null : BitmapFactory.decodeFileDescriptor(file.getFileDescriptor()));
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }

    private Art art(Bitmap picture) {
        if (picture == null) return null;
        picture.setDensity(Bitmap.DENSITY_NONE);   // drawn pixel for pixel
        return new Art(picture, AppAdapter.dominantColor(new BitmapDrawable(ctx.getResources(), picture), 12));
    }

    /** Another app needs the memory. */
    void release() {
        arts.evictAll();
    }
}
