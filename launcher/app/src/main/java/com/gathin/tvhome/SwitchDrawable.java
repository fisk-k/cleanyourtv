package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

/** setting_switch with a knob that slides: state_selected is on, and focus darkens it for the light row under it. */
final class SwitchDrawable extends Drawable {
    private static final int[][] TRACK = {{0xFF34485C, 0xFF8FD0F5}, {0xFFA3B7C6, 0xFF1D6A98}};
    private static final int[][] KNOB = {{0xFFB9CAD8, 0xFF0F1B29}, {0xFFFFFFFF, 0xFFFFFFFF}};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final boolean animate;
    /** 0 off, 1 on, and in between while the knob slides. */
    private float at = -1f;
    private boolean on, focused;
    private ValueAnimator slide;

    SwitchDrawable(float density, boolean animate) {
        dp = density;
        this.animate = animate;
    }

    @Override public boolean isStateful() { return true; }

    @Override
    protected boolean onStateChange(@NonNull int[] state) {
        boolean selected = false, focus = false;
        for (int s : state) {
            if (s == android.R.attr.state_selected) selected = true;
            if (s == android.R.attr.state_focused) focus = true;
        }
        boolean changed = focus != focused || selected != on || at < 0f;
        focused = focus;
        if (at < 0f || !animate) at = selected ? 1f : 0f;
        else if (selected != on) {
            if (slide != null) slide.cancel();
            slide = ValueAnimator.ofFloat(at, selected ? 1f : 0f);
            slide.setDuration(280);
            slide.setInterpolator(Fluid.ARRIVE);
            slide.addUpdateListener(a -> {
                at = (float) a.getAnimatedValue();
                invalidateSelf();
            });
            slide.start();
        }
        on = selected;
        if (changed) invalidateSelf();
        return changed;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        float t = Math.max(0f, at);
        int look = focused ? 1 : 0;
        float l = getBounds().left, y = getBounds().exactCenterY(), r = 12 * dp;
        paint.setColor(Tone.of(blend(TRACK[look][0], TRACK[look][1], t)));
        canvas.drawRoundRect(l, y - r, l + 42 * dp, y + r, r, r, paint);
        paint.setColor(blend(KNOB[look][0], KNOB[look][1], t));
        // Longer half way, like a drop pulled along.
        float stretch = 5 * dp * 4 * t * (1 - t), knob = 9 * dp, x = l + r + 18 * dp * t;
        canvas.drawRoundRect(x - knob - stretch / 2, y - knob, x + knob + stretch / 2, y + knob, knob, knob, paint);
    }

    static int blend(int from, int to, float t) {
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int a = from >>> shift & 0xFF, b = to >>> shift & 0xFF;
            out |= Math.round(a + (b - a) * t) << shift;
        }
        return out;
    }

    @Override public int getIntrinsicWidth() { return Math.round(42 * dp); }
    @Override public int getIntrinsicHeight() { return Math.round(24 * dp); }
    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
