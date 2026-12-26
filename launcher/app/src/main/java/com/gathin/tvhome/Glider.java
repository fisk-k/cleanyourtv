package com.gathin.tvhome;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * The one highlight of a list, drawn as the list's background: it flows from row to row instead of going out in one and
 * on in the next. The edge that leads is quicker than the one that follows, so the new row is covered almost at once and
 * its dark text always has the light under it. Critically damped, as an overshoot would run over the panel's corners.
 */
final class Glider extends Drawable implements Drawable.Callback {
    static final int ICE = 0xFFF0FAFF;
    private static final float LEAD = 2200f, FOLLOW = 700f;

    private final ViewGroup list;
    /** What the list had behind its rows, under the highlight. */
    private final Drawable base;
    private final float radius;
    private final boolean animate;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix span = new Matrix();
    private int shaded;
    /** The wallpaper's tone the highlight was made in. */
    private Tone toned;
    private final float[] edges = new float[4];   // left, top, right, bottom
    private final SpringAnimation[] springs = new SpringAnimation[4];
    private final RectF now = new RectF(), other = new RectF();
    private final Rect row = new Rect();
    private int color;
    private float shown;
    private float scroll;
    private boolean placed;
    private boolean stays;
    /** The value in force under this highlight; where both meet, it keeps a ring round the light. */
    private Glider marked;
    private ValueAnimator fade, tint;

    private Glider(ViewGroup list, int color, float radius, boolean animate) {
        this.list = list;
        this.base = list.getBackground();
        this.color = color;
        this.radius = radius;
        this.animate = animate;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1.2f * list.getResources().getDisplayMetrics().density);
        rim.setColor(0xFFFFFFFF);
        for (int i = 0; i < 4; i++) {
            int edge = i;
            springs[i] = new SpringAnimation(this, new FloatPropertyCompat<Glider>("edge" + i) {
                @Override public float getValue(Glider g) { return edges[edge]; }
                @Override public void setValue(Glider g, float value) {
                    edges[edge] = value;
                    invalidateSelf();
                }
            });
            springs[i].setMinimumVisibleChange(0.5f);
        }
    }

    /** A highlight on the row of {@code list} that has focus; the rows stop drawing their own. */
    static Glider focus(ViewGroup list, int color, float radius, boolean animate) {
        Glider glider = new Glider(list, color, radius, animate);
        glider.install();
        list.getViewTreeObserver().addOnGlobalFocusChangeListener((from, to) -> glider.follow(to));
        // A row that was given focus before it had a size, or moved: the highlight goes there at once.
        list.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> glider.onLayout());
        return glider;
    }

    /** As {@link #focus}, over a second highlight that marks the row {@link #mark} names. */
    static Glider choices(ViewGroup list, int marked, float radius, boolean animate) {
        Glider under = new Glider(list, marked, radius, animate);
        under.install();
        Glider over = focus(list, ICE, radius, animate);
        over.marked = under;
        float dp = list.getResources().getDisplayMetrics().density;
        over.ring.setStyle(Paint.Style.STROKE);
        over.ring.setStrokeWidth(3 * dp);
        over.ring.setColor(Tone.of(0xFF5BB1E6));
        return over;
    }

    private void install() {
        list.setBackground(this);
        if (base != null) base.setCallback(this);   // the view has just let go of it
    }

    /** Leaves the rows only their contents: this highlight is their background. */
    static void bare(View row) {
        row.setBackground(null);
        row.setDefaultFocusHighlightEnabled(false);
    }

    void bareRows() {
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (child.isFocusable()) bare(child);
        }
    }

    /** Stays on its last row when focus leaves the list. */
    Glider stay() {
        stays = true;
        return this;
    }

    private View waiting;

    private void follow(View to) {
        waiting = null;
        if (to != null && to != list && inList(to)) moveTo(to);
        else if (!stays) show(false);
    }

    private boolean inList(View view) {
        for (Object at = view.getParent(); at instanceof View; at = ((View) at).getParent()) if (at == list) return true;
        return false;
    }

    private void onLayout() {
        View at = waiting != null ? waiting : list.findFocus();
        if (at != null && at != list && at.getWidth() > 0) {
            boolean moved = waiting != null || !placed;
            waiting = null;
            if (moved) place(at, false);
            else moveTo(at);
        }
        if (marked != null && markedRow != null) marked.place(markedRow, false);
    }

    private View markedRow;

    /** Moves the second highlight to the value now in force; null when none is. */
    void mark(View value) {
        if (marked == null) return;
        boolean first = markedRow == null;
        markedRow = value;
        if (value == null) marked.show(false);
        else if (value.getWidth() > 0) marked.place(value, !first);
    }

    void moveTo(View to) {
        if (to.getWidth() == 0) {
            waiting = to;
            return;
        }
        place(to, placed && shown > 0f);
    }

    private void place(View to, boolean flow) {
        // A single centred line scrolls its own text half a million pixels, which the offset below takes off again.
        int inX = to.getScrollX(), inY = to.getScrollY();
        row.set(inX, inY, inX + to.getWidth(), inY + to.getHeight());
        try {
            list.offsetDescendantRectToMyCoords(to, row);
        } catch (IllegalArgumentException gone) {
            return;   // recycled or taken out of the list meanwhile
        }
        float[] target = {row.left, row.top + scroll, row.right, row.bottom + scroll};
        for (int i = 0; i < 4; i++) {
            if (flow && animate) {
                boolean forward = target[i] > edges[i];
                boolean leads = forward == (i >= 2);
                SpringForce force = springs[i].getSpring();
                if (force == null) springs[i].setSpring(force = new SpringForce(target[i]));
                force.setDampingRatio(1f).setStiffness(leads ? LEAD : FOLLOW);
                springs[i].animateToFinalPosition(target[i]);
            } else {
                springs[i].cancel();
                edges[i] = target[i];
            }
        }
        placed = true;
        show(true);
        invalidateSelf();
    }

    private void show(boolean on) {
        float to = on ? 1f : 0f;
        if (fade != null) fade.cancel();
        if (shown == to) return;
        if (!animate) {
            shown = to;
            invalidateSelf();
            return;
        }
        fade = ValueAnimator.ofFloat(shown, to);
        fade.setDuration(on ? 90 : 160);
        fade.addUpdateListener(a -> {
            shown = (float) a.getAnimatedValue();
            invalidateSelf();
        });
        fade.start();
    }

    void setColor(int to) {
        if (tint != null) tint.cancel();
        if (color == to) return;
        if (!animate) {
            color = to;
            invalidateSelf();
            return;
        }
        tint = ValueAnimator.ofObject(new ArgbEvaluator(), color, to);
        tint.setDuration(180);
        tint.addUpdateListener(a -> {
            color = (int) a.getAnimatedValue();
            invalidateSelf();
        });
        tint.start();
    }

    /** The list scrolled by {@code dy}: the highlight goes with its row. */
    void scrolled(int dy) {
        scroll += dy;
        invalidateSelf();
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (base != null) base.draw(canvas);
        if (shown <= 0f) return;
        now.set(edges[0], edges[1] - scroll, edges[2], edges[3] - scroll);
        if (color != shaded || toned != Tone.inForce()) {
            shaded = color;
            toned = Tone.inForce();
            // Lit from above: white at the top, its own colour in the middle, a little of the blue behind at the foot.
            fill.setShader(new LinearGradient(0, 0, 0, 1, Tone.of(new int[] {SwitchDrawable.blend(color, 0xFFFFFFFF, color == ICE ? 1f : 0.2f),
                    color, SwitchDrawable.blend(color, 0xFF9FD3F0, color == ICE ? 0.32f : 0f)}), new float[] {0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        }
        span.setScale(1f, Math.max(1f, now.height()));
        span.postTranslate(0f, now.top);
        fill.getShader().setLocalMatrix(span);
        fill.setAlpha(Math.round(255 * shown));
        canvas.drawRoundRect(now, radius, radius, fill);
        rim.setAlpha(Math.round(120 * shown));
        float line = rim.getStrokeWidth() / 2;
        now.inset(line, line);
        canvas.drawRoundRect(now, radius - line, radius - line, rim);
        now.inset(-line, -line);
        if (marked == null || marked.shown <= 0f) return;
        other.set(marked.edges[0], marked.edges[1], marked.edges[2], marked.edges[3]);
        float width = other.width();
        if (width <= 0f || !other.intersect(now)) return;
        float met = other.width() / width;
        ring.setAlpha(Math.round(255 * shown * met * met * met));
        float half = ring.getStrokeWidth() / 2;
        other.set(marked.edges[0] + half, marked.edges[1] + half, marked.edges[2] - half, marked.edges[3] - half);
        canvas.drawRoundRect(other, radius - half, radius - half, ring);
    }

    @Override protected void onBoundsChange(@NonNull Rect bounds) { if (base != null) base.setBounds(bounds); }
    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public void invalidateDrawable(@NonNull Drawable who) { invalidateSelf(); }
    @Override public void scheduleDrawable(@NonNull Drawable who, @NonNull Runnable what, long when) { scheduleSelf(what, when); }
    @Override public void unscheduleDrawable(@NonNull Drawable who, @NonNull Runnable what) { unscheduleSelf(what); }
}
