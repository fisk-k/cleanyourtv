package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the Home feed add-on brings to Home: the weather under the clock (home_weather), over the dock what the app with focus
 * has to offer (app_content), and under it a row of what is half watched in any of them (continue_watching). What was last
 * played in an app is over the dock too, and the launcher knows that by itself (Played).
 */
final class HomeContent implements Shelf.Host {
    /** What it needs of Home. Places are Home's own, in pixels. */
    interface Home {
        /** Puts the highlight over a card of this size whose middle is there. */
        void highlight(float x, float y, int width, int height, float radius, int colour, boolean underDock);
        void toButtons();
        /** Back to the app of the dock that focus came from; to the one nearest to {@code x}; and to the row under it, likewise. */
        void toApp();
        void toDock(float x);
        void toRows(float x);
        void open(Intent intent, HomeFeed.Item item, View card);
        void menu(HomeFeed.Item item, View card, Runnable remove);
        /** The row under the dock has come or gone: {@link HomeContent#room} is another. */
        void roomChanged();
        int colourOf(String app);
    }

    /** How long focus stays on an app before its things come in: passing by brings nothing. */
    private static final int REST_MS = 280;
    private static final long FRESH_MS = 2 * 60_000, WEATHER_MS = 26 * 60_000;
    private static final String ROOM_KEY = "going";

    /** What an app listed when it was last asked, and on which return to Home that was. */
    private static final class Listed {
        final List<HomeFeed.Item> items;
        final long at;
        final int visit;

        Listed(List<HomeFeed.Item> items, long at, int visit) {
            this.items = items;
            this.at = at;
            this.visit = visit;
        }
    }

    private final Activity activity;
    private final Home home;
    private final HomeFeed feed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable bring = this::bring, askGoing = this::askGoing, askWeather = this::askWeather;
    private final float dp;
    private final WeatherLine weatherLine;
    private final Shelf over, under;
    private final Map<String, Listed> lists = new HashMap<>();
    /** The pictures on the cards over the dock. */
    private final Map<HomeFeed.Item, HomeFeed.Art> overArts = new HashMap<>();
    private final Map<String, Bitmap> badges = new HashMap<>();
    private List<HomeFeed.Item> going = Collections.emptyList();
    /** Those of them whose picture is on their card. */
    private final Set<HomeFeed.Item> drawn = new HashSet<>();
    private Weather weather;
    private boolean here, quiet, expected, yields, online;
    private int visit;
    private long weatherAt;
    /** Raised each time other things are to be shown over the dock: pictures still on their way for the last ones are not wanted. */
    private volatile int asked;
    private String app;
    private float nameEnd, middle;
    private int tileWide, tileHigh, itemHigh, tilesLeft, pitch, columns;

    /**
     * @param index      where in {@code root} the rows go: over the tiles, under the highlight
     * @param underClock where the weather goes; null without it
     */
    HomeContent(Activity activity, FrameLayout root, int index, Extras extras, String clockFormat, boolean moves, ViewGroup underClock, Home home) {
        this.activity = activity;
        this.home = home;
        feed = HomeFeed.of(activity);
        dp = activity.getResources().getDisplayMetrics().density;
        weatherLine = underClock == null ? null : new WeatherLine(activity, underClock, clockFormat, moves);
        over = extras.appContent ? new Shelf(activity, this, true, moves) : null;
        under = extras.continueWatching ? new Shelf(activity, this, false, moves) : null;
        FrameLayout.LayoutParams wide = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (under != null) root.addView(under, index, new FrameLayout.LayoutParams(wide));
        if (over != null) {
            over.setVisibility(View.INVISIBLE);
            root.addView(over, index, new FrameLayout.LayoutParams(wide));
        }
        if (under != null) under.setVisibility(View.INVISIBLE);
        expected = under != null && HomeFeed.prefs(activity).getBoolean(ROOM_KEY, false);
    }

    /** How much further down the rows under the dock are, for the one that goes between them: as tall as one of them. */
    int room() {
        return under != null && (expected || !going.isEmpty()) ? itemHigh : 0;
    }

    /** The grid's measures: a tile's, an item's height, where the first tile begins and how far it is to the next. */
    void fit(int tileWide, int tileHigh, int itemHigh, int tilesLeft, int pitch, int columns) {
        boolean changed = this.itemHigh != itemHigh;
        this.tileWide = tileWide;
        this.tileHigh = tileHigh;
        this.itemHigh = itemHigh;
        this.tilesLeft = tilesLeft;
        this.pitch = pitch;
        this.columns = columns;
        if (under != null) {
            under.fit(tilesLeft, width(), Math.round(8 * dp), tileHigh, radius());
            height(under, itemHigh);
        }
        if (changed && room() > 0) home.roomChanged();
    }

    /** tile_corners has changed. */
    void round() {
        if (under != null) under.fit(tilesLeft, width(), Math.round(8 * dp), tileHigh, radius());
        if (over != null) over.round(radius());
    }

    private int width() {
        return (columns - 1) * pitch + tileWide;
    }

    private float radius() {
        return AppAdapter.cornerRadius(tileWide, dp);
    }

    private static void height(View view, int high) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp.height == high) return;
        lp.height = high;
        view.setLayoutParams(lp);
    }

    // ---- Home comes and goes ------------------------------------------------------------------------

    void resume() {
        here = true;
        visit++;
        if (weatherLine != null) {
            feed.weather(true, this::tellWeather);
            askWeather();
        }
        if (under != null) {
            main.postDelayed(askGoing, 350);   // Home's own entrance first
            main.postDelayed(askGoing, 9_000);   // an app one comes back from takes a while to write down where it was left
        }
        if (over == null) return;
        if (app != null) main.postDelayed(bring, REST_MS);
        Played.watch(app -> main.post(() -> played(app)));   // the app one comes back from may still be saying how far it got
    }

    void pause() {
        here = false;
        Played.watch(null);
        main.removeCallbacksAndMessages(null);
    }

    void minute() {
        if (weatherLine == null) return;
        if (SystemClock.elapsedRealtime() - weatherAt > WEATHER_MS) askWeather();
        else if (weather != null) weatherLine.show(weather);   // the rain it spoke of may have begun
    }

    /**
     * Whether the TV reaches the internet now, whenever that may have changed. As the TV is turned on Home is there before the
     * Wi-Fi is: what was asked for too early is asked for again.
     */
    void internet(boolean reached) {
        boolean back = reached && !online;
        online = reached;
        if (!back || !here) return;
        if (weatherLine != null) {
            main.removeCallbacks(askWeather);
            main.postDelayed(askWeather, 2_000);   // it is reached a moment before addresses can be looked up
        }
        if (over != null && app != null && over.getVisibility() != View.VISIBLE) {
            main.removeCallbacks(bring);
            main.postDelayed(bring, 2_000);
        }
    }

    /** The remote's Home button: whatever had focus here gives it back. */
    void homePressed() {
        yields = true;
    }

    /** Whether the way back from an app ends on the card it was opened from. */
    boolean keepsFocus() {
        boolean keeps = !yields && (over != null && over.hasFocus() || under != null && under.hasFocus());
        yields = false;
        return keeps;
    }

    /** Another app needs the memory while Home is away. */
    void release() {
        feed.release();
    }

    private void askWeather() {
        weatherAt = SystemClock.elapsedRealtime();
        feed.weather(false, this::tellWeather);
    }

    private void tellWeather(Weather now) {
        weather = now;
        if (!activity.isDestroyed()) weatherLine.show(now);
    }

    // ---- under the dock -----------------------------------------------------------------------------

    private void askGoing() {
        if (tileHigh == 0) {   // the grid has no measures yet
            main.postDelayed(askGoing, 200);
            return;
        }
        feed.going(items -> {
            if (activity.isDestroyed()) return;
            if (items != null) {
                showGoing(items);
            } else if (expected) {
                expected = false;
                home.roomChanged();
            }
        });
    }

    private void showGoing(List<HomeFeed.Item> items) {
        if (same(going, items) && !expected) {
            fetchArt();   // what did not come the last time may come now
            return;
        }
        int before = room();
        if (going.isEmpty() && !items.isEmpty()) {
            under.setAlpha(0f);
            under.setVisibility(View.VISIBLE);
            Fluid.of(under, 420, Fluid.ARRIVE).alpha(quiet ? 0.25f : 1f).start();
        }
        going = items;
        expected = false;
        HomeFeed.prefs(activity).edit().putBoolean(ROOM_KEY, !items.isEmpty()).apply();
        boolean focus = under.hasFocus();
        if (focus && items.isEmpty()) home.toDock(tilesLeft);
        under.show(items, item -> null, this::badge);
        if (items.isEmpty()) under.setVisibility(View.INVISIBLE);
        drawn.clear();
        fetchArt();
        if (room() != before) home.roomChanged();
    }

    private void fetchArt() {
        for (HomeFeed.Item item : going) {
            if (!drawn.contains(item)) feed.art(item, tileHigh, () -> true, art -> {
                if (art != null && drawn.add(item)) under.art(item, art);
            });
        }
    }

    static boolean same(List<HomeFeed.Item> one, List<HomeFeed.Item> other) {
        if (one.size() != other.size()) return false;
        for (int i = 0; i < one.size(); i++) if (!one.get(i).same(other.get(i))) return false;
        return true;
    }

    /** Keeps the row in its place between the dock and the rest, whose own place on Home is {@code y}. */
    void ride(float y) {
        if (under != null) under.ride(y);
    }

    /** From the dock down, or from the rows up, into the row between them. */
    boolean enterGoing(float x) {
        return under != null && !quiet && !going.isEmpty() && under.enter(x);
    }

    private Bitmap badge(String app) {
        if (badges.containsKey(app)) return badges.get(app);
        Bitmap small = null;
        try {
            Drawable icon = activity.getPackageManager().getApplicationIcon(app);
            int size = Math.round(20 * dp);
            small = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            icon.setBounds(0, 0, size, size);
            icon.draw(new Canvas(small));
        } catch (PackageManager.NameNotFoundException gone) {
            // Its things go with it, the next time they are asked for.
        }
        badges.put(app, small);
        return small;
    }

    // ---- over the dock ------------------------------------------------------------------------------

    /**
     * Focus is on an app of the dock.
     *
     * @param nameEnd where its name over the dock ends, and {@code middle} the middle of that name and its lines
     */
    void onDock(String app, float nameEnd, float middle) {
        if (over == null || quiet) return;
        boolean there = app.equals(this.app) && over.getVisibility() == View.VISIBLE && over.getAlpha() == 1f;
        this.nameEnd = nameEnd;
        this.middle = middle;
        if (there) return;
        this.app = app;
        asked++;
        over.vanish(false);
        main.removeCallbacks(bring);
        if (here) main.postDelayed(bring, REST_MS);
    }

    /** Focus has gone down from the dock: its title and this leave together. */
    void onRows() {
        if (over == null || app == null) return;
        app = null;
        asked++;
        main.removeCallbacks(bring);
        over.vanish(true);
    }

    private void bring() {
        String of = app;
        if (of == null || quiet || tileHigh == 0) return;
        Listed known = lists.get(of);
        boolean fresh = known != null && known.visit == visit && SystemClock.elapsedRealtime() - known.at < FRESH_MS;
        if (known != null && (over.getVisibility() != View.VISIBLE || over.getAlpha() < 1f)) present(known.items);
        if (fresh) return;
        feed.of(of, items -> {
            if (items == null || activity.isDestroyed()) return;
            lists.put(of, new Listed(items, SystemClock.elapsedRealtime(), visit));
            if (of.equals(app) && !quiet && (known == null || !same(known.items, items))) present(items);
        });
    }

    /** Something of {@code of} has been written down: its row is out of date. */
    private void played(String of) {
        Listed known = lists.get(of);
        if (known != null) lists.put(of, new Listed(known.items, 0, -1));
        if (!here || !of.equals(app) || over.hasFocus()) return;
        main.removeCallbacks(bring);
        main.postDelayed(bring, REST_MS);
    }

    /** Shows them once the pictures that are seen at first are here; the rest join as they come. */
    private void present(List<HomeFeed.Item> items) {
        int turn = ++asked;
        float right = tilesLeft + width(), from = Math.max(tilesLeft + columns / 2 * pitch, nameEnd + 34 * dp);
        if (items.isEmpty() || right - from < tileHigh || over.hasFocus()) {
            if (items.isEmpty()) over.vanish(false);
            return;
        }
        int high = tileHigh, top = Math.round(12 * dp);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) over.getLayoutParams();
        lp.topMargin = Math.round(middle - high / 2f - 8 * dp) - top;
        lp.height = top + high + Math.round(44 * dp);
        over.setLayoutParams(lp);
        over.fit(Math.round(from), Math.round(right - from), top, high, radius());

        int count = items.size();
        HomeFeed.Art[] arts = new HomeFeed.Art[count];
        boolean[] told = new boolean[count];
        int[] shown = {0};
        for (int i = 0; i < count; i++) {
            int at = i;
            feed.art(items.get(i), high, () -> asked == turn, art -> {
                if (asked != turn || activity.isDestroyed()) return;
                arts[at] = art;
                told[at] = true;
                int known = 0;
                float wide = 0f;
                while (known < count && told[known]) {
                    if (arts[known] != null) wide += high * arts[known].picture.getWidth() / (float) arts[known].picture.getHeight() + 14 * dp;
                    known++;
                }
                if (known < count && (shown[0] > 0 || wide < right - from + 60 * dp)) return;
                List<HomeFeed.Item> next = new ArrayList<>();
                Map<HomeFeed.Item, HomeFeed.Art> pictures = new HashMap<>();
                for (int k = shown[0]; k < known; k++) {
                    if (arts[k] == null) continue;   // over the dock a thing without a picture says nothing
                    next.add(items.get(k));
                    pictures.put(items.get(k), arts[k]);
                }
                if (shown[0] == 0) overArts.clear();
                overArts.putAll(pictures);
                if (shown[0] == 0) {
                    over.show(next, pictures::get, null);
                    if (!next.isEmpty()) over.arrive();
                } else {
                    over.add(next, pictures::get, null);
                }
                shown[0] = known;
            });
        }
    }

    /** From the dock up. */
    boolean enterOver(float x) {
        return over != null && !quiet && over.getAlpha() > 0.5f && over.enter(x);
    }

    // ---- both ---------------------------------------------------------------------------------------

    /** While apps are moved there is nothing of this to pass through. */
    void quiet(boolean on) {
        quiet = on;
        if (on) onRows();
        if (under != null) Fluid.of(under, 200, Fluid.ARRIVE).alpha(on ? 0.25f : 1f).start();
    }

    @Override
    public void onCardFocused(Shelf shelf, ArtCard card, float x, float y) {
        home.highlight(x, y, card.widthFor(tileHigh), tileHigh, radius(), card.colour(home.colourOf(card.item.app)), shelf == under);
    }

    @Override
    public void onCardLeft(Shelf shelf, boolean up, float x) {
        if (shelf == over) {
            if (up) home.toButtons();
            else home.toApp();
        } else if (up) {
            home.toDock(x);
        } else {
            home.toRows(x);
        }
    }

    @Override
    public void onCardOpened(Shelf shelf, ArtCard card) {
        Intent intent = HomeFeed.intent(activity.getPackageManager(), card.item);
        if (intent == null) Toast.makeText(activity, activity.getString(R.string.cant_open, card.item.title), Toast.LENGTH_SHORT).show();
        else home.open(intent, card.item, card);
    }

    @Override
    public boolean onCardHeld(Shelf shelf, ArtCard card) {
        home.menu(card.item, card, () -> {
            feed.remove(card.item);
            List<HomeFeed.Item> left = shelf == over ? over.items() : new ArrayList<>(going);
            left.remove(card.item);
            if (shelf == over) showLeft(card.item, left);
            else showGoing(left);
        });
        return true;
    }

    /** The row over the dock without {@code gone}, for whoever is on it. */
    private void showLeft(HomeFeed.Item gone, List<HomeFeed.Item> left) {
        Listed known = lists.get(gone.app);
        if (known != null) {
            List<HomeFeed.Item> rest = new ArrayList<>(known.items);
            rest.remove(gone);
            lists.put(gone.app, new Listed(rest, known.at, known.visit));
        }
        if (left.isEmpty()) {
            home.toApp();
            over.vanish(false);
        } else {
            over.show(left, overArts::get, null);
        }
    }

    /** "Title · 18 min left · S2 E5 · The name of the episode": what does not fit is the end of it. */
    @Override
    public CharSequence caption(HomeFeed.Item item) {
        SpannableStringBuilder text = new SpannableStringBuilder(item.title);
        text.setSpan(new ForegroundColorSpan(0xFFFFFFFF), 0, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int minutes = minutes(item.left);
        if (minutes >= 60) text.append("  \u00B7  ").append(activity.getString(R.string.content_left_hours, minutes / 60, minutes % 60));
        else if (minutes > 0) text.append("  \u00B7  ").append(activity.getString(R.string.content_left_minutes, minutes));
        if (item.detail != null) text.append("  \u00B7  ").append(item.detail);
        return text;
    }

    static int minutes(long left) {
        return left <= 0 ? 0 : (int) Math.max(1, Math.round(left / 60_000.0));
    }
}
