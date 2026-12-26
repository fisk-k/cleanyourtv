package com.gathin.tvhome;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

/**
 * cool_glass: the light the focused app casts on the wallpaper and through the dock's glass. One small white gradient,
 * drawn once, stretched and tinted; it travels with the highlight.
 */
final class Aura {
    private static final float WIDE = 2.7f, HIGH = 3.2f;
    private final View view;
    private final BitmapDrawable light;
    private int color;
    private int width, height;
    private boolean shown, allowed = true;
    private ValueAnimator tint;

    /** @param index where in {@code root} the light goes: over the wallpaper, under the tiles. */
    Aura(FrameLayout root, int index) {
        int w = 96, h = 64;
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        paint.setShader(new RadialGradient(0, 0, 1, new int[] {0x8CFFFFFF, 0x66FFFFFF, 0x26FFFFFF, 0x0AFFFFFF, 0x00FFFFFF},
                new float[] {0f, 0.3f, 0.6f, 0.82f, 1f}, Shader.TileMode.CLAMP));
        canvas.translate(w / 2f, h / 2f);
        canvas.scale(w / 2f, h / 2f);
        canvas.drawRect(-1, -1, 1, 1, paint);
        Resources res = root.getResources();
        light = new BitmapDrawable(res, bitmap);
        light.setGravity(Gravity.FILL);
        view = new View(root.getContext());
        view.setBackground(light);
        view.setAlpha(0f);
        view.forceHasOverlappingRendering(false);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(view, index, new FrameLayout.LayoutParams(1, 1));
    }

    void fit(int tileWidth, int tileHeight) {
        int w = Math.round(tileWidth * WIDE), h = Math.round(tileHeight * HIGH);
        if (w == width && h == height) return;
        width = w;
        height = h;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) view.getLayoutParams();
        lp.width = w;
        lp.height = h;
        view.setLayoutParams(lp);
    }

    void center(float x, float y) {
        view.setTranslationX(x - width / 2f);
        view.setTranslationY(y - height / 2f);
    }

    /** focus_halo: without it nothing lights up. */
    void allow(boolean on) {
        allowed = on;
        if (!on) hide();
    }

    void show(int app) {
        if (!allowed) return;
        int to = lit(app);
        if (tint != null) tint.cancel();
        if (!shown || color == to) {
            tint(to);
        } else {
            tint = ValueAnimator.ofObject(new ArgbEvaluator(), color, to);
            tint.setDuration(320);
            tint.addUpdateListener(a -> tint((int) a.getAnimatedValue()));
            tint.start();
        }
        if (shown) return;
        shown = true;
        Fluid.of(view, 500, Fluid.ARRIVE).alpha(1f).start();
    }

    void hide() {
        if (!shown) return;
        shown = false;
        Fluid.of(view, 260, Fluid.ARRIVE).alpha(0f).start();
    }

    private void tint(int to) {
        color = to;
        light.setTint(to);
    }

    /** The app's colour as light: a dark brand colour would only paint a shadow. */
    static int lit(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        hsv[1] = Math.min(hsv[1], 0.86f);
        hsv[2] = Math.max(hsv[2], 0.85f);
        return Color.HSVToColor(hsv);
    }
}
