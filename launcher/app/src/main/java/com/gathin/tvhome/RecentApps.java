package com.gathin.tvhome;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.dynamicanimation.animation.DynamicAnimation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * recent_apps: the apps opened last, in a row over Home, when the Home button is pressed twice. They come from the launcher's
 * own notes of what it has opened (LastOpened), so there is no access to ask for. OK goes back into an app where it was left.
 */
final class RecentApps {
    static final int MOST = 8;
    /** How many are seen at once; the row scrolls to the others. */
    private static final int SEEN = 5;
    private static final long TWICE_MS = 500;
    private static final int TILE_W = 148, TILE_H = 83, GAP = 14;

    private RecentApps() {
    }

    /** Whether Home pressed at {@code now} makes two with the press before it. */
    static boolean twice(long before, long now) {
        return before > 0 && now >= before && now - before <= TWICE_MS;
    }

    /** The apps opened last, the latest first, leaving out those that are not {@code there} any more. */
    static List<String> latest(Map<String, ?> opened, Predicate<String> there, int most) {
        List<String> apps = new ArrayList<>();
        for (Map.Entry<String, ?> one : opened.entrySet()) if (one.getValue() instanceof Long) apps.add(one.getKey());
        apps.sort((a, b) -> Long.compare((Long) opened.get(b), (Long) opened.get(a)));
        List<String> out = new ArrayList<>();
        for (String app : apps) if (out.size() < most && there.test(app)) out.add(app);
        return out;
    }

    /** The one to start on: from inside an app the one before it, as that is where one wants to go; from Home the last. */
    static int first(boolean fromApp, int count) {
        return fromApp && count > 1 ? 1 : 0;
    }

    private static ResolveInfo screen(PackageManager pm, String pkg) {
        for (String category : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            // The first of them: asked for "the" one, Android answers with its own chooser for an app that has several.
            List<ResolveInfo> found = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(pkg), 0);
            if (!found.isEmpty() && found.get(0).activityInfo != null) return found.get(0);
        }
        return null;
    }

    static boolean opens(PackageManager pm, String pkg) {
        return screen(pm, pkg) != null;
    }

    /** How wide {@link #panel} is for this many apps, in dp. */
    static int width(int count) {
        return Math.max(360, Math.min(SEEN, count) * (TILE_W + GAP) + 2 * 20);
    }

    /**
     * The panel's contents.
     *
     * @param called  what is over the row: this, or a folder's name
     * @param picture the banner of an app that is already loaded, or null
     * @param close   takes the panel away once an app opens
     */
    static View panel(Activity home, CharSequence called, List<String> apps, int first, Function<String, Drawable> picture, Runnable close) {
        float dp = home.getResources().getDisplayMetrics().density;
        PackageManager pm = home.getPackageManager();
        LinearLayout panel = new LinearLayout(home);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(Math.round(20 * dp), Math.round(18 * dp), Math.round(20 * dp), Math.round(18 * dp));
        panel.setClipChildren(false);
        TextView title = text(home, 18, Color.WHITE, R.string.font_medium);
        title.setText(called);
        title.setPadding(Math.round(7 * dp), 0, 0, 0);
        panel.addView(title);

        LinearLayout row = new LinearLayout(home);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int high = Math.round(14 * dp);
        row.setPadding(0, high, 0, high);   // room for the tile that grows
        HorizontalScrollView scroll = new HorizontalScrollView(home);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFocusable(false);
        scroll.setClipToPadding(false);
        scroll.addView(row);
        panel.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView name = text(home, 17, Color.WHITE, R.string.font_medium), when = text(home, 13, 0xFFB5CCE0, R.string.font_regular);
        LinearLayout foot = new LinearLayout(home);
        foot.setBaselineAligned(true);
        foot.setPadding(Math.round(7 * dp), 0, 0, 0);
        foot.addView(name);
        LinearLayout.LayoutParams after = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        after.setMarginStart(Math.round(12 * dp));
        foot.addView(when, after);
        panel.addView(foot);

        for (int i = 0; i < apps.size(); i++) {
            String pkg = apps.get(i);
            ResolveInfo screen = screen(pm, pkg);
            if (screen == null) continue;
            String label = AppNames.of(home, pkg, Cards.cleanLabel(String.valueOf(screen.loadLabel(pm)), pkg));
            View tile = tile(home, screen, picture.apply(pkg), dp);
            tile.setContentDescription(label);
            long opened = LastOpened.get(home, pkg);
            tile.setOnFocusChangeListener((v, focused) -> {
                float size = focused ? 1.09f : 1f;
                Fluid.spring(v, R.id.spring_scale_x, DynamicAnimation.SCALE_X, 420f, 0.7f).animateToFinalPosition(size);
                Fluid.spring(v, R.id.spring_scale_y, DynamicAnimation.SCALE_Y, 420f, 0.7f).animateToFinalPosition(size);
                v.setTranslationZ(focused ? 6 * dp : 0f);
                ring((FrameLayout) v, focused, dp);
                if (!focused) return;
                name.setText(label);
                when.setText(opened > 0 ? LastOpened.describe(home, opened) : "");
            });
            int last = apps.size() - 1, at = i;
            tile.setOnKeyListener((v, code, event) -> code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                    || code == KeyEvent.KEYCODE_DPAD_LEFT && at == 0 || code == KeyEvent.KEYCODE_DPAD_RIGHT && at == last);
            tile.setOnClickListener(v -> {
                open(home, screen, label, v);
                close.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(TILE_W * dp), Math.round(TILE_H * dp));
            lp.setMargins(Math.round(GAP / 2f * dp), 0, Math.round(GAP / 2f * dp), 0);
            row.addView(tile, lp);
            if (i == first || row.getChildCount() == 1) tile.post(tile::requestFocus);
        }
        return panel;
    }

    private static TextView text(Activity home, int size, int color, int font) {
        TextView view = new TextView(home);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(UiFont.get(home, font));
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    private static View tile(Activity home, ResolveInfo screen, Drawable picture, float dp) {
        PackageManager pm = home.getPackageManager();
        FrameLayout tile = new FrameLayout(home);
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setDefaultFocusHighlightEnabled(false);
        tile.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 13 * dp);
            }
        });
        tile.setClipToOutline(true);
        ImageView art = new ImageView(home);
        // Home's own picture of the app, on a copy: two views cannot share one drawable's size.
        Drawable banner = picture == null || picture.getConstantState() == null ? null : picture.getConstantState().newDrawable(home.getResources());
        boolean wide = banner != null && banner.getIntrinsicWidth() > banner.getIntrinsicHeight() * 1.4f;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        if (!wide) {
            tile.setBackgroundColor(0xFF15202B);
            banner = screen.loadIcon(pm);
            lp = new FrameLayout.LayoutParams(Math.round(48 * dp), Math.round(48 * dp), Gravity.CENTER);
        }
        art.setScaleType(wide ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
        art.setImageDrawable(banner);
        tile.addView(art, lp);
        return tile;
    }

    private static void ring(FrameLayout tile, boolean on, float dp) {
        if (!on) {
            tile.setForeground(null);
            return;
        }
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(13 * dp);
        ring.setStroke(Math.round(2.5f * dp), Tone.of(0xFFF0FAFF));
        tile.setForeground(ring);
    }

    private static void open(Activity home, ResolveInfo screen, String label, View from) {
        Intent app = new Intent(Intent.ACTION_MAIN).setComponent(new ComponentName(screen.activityInfo.packageName, screen.activityInfo.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        if (screen.activityInfo.packageName.equals(tvApp(home, screen.activityInfo.packageName))) app.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        try {
            home.startActivity(app, ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.getWidth(), from.getHeight()).toBundle());
            Sounds.open();
            LastOpened.record(home, screen.activityInfo.packageName);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(home, home.getString(R.string.cant_open, label), Toast.LENGTH_SHORT).show();
        }
    }

    /** {@code pkg} when it has a TV screen of its own: launched as Home does, it goes on where it was instead of starting again. */
    private static String tvApp(Activity home, String pkg) {
        return home.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                .setPackage(pkg), 0) == null ? null : pkg;
    }
}
