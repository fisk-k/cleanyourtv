package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.dynamicanimation.animation.DynamicAnimation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * A row of what apps list, over or under the dock: pictures of one height to walk along, and under them the name of the one
 * with focus. Nobody gets in by accident: until {@link #enter} its cards take no focus.
 */
final class Shelf extends FrameLayout {
    interface Host {
        /** Focus is on a card whose middle comes to rest at {@code x}, {@code y} on Home, for as long as this row stays put. */
        void onCardFocused(Shelf shelf, ArtCard card, float x, float y);
        void onCardLeft(Shelf shelf, boolean up, float x);
        void onCardOpened(Shelf shelf, ArtCard card);
        /** @return false to let it go: the button's release then opens it like any other press */
        boolean onCardHeld(Shelf shelf, ArtCard card);
        CharSequence caption(HomeFeed.Item item);
    }

    private static final int GAP = 14, UNDER = 12, FADE = 36;

    private final Host host;
    private final boolean moves;
    private final float dp;
    private final FrameLayout row;
    private final TextView caption;
    private final List<ArtCard> cards = new ArrayList<>();
    private final Paint eraser = new Paint();
    private final Matrix eraserAt = new Matrix();
    private int[] starts = {}, widths = {};
    /** The window the row is seen through: cards that go past its left edge are gone, those on the right peek in. */
    private int left, room, top, high;
    private float radius;
    /** A row shorter than its window ends where the window does, not where it begins. */
    private final boolean toTheRight;
    private int first;

    /** @param toTheRight where a row that does not fill its window goes */
    Shelf(Context home, Host host, boolean toTheRight, boolean moves) {
        super(home);
        this.host = host;
        this.toTheRight = toTheRight;
        this.moves = moves;
        dp = getResources().getDisplayMetrics().density;
        setClipChildren(false);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        row = new FrameLayout(home);
        row.setClipChildren(false);
        addView(row, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        caption = new TextView(home);
        caption.setTextSize(14);
        caption.setTextColor(0xD9E3EEF7);
        caption.setTypeface(UiFont.get(home, R.string.font_medium));
        caption.setSingleLine(true);
        caption.setEllipsize(TextUtils.TruncateAt.END);
        caption.setShadowLayer(8 * dp, 0, dp, 0x99061018);
        caption.setAlpha(0f);
        addView(caption, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        eraser.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        eraser.setShader(new LinearGradient(0, 0, 0, FADE * dp, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
    }

    void fit(int left, int room, int top, int high, float radius) {
        if (this.left == left && this.room == room && this.top == top && this.high == high && this.radius == radius) return;
        this.left = left;
        this.room = room;
        this.top = top;
        this.high = high;
        this.radius = radius;
        caption.setMaxWidth(room);
        for (ArtCard card : cards) card.round(radius);
        place();
    }

    void round(float radius) {
        fit(left, room, top, high, radius);
    }

    /** The cards in place of those there were. Focus stays on the same thing, or where it was in the row. */
    void show(List<HomeFeed.Item> items, Function<HomeFeed.Item, HomeFeed.Art> known, Function<String, Bitmap> badge) {
        int at = focused();
        String key = at < 0 ? null : cards.get(at).item.key();
        List<ArtCard> before = new ArrayList<>(cards);
        cards.clear();
        if (at < 0) first = 0;
        add(items, known, badge);
        if (at >= 0 && !cards.isEmpty()) {
            int same = Math.min(at, cards.size() - 1);
            for (int i = 0; i < cards.size(); i++) if (cards.get(i).item.key().equals(key)) same = i;
            cards.get(same).requestFocus();   // before the old ones go, or Android would look for another place for it
        }
        for (ArtCard old : before) row.removeView(old);
    }

    void add(List<HomeFeed.Item> items, Function<HomeFeed.Item, HomeFeed.Art> known, Function<String, Bitmap> badge) {
        for (HomeFeed.Item item : items) {
            ArtCard card = new ArtCard(getContext(), item, badge == null ? null : badge.apply(item.app), radius);
            HomeFeed.Art art = known.apply(item);
            if (art != null) card.show(art);
            listen(card);
            cards.add(card);
            row.addView(card, new LayoutParams(1, high));
        }
        place();
    }

    /** A picture that has just come, which may be of another shape than its app said. */
    void art(HomeFeed.Item item, HomeFeed.Art art) {
        for (ArtCard card : cards) {
            if (card.item != item) continue;
            int was = card.widthFor(high);
            card.show(art);
            if (card.widthFor(high) != was) place();
            return;
        }
    }

    private void listen(ArtCard card) {
        card.setOnFocusChangeListener((v, focused) -> {
            card.zoom(focused, moves);
            if (!focused) {
                post(this::restIfLeft);
                return;
            }
            int i = cards.indexOf(card);
            if (i < 0) return;
            first = first(starts, widths, room, first, i);
            slide(moves);
            tell(i);
            host.onCardFocused(this, card, middle(i), getTop() + getTranslationY() + top + high / 2f);
        });
        card.setOnKeyListener((v, code, event) -> {
            boolean along = code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT;
            boolean away = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN;
            if (!along && !away) return false;
            if (event.getAction() != KeyEvent.ACTION_DOWN) return true;
            int i = cards.indexOf(card), to = i + (code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
            if (away) {
                host.onCardLeft(this, code == KeyEvent.KEYCODE_DPAD_UP, middle(i));
            } else if (i >= 0 && to >= 0 && to < cards.size() && cards.get(to).requestFocus()) {
                card.playSoundEffect(code == KeyEvent.KEYCODE_DPAD_RIGHT ? SoundEffectConstants.NAVIGATION_RIGHT : SoundEffectConstants.NAVIGATION_LEFT);
            }
            return true;
        });
        card.setOnClickListener(v -> host.onCardOpened(this, card));
        card.setOnLongClickListener(v -> host.onCardHeld(this, card));
    }

    List<HomeFeed.Item> items() {
        List<HomeFeed.Item> out = new ArrayList<>();
        for (ArtCard card : cards) out.add(card.item);
        return out;
    }

    // ---- focus --------------------------------------------------------------------------------------

    /** Focus comes in, to the card that is nearest to {@code x}. */
    boolean enter(float x) {
        if (cards.isEmpty() || getVisibility() != VISIBLE) return false;
        int best = first;
        for (int i = first; i < cards.size() && middle(i) < left + room; i++) {
            if (Math.abs(middle(i) - x) < Math.abs(middle(best) - x)) best = i;
        }
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        return cards.get(best).requestFocus();
    }

    private int focused() {
        for (int i = 0; i < cards.size(); i++) if (cards.get(i).isFocused()) return i;
        return -1;
    }

    private void restIfLeft() {
        if (hasFocus()) return;
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        Fluid.of(caption, 140, Fluid.LEAVE).alpha(0f).start();
        first = 0;
        slide(moves);
    }

    private void tell(int i) {
        caption.setText(host.caption(cards.get(i).item));
        caption.measure(MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        float start = Math.min(at(i), left + room - caption.getMeasuredWidth());
        caption.setX(Math.max(left, start));
        float y = top + high + UNDER * dp;
        caption.animate().cancel();
        if (!moves) {
            caption.setY(y);
            caption.setAlpha(1f);
            return;
        }
        caption.setY(y - 6 * dp);
        Fluid.of(caption, 300, Fluid.ARRIVE).alpha(1f).y(y).start();
    }

    // ---- places -------------------------------------------------------------------------------------

    /** Which card the row begins with so that the {@code focused} one is whole in it, moving as little as it can. */
    static int first(int[] starts, int[] widths, int room, int first, int focused) {
        if (focused <= first) return focused;
        int begin = first;
        while (begin < focused && starts[focused] + widths[focused] - starts[begin] > room) begin++;
        return begin;
    }

    private void place() {
        int count = cards.size(), x = 0;
        starts = new int[count];
        widths = new int[count];
        for (int i = 0; i < count; i++) {
            ArtCard card = cards.get(i);
            starts[i] = x;
            widths[i] = card.widthFor(high);
            x += widths[i] + Math.round(GAP * dp);
            LayoutParams lp = (LayoutParams) card.getLayoutParams();
            lp.width = widths[i];
            lp.height = high;
            lp.leftMargin = starts[i];
            lp.topMargin = top;
            card.setLayoutParams(lp);
        }
        first = Math.max(0, Math.min(first, count - 1));
        slide(false);
    }

    private int length() {
        int last = starts.length - 1;
        return last < 0 ? 0 : starts[last] + widths[last];
    }

    private float origin() {
        int spare = toTheRight ? Math.max(0, room - length()) : 0;
        return left + spare - (first < starts.length ? starts[first] : 0);
    }

    /** Where a card's left edge comes to rest. */
    private float at(int i) {
        return origin() + starts[i];
    }

    private float middle(int i) {
        return at(i) + widths[i] / 2f;
    }

    private void slide(boolean smoothly) {
        float x = origin();
        if (smoothly) {
            Fluid.spring(row, R.id.spring_x, DynamicAnimation.TRANSLATION_X, 260f, 1f).animateToFinalPosition(x);
        } else {
            Fluid.spring(row, R.id.spring_x, DynamicAnimation.TRANSLATION_X, 260f, 1f).cancel();
            row.setTranslationX(x);
        }
        for (int i = 0; i < cards.size(); i++) {
            ArtCard card = cards.get(i);
            float alpha = i < first ? 0f : 1f;
            if (card.getAlpha() == alpha) continue;
            if (smoothly) Fluid.of(card, 180, Fluid.ARRIVE).alpha(alpha).translationX(0f).start();
            else card.setAlpha(alpha);
        }
    }

    // ---- coming and going ---------------------------------------------------------------------------

    /** The cards come in one behind the other. */
    void arrive() {
        animate().cancel();
        setAlpha(1f);
        setTranslationY(0f);
        setVisibility(VISIBLE);
        if (!moves) return;
        for (int i = first; i < cards.size(); i++) Fluid.enter(cards.get(i), 30 * dp, 0f, 34 * Math.min(6, i - first));
    }

    void vanish(boolean upwards) {
        if (getVisibility() != VISIBLE) return;
        if (!moves) {
            setVisibility(INVISIBLE);
            return;
        }
        Fluid.of(this, upwards ? 170 : 120, Fluid.LEAVE).alpha(0f).translationY(upwards ? -40 * dp : 0f)
                .withEndAction(() -> setVisibility(INVISIBLE)).start();
    }

    // ---- under the edge of the screen ---------------------------------------------------------------

    /** Follows the grid. What sticks out under the bottom of Home fades as the grid's own rows do. */
    void ride(float y) {
        boolean cut = cut();
        setTranslationY(y);
        if (cut || cut()) invalidate();
    }

    private float edge() {
        return ((View) getParent()).getHeight() - getTop() - getTranslationY();
    }

    private boolean cut() {
        float edge = getParent() == null ? 0f : edge();
        return edge > 0 && edge < top + high;
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        if (!cut()) {
            super.dispatchDraw(canvas);
            return;
        }
        float edge = edge();
        int whole = canvas.saveLayer(0, 0, getWidth(), edge, null);
        super.dispatchDraw(canvas);
        eraserAt.setTranslate(0, edge - FADE * dp);
        eraser.getShader().setLocalMatrix(eraserAt);
        canvas.drawRect(0, Math.max(0, edge - FADE * dp), getWidth(), edge, eraser);
        canvas.restoreToCount(whole);
    }
}
