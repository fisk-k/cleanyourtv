package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The quick panel's buttons, two to a row: which ones there are and in what order, as the owner left them. Holding OK on
 * one offers to move it, put another in its place, take it away or add one. The choice stays when a theme is pushed.
 */
final class PanelTiles {
    /** As the panel comes, and as activity_quick_settings.xml lays it out. */
    static final List<String> USUAL = Arrays.asList("saver", "wifi", "inputs", "timer", "access", "bt");
    static final int FEWEST = 2, MOST = 8;
    private static final String PREFS = "quick_panel", KEY = "tiles";

    private static final class Tile {
        final int name, icon;
        private final Supplier<View> make;
        private View view;

        Tile(int name, int icon, Supplier<View> make) {
            this.name = name;
            this.icon = icon;
            this.make = make;
        }

        View view() {
            if (view == null) view = make.get();
            return view;
        }
    }

    private final QuickSettingsActivity panel;
    private final LinearLayout rows;
    private final SharedPreferences saved;
    private final Map<String, Tile> all = new LinkedHashMap<>();
    private List<String> order;
    /** The button being moved; null while none is. */
    private String carried;

    PanelTiles(QuickSettingsActivity panel) {
        this.panel = panel;
        rows = panel.findViewById(R.id.quickTiles);
        saved = panel.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** One that is in the layout already. */
    void laid(String id, int name, int icon, View view) {
        all.put(id, new Tile(name, icon, () -> view));
    }

    /** One that is made when it has a place. */
    void more(String id, int name, int icon, Runnable action) {
        all.put(id, new Tile(name, icon, () -> {
            View view = LayoutInflater.from(panel).inflate(R.layout.quick_tile_more, rows, false);
            ((TextView) view.findViewById(R.id.moreLabel)).setText(name);
            ((ImageView) view.findViewById(R.id.moreIcon)).setImageResource(icon);
            view.setContentDescription(panel.getString(name));
            view.setOnClickListener(v -> action.run());
            if (Tone.inForce() != null) Tone.wash(view);
            panel.light(view);
            view.setOnLongClickListener(v -> choices(id));
            return view;
        }));
    }

    /** Puts them in the owner's order; the usual one is how they are laid out already. */
    void start() {
        order = parse(saved.getString(KEY, null), all.keySet());
        for (String id : USUAL) all.get(id).view().setOnLongClickListener(v -> choices(id));
        if (!order.equals(USUAL)) lay();
    }

    private void lay() {
        float dp = panel.getResources().getDisplayMetrics().density;
        int need = (order.size() + 1) / 2;
        for (int i = 0; i < rows.getChildCount(); i++) ((ViewGroup) rows.getChildAt(i)).removeAllViews();
        while (rows.getChildCount() < need) {
            LinearLayout row = new LinearLayout(panel);
            row.setClipChildren(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(64 * dp));
            lp.bottomMargin = Math.round(8 * dp);
            rows.addView(row, lp);
        }
        for (int i = 0; i < rows.getChildCount(); i++) rows.getChildAt(i).setVisibility(i < need ? View.VISIBLE : View.GONE);
        for (int i = 0; i < order.size(); i++) {
            LinearLayout row = (LinearLayout) rows.getChildAt(i / 2);
            if (i % 2 == 1) row.addView(new Space(panel), new LinearLayout.LayoutParams(Math.round(8 * dp), 1));
            row.addView(all.get(order.get(i)).view());
        }
    }

    /** Lays them again as {@code next}, each sliding to its new place. */
    private void change(List<String> next, String focus) {
        Map<View, int[]> before = new HashMap<>();
        for (String id : order) before.put(all.get(id).view(), place(all.get(id).view()));
        order = next;
        saved.edit().putString(KEY, String.join(",", order)).apply();
        lay();
        if (carried != null) dim();
        all.get(focus).view().requestFocus();
        if (!panel.moves()) return;
        rows.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                rows.getViewTreeObserver().removeOnPreDrawListener(this);
                for (String id : order) {
                    View view = all.get(id).view();
                    int[] from = before.get(view), to = place(view);
                    slide(view, R.id.spring_x, DynamicAnimation.TRANSLATION_X, from == null ? 0 : from[0] - to[0]);
                    slide(view, R.id.spring_y, DynamicAnimation.TRANSLATION_Y, from == null ? 0 : from[1] - to[1]);
                }
                return true;
            }
        });
    }

    private int[] place(View view) {
        Rect at = new Rect();
        try {
            rows.offsetDescendantRectToMyCoords(view, at);
        } catch (IllegalArgumentException elsewhere) {
            return new int[2];
        }
        return new int[] {at.left, at.top};
    }

    private static void slide(View view, int key, DynamicAnimation.ViewProperty property, float from) {
        SpringAnimation spring = Fluid.spring(view, key, property, 420f, 0.8f);
        property.setValue(view, from);
        spring.animateToFinalPosition(0f);
    }

    // ---- what can be done with one -------------------------------------------------------------------

    private boolean choices(String id) {
        if (carried != null) return true;
        LinearLayout list = panel.page();
        Tile tile = all.get(id);
        row(list, R.drawable.ic_menu_move, R.string.tile_move, () -> {
            panel.closePage();
            carry(id);
        });
        List<String> others = others();
        if (!others.isEmpty()) {
            row(list, R.drawable.ic_menu_dock, R.string.panel_replace, () -> pick(R.string.panel_replace, id, other -> {
                List<String> next = new ArrayList<>(order);
                next.set(next.indexOf(id), other);
                return next;
            }));
        }
        if (order.size() > FEWEST) {
            row(list, R.drawable.ic_menu_remove, R.string.panel_remove, () -> {
                List<String> next = new ArrayList<>(order);
                int at = next.indexOf(id);
                next.remove(at);
                panel.closePage();
                change(next, next.get(Math.min(at, next.size() - 1)));
            });
        }
        if (!others.isEmpty() && order.size() < MOST) {
            row(list, R.drawable.ic_menu_add, R.string.panel_add, () -> pick(R.string.panel_add, id, other -> {
                List<String> next = new ArrayList<>(order);
                next.add(other);
                return next;
            }));
        }
        if (!order.equals(USUAL)) {
            row(list, R.drawable.ic_menu_restart, R.string.panel_usual, () -> {
                panel.closePage();
                change(new ArrayList<>(USUAL), USUAL.get(0));
            });
        }
        panel.openPage(list, panel.getString(tile.name), tile.view());
        return true;
    }

    private interface Put {
        List<String> with(String other);
    }

    /** The buttons without a place, to choose one of them. */
    private void pick(int title, String from, Put put) {
        LinearLayout list = panel.page();
        for (String other : others()) {
            Tile tile = all.get(other);
            row(list, tile.icon, tile.name, () -> {
                List<String> next = put.with(other);
                panel.closePage();
                change(next, other);
            });
        }
        panel.openPage(list, panel.getString(title), all.get(from).view());
    }

    private void row(LinearLayout list, int icon, int name, Runnable action) {
        View row = InputMenu.row(list, icon, panel.getString(name), -1);
        row.setOnClickListener(v -> action.run());
        list.addView(row);
    }

    private List<String> others() {
        List<String> others = new ArrayList<>(all.keySet());
        others.removeAll(order);
        return others;
    }

    // ---- moving one ----------------------------------------------------------------------------------

    private void carry(String id) {
        carried = id;
        panel.hint(R.string.panel_move_hint);
        dim();
        all.get(id).view().requestFocus();
    }

    private void dim() {
        for (String id : order) all.get(id).view().animate().alpha(carried == null || id.equals(carried) ? 1f : 0.45f).setDuration(160).start();
    }

    /** While one is being moved the arrows take it along, and OK or Back leaves it where it is. */
    boolean key(KeyEvent event) {
        if (carried == null) return false;
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                carried = null;
                panel.hint(0);
                dim();
            }
            return true;
        }
        int at = order.indexOf(carried), to = target(at, code, order.size());
        if (to == at) return RemoteKeys.isPlaybackKey(code) ? false : true;
        if (event.getAction() == KeyEvent.ACTION_DOWN) change(moved(order, at, to), carried);
        return true;
    }

    // ---- the list ------------------------------------------------------------------------------------

    /** The saved order with what is not known, or comes twice, left out; the usual one when too little is left of it. */
    static List<String> parse(String saved, Set<String> known) {
        List<String> out = new ArrayList<>();
        if (saved != null) {
            for (String id : saved.split(",")) if (known.contains(id) && !out.contains(id) && out.size() < MOST) out.add(id);
        }
        return out.size() >= FEWEST ? out : new ArrayList<>(USUAL);
    }

    /** Where an arrow takes the button at {@code at} among {@code count}, two to a row; the same place when it cannot go. */
    static int target(int at, int keyCode, int count) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return at % 2 == 1 ? at - 1 : at;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return at % 2 == 0 && at + 1 < count ? at + 1 : at;
            case KeyEvent.KEYCODE_DPAD_UP: return at >= 2 ? at - 2 : at;
            // From above a last row with one button, down is that one's place from either side.
            case KeyEvent.KEYCODE_DPAD_DOWN: return at + 2 < count ? at + 2 : at / 2 < (count - 1) / 2 ? count - 1 : at;
            default: return at;
        }
    }

    /** Sideways and up or down two buttons change places; the others stay where they are. */
    static List<String> moved(List<String> order, int from, int to) {
        List<String> next = new ArrayList<>(order);
        next.set(to, order.get(from));
        next.set(from, order.get(to));
        return next;
    }
}
