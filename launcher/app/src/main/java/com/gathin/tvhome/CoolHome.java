package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * What cool_glass arranges on Home beyond colours: a header of plain sentences, one left and right edge shared by the
 * header, the title and the tiles, icons and a title in the menus, and the hint shown while the dock is being edited.
 */
final class CoolHome {
    private static final Map<Integer, Integer> ICONS = new HashMap<>();

    static {
        ICONS.put(R.string.launcher_settings, R.drawable.ic_home_settings_pill);
        ICONS.put(R.string.native_settings, R.drawable.ic_settings);
        ICONS.put(R.string.module_cards, R.drawable.ic_menu_cards);
        ICONS.put(R.string.dock_edit, R.drawable.ic_menu_dock);
        ICONS.put(R.string.tile_add_to_dock, R.drawable.ic_menu_dock);
        ICONS.put(R.string.tile_replace_in_dock, R.drawable.ic_menu_dock);
        ICONS.put(R.string.reorder, R.drawable.ic_menu_move);
        ICONS.put(R.string.tile_move, R.drawable.ic_menu_move);
        ICONS.put(R.string.power_menu, R.drawable.ic_menu_power);
        ICONS.put(R.string.library_open, R.drawable.ic_menu_open);
        ICONS.put(R.string.library_add_home, R.drawable.ic_menu_add);
        ICONS.put(R.string.library_remove_shortcut, R.drawable.ic_menu_remove);
        ICONS.put(R.string.library_app_info, R.drawable.ic_menu_info);
        ICONS.put(R.string.app_rename, R.drawable.ic_menu_rename);
        ICONS.put(R.string.app_uninstall, R.drawable.ic_menu_delete);
        ICONS.put(R.string.wallpaper_next, R.drawable.ic_picture);
        ICONS.put(R.string.content_remove, R.drawable.ic_menu_remove);
        ICONS.put(R.string.look, R.drawable.ic_menu_effects);
        ICONS.put(R.string.app_looks, R.drawable.ic_picture);
        ICONS.put(R.string.picture_phone, R.drawable.ic_menu_phone);
        ICONS.put(R.string.picture_icon, R.drawable.ic_menu_effects);
        ICONS.put(R.string.picture_own, R.drawable.ic_menu_restart);
        ICONS.put(R.string.folder_put, R.drawable.ic_menu_folder);
        ICONS.put(R.string.folder_new, R.drawable.ic_menu_add);
        ICONS.put(R.string.folder_take, R.drawable.ic_menu_remove);
        ICONS.put(R.string.folder_undo, R.drawable.ic_menu_restart);
    }

    private final Activity home;
    private final float density;
    private final View header;
    private final View topButtons;
    private final TextView stats;
    private TextView hint;
    private LiquidGlass hintGlass;
    private int contentInset = -1;
    /** Beside the buttons too, and gone with them while a hint takes their place. */
    private View beside, under;
    private boolean headerShown = true;
    /** Whether the hint slides in; the header is told each time (showHeader). */
    boolean moves;

    CoolHome(Activity home) {
        this.home = home;
        density = home.getResources().getDisplayMetrics().density;
        topButtons = home.findViewById(R.id.topButtons);
        header = (View) topButtons.getParent();
        stats = home.findViewById(R.id.stats);
    }

    /** The menu row's icon, or 0. */
    static int icon(int title) {
        Integer icon = ICONS.get(title);
        return icon == null ? 0 : icon;
    }

    /** The date on the clock's baseline with no line between them, and memory and storage beside the buttons. */
    void arrangeHeader(boolean dateBesideClock) {
        View clock = home.findViewById(R.id.clock);
        LinearLayout date = (LinearLayout) home.findViewById(R.id.date).getParent();
        if (dateBesideClock) {
            home.findViewById(R.id.clockDivider).setVisibility(View.GONE);
            date.setBaselineAlignedChildIndex(date.indexOfChild(home.findViewById(R.id.date)));
            onBaseline(date, 20);
            onBaseline(home.findViewById(R.id.ampm), 6);
        }
        View greeting = home.findViewById(R.id.greeting);
        ((ViewGroup.MarginLayoutParams) greeting.getLayoutParams()).setMarginStart(0);
        clock.setTranslationX(-2 * density);   // the digits' own side bearing
        RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) stats.getLayoutParams();
        lp.removeRule(RelativeLayout.BELOW);
        lp.removeRule(RelativeLayout.ALIGN_START);
        lp.addRule(RelativeLayout.START_OF, R.id.topButtons);
        lp.addRule(RelativeLayout.ALIGN_TOP, R.id.leftBlock);
        lp.topMargin = 0;
        lp.setMarginEnd(Math.round(10 * density));
        stats.setLayoutParams(lp);
        stats.setSingleLine(false);
        stats.setGravity(Gravity.RIGHT);
        stats.setTextSize(13);
        stats.setLetterSpacing(0);
        stats.setLineSpacing(2 * density, 1);
        stats.setTextColor(0xD9E3EEF7);
        for (int id : new int[] {R.id.greeting, R.id.clock, R.id.ampm, R.id.date, R.id.stats, R.id.heroMeta}) {
            ((TextView) home.findViewById(id)).setShadowLayer(8 * density, 0, density, 0x73061018);
        }
    }

    void beside(View view) {
        beside = view;
    }

    /** A line of Home's under the clock, which comes and goes with the header without being part of its height. */
    void under(View view) {
        under = view;
        place();
    }

    private void place() {
        if (under == null || header.getHeight() == 0) return;
        ViewGroup column = (ViewGroup) header.getParent();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) under.getLayoutParams();
        int left = column.getPaddingLeft() + header.getPaddingLeft(), top = column.getPaddingTop() + header.getHeight() + Math.round(16 * density);
        if (lp.leftMargin == left && lp.topMargin == top) return;
        lp.leftMargin = left;
        lp.topMargin = top;
        under.setLayoutParams(lp);
    }

    private void onBaseline(View view, int marginStart) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) view.getLayoutParams();
        lp.gravity = Gravity.TOP;   // the only gravity a horizontal row lines up by baseline
        lp.bottomMargin = 0;
        lp.setMarginStart(Math.round(marginStart * density));
        view.setLayoutParams(lp);
    }

    /** Puts the header's and the title's edges on the tiles' edges, {@code inset} inside the grid's. */
    void alignToTiles(int inset) {
        if (inset == contentInset) return;
        contentInset = inset;
        header.setPadding(inset, 0, inset, 0);
        header.post(this::place);
        View hero = home.findViewById(R.id.hero);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) hero.getLayoutParams();
        lp.setMarginStart(((View) header.getParent()).getPaddingLeft() + inset - Math.round(4 * density));
        hero.setLayoutParams(lp);
    }

    /**
     * Lets the grid's frame reach the top of the screen, behind the header, so the rows can use that space once the
     * header is gone. Before the first layout it measures the header itself.
     *
     * @return how much of the grid's height is then behind the header: what the dock keeps clear of.
     */
    int raiseGrid(View frame) {
        ViewGroup column = (ViewGroup) header.getParent();
        android.util.DisplayMetrics screen = home.getResources().getDisplayMetrics();
        int height = header.getHeight();
        if (height == 0) {
            header.measure(View.MeasureSpec.makeMeasureSpec(screen.widthPixels - column.getPaddingLeft() - column.getPaddingRight(),
                    View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            height = header.getMeasuredHeight();
        }
        int top = column.getPaddingTop() + height;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) frame.getLayoutParams();
        lp.topMargin = -top;
        lp.weight = 0;   // a weighted child would only move up, without growing by the negative margin
        lp.height = screen.heightPixels;
        frame.setLayoutParams(lp);
        header.forceHasOverlappingRendering(false);   // its texts and buttons never overlap: fade them without a buffer
        header.post(this::place);
        return top + Math.round(10 * density);
    }

    void onHeaderResized(Runnable then) {
        header.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (ob - ot > 0 && ob - ot != b - t) v.post(then);
        });
    }

    boolean inHeader(View view) {
        return view != null && view.getParent() == topButtons;
    }

    /** The header belongs to the dock: below it only the apps stay on screen. */
    void showHeader(boolean show, boolean animate) {
        if (show == headerShown) return;
        headerShown = show;
        for (View part : new View[] {header, under}) {
            if (part == null) continue;
            part.animate().cancel();
            float y = show ? 0f : -26 * density;
            if (animate) {
                Fluid.of(part, show ? 620 : 170, show ? Fluid.ARRIVE : Fluid.LEAVE).alpha(show ? 1f : 0f).translationX(0f).translationY(y).start();
                continue;
            }
            part.setAlpha(show ? 1f : 0f);
            part.setTranslationY(y);
        }
    }

    /** With Home's entrance: the header comes down as the tiles come up. */
    void enterHeader() {
        if (!headerShown) return;
        Fluid.enter(header, 0f, -22 * density, 60);
        if (under != null) Fluid.enter(under, 0f, -22 * density, 110);
    }

    /**
     * Opens a menu out of the side it hangs from, its rows close behind, with one highlight that flows between them.
     *
     * @param pivotX where the menu grows from, 0 to 1 of its width, and {@code pivotY} the same of its height.
     */
    static void unfold(View panel, float pivotX, float pivotY, float dx, float dy) {
        ViewGroup rows = panel.findViewById(R.id.rows);
        Glider.focus(rows, Glider.ICE, 14 * panel.getResources().getDisplayMetrics().density, true).bareRows();
        panel.setPivotX(pivotX * panel.getMeasuredWidth());
        panel.setPivotY(pivotY * panel.getMeasuredHeight());
        panel.setAlpha(0f);
        android.view.ViewPropertyAnimator in = Fluid.of(panel, 420, Fluid.ARRIVE);
        panel.setScaleX(0.86f);
        panel.setScaleY(0.86f);
        panel.setTranslationX(dx);
        panel.setTranslationY(dy);
        in.alpha(1f).scaleX(1f).scaleY(1f).translationX(0f).translationY(0f).start();
        for (int i = 0; i < rows.getChildCount(); i++) {
            View row = rows.getChildAt(i);
            for (int j = 0; row instanceof ViewGroup && j < ((ViewGroup) row).getChildCount(); j++) {
                View part = ((ViewGroup) row).getChildAt(j);
                if (part.getVisibility() == View.VISIBLE) Fluid.enter(part, dx, dy == 0f ? 0f : dy * 0.8f, 40 + 28 * i);
            }
        }
    }

    /** Says what to do next while the dock is edited or the apps are moved, for as long as that lasts. */
    void showHint(FrameLayout root, int text) {
        if (hint == null) {
            hint = new TextView(home);
            hintGlass = LiquidGlass.on(hint, 20 * density);
            int h = Math.round(18 * density), v = Math.round(12 * density);
            hint.setPadding(h, v, h, v);
            hint.setTextColor(Color.WHITE);
            hint.setTextSize(16);
            hint.setLineSpacing(2 * density, 1);
            hint.setTypeface(UiFont.get(home, R.string.font_medium));
            hint.setMaxWidth(Math.round(400 * density));
            hint.setVisibility(View.GONE);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.RIGHT);
            lp.topMargin = Math.round(28 * density);
            lp.rightMargin = ((View) header.getParent()).getPaddingRight() + Math.max(0, contentInset);
            root.addView(hint, lp);
        }
        hint.setText(text);
        // Before the hint is on screen itself, or it would show in its own glass.
        if (hint.getVisibility() != View.VISIBLE) hintGlass.behind(home.getWindow(), moves);
        if (moves && hint.getVisibility() != View.VISIBLE) Fluid.enter(hint, 0f, -30 * density, 0);
        hint.setVisibility(View.VISIBLE);
        hint.announceForAccessibility(hint.getText());
        topButtons.setVisibility(View.INVISIBLE);
        stats.setAlpha(0f);
        if (beside != null) beside.setAlpha(0f);
    }

    void hideHint() {
        if (hint == null || hint.getVisibility() != View.VISIBLE) return;
        hint.setVisibility(View.GONE);
        topButtons.setVisibility(View.VISIBLE);
        stats.setAlpha(1f);
        if (beside != null) beside.setAlpha(1f);
    }

    /** Brings a menu's rows closer when it is higher than {@code room}, so that it stays clear of the edges of the screen. */
    static void fit(View panel, int room) {
        ViewGroup rows = panel.findViewById(R.id.rows);
        int over = panel.getMeasuredHeight() - room;
        if (over <= 0 || rows.getChildCount() == 0) return;
        int each = rowHeight(rows.getChildAt(0).getMeasuredHeight(), rows.getChildCount(), over,
                Math.round(32 * panel.getResources().getDisplayMetrics().density));
        for (int i = 0; i < rows.getChildCount(); i++) rows.getChildAt(i).getLayoutParams().height = each;
        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
    }

    /** How high each row is left when all of them are {@code over} too high together; never under {@code least}. */
    static int rowHeight(int high, int rows, int over, int least) {
        return Math.max(Math.min(high, least), high - (over + rows - 1) / rows);
    }

    /** The app a menu belongs to, above its rows. */
    static void addTitle(ViewGroup panel, CharSequence text) {
        float density = panel.getResources().getDisplayMetrics().density;
        TextView title = new TextView(panel.getContext());
        title.setText(text);
        title.setTextSize(18);
        title.setTextColor(Color.WHITE);
        title.setTypeface(UiFont.get(panel.getContext(), R.string.font_medium));
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setMaxWidth(Math.round(280 * density));
        title.setPadding(Math.round(12 * density), Math.round(10 * density), Math.round(12 * density), Math.round(10 * density));
        panel.addView(title, 0);
    }

    /** Darkens what is behind a pop-up that is already on screen. */
    static void dimBehind(Activity activity, View panel, float amount) {
        View window = panel.getRootView();
        if (!(window.getLayoutParams() instanceof WindowManager.LayoutParams)) return;
        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) window.getLayoutParams();
        lp.flags |= WindowManager.LayoutParams.FLAG_DIM_BEHIND;
        lp.dimAmount = amount;
        activity.getWindowManager().updateViewLayout(window, lp);
    }
}
