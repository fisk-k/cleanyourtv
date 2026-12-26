package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.view.View;
import android.view.Window;

import androidx.annotation.NonNull;

/**
 * cool_glass's surface: a thick piece of clear glass over a blurred picture of the screen behind it (Frost). Lens works
 * out once, off the main thread, how the piece bends and lights that picture; from then on a panel is one texture and
 * one thin line, however much moves on it. Until the picture is there, a tint as good as opaque is the panel.
 */
final class LiquidGlass extends Drawable {
    private static final int[] ALONE = {0xF5223344, 0xF5111A29};

    private final View host;
    private final float dp;
    private final int screenW, screenH;
    private final float radius;
    private final Paint plain = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Matrix fit = new Matrix();
    private int[] frost;
    private Bitmap worked;
    /** 0 the tint alone, 1 the worked glass. */
    private float clear;
    private boolean animate;
    /** Counts the pieces asked for, so that one for an older size or picture is thrown away. */
    private int order;

    private LiquidGlass(View host, float radius) {
        this.host = host;
        this.radius = radius;
        DisplayMetrics screen = host.getResources().getDisplayMetrics();
        dp = screen.density;
        screenW = screen.widthPixels;
        screenH = screen.heightPixels;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(1.3f * dp);
    }

    /** Makes {@code view} a piece of this glass. */
    static LiquidGlass on(View view, float radius) {
        LiquidGlass glass = new LiquidGlass(view, radius);
        view.setBackground(glass);
        return glass;
    }

    /** The background of a dialog's window. */
    static LiquidGlass window(View decor, float radius) {
        return new LiquidGlass(decor, radius);
    }

    /** Shows what {@code window} has on screen now; it comes up through the tint a few frames after the panel opens. */
    LiquidGlass behind(Window window, boolean animate) {
        Frost.of(window, blurred -> behind(blurred, animate));
        return this;
    }

    /** @param blurred a picture from Frost; null leaves the tint. */
    LiquidGlass behind(int[] blurred, boolean animate) {
        if (blurred == null) return this;
        frost = blurred;
        this.animate = animate;
        if (!box.isEmpty()) light();   // the wallpaper's tone may be another one by now
        work();
        return this;
    }

    int[] frost() {
        return frost;
    }

    private void work() {
        if (frost == null || box.isEmpty()) return;
        int mine = ++order;
        int[] at = place(host);
        Lens lens = new Lens(frost, screenW, screenH, at[0] + box.left, at[1] + box.top, box.width(), box.height(), radius, dp);
        Frost.later(() -> {
            Bitmap done = lens.work();
            host.post(() -> {
                if (mine == order) show(done);
            });
        });
    }

    private void show(Bitmap done) {
        boolean first = worked == null;
        worked = done;
        glass.setShader(new BitmapShader(done, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        if (!first || !animate) {
            clear = 1f;
            invalidateSelf();
            return;
        }
        ValueAnimator in = ValueAnimator.ofFloat(0f, 1f);
        in.setDuration(200);
        in.addUpdateListener(a -> {
            clear = (float) a.getAnimatedValue();
            invalidateSelf();
        });
        in.start();
    }

    /** Where the view is laid out on the screen, whatever its opening animation is doing to it meanwhile. */
    private static int[] place(View view) {
        int x = 0, y = 0;
        View at = view;
        while (at.getParent() instanceof View) {
            View parent = (View) at.getParent();
            x += at.getLeft() - parent.getScrollX();
            y += at.getTop() - parent.getScrollY();
            at = parent;
        }
        int[] window = new int[2];
        at.getLocationOnScreen(window);
        return new int[] {window[0] + x, window[1] + y};
    }

    @Override
    protected void onBoundsChange(@NonNull Rect bounds) {
        if (box.width() == bounds.width() && box.height() == bounds.height()) return;
        box.set(bounds);
        light();
        // The bounds come before the view has its place in the window: work the piece out once it does.
        host.post(this::work);
    }

    private void light() {
        plain.setShader(new LinearGradient(0, box.top, 0, box.bottom, Tone.of(ALONE[0]), Tone.of(ALONE[1]), Shader.TileMode.CLAMP));
        // The light falls across from the top left: bright there, gone along the sides, and out again at the far corner.
        rim.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom,
                Tone.of(new int[] {0xD9F2FBFF, 0x59CFE6F7, 0x26B4D2E8, 0x26B4D2E8, 0x4DCFE6F7, 0x99E6F6FF}),
                new float[] {0f, 0.16f, 0.36f, 0.66f, 0.86f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        if (box.isEmpty()) return;
        if (worked == null || clear < 1f) canvas.drawRoundRect(box, radius, radius, plain);
        if (worked != null) {
            fit.setScale(box.width() / worked.getWidth(), box.height() / worked.getHeight());
            fit.postTranslate(box.left, box.top);
            glass.getShader().setLocalMatrix(fit);
            glass.setAlpha(Math.round(255 * clear));
            canvas.drawRoundRect(box, radius, radius, glass);
        }
        float half = rim.getStrokeWidth() / 2, r = Math.max(0f, radius - half);
        canvas.drawRoundRect(box.left + half, box.top + half, box.right - half, box.bottom - half, r, r, rim);
    }

    @Override
    public void getOutline(@NonNull Outline outline) {
        outline.setRoundRect(getBounds(), radius);
        outline.setAlpha(0f);   // no shadow: it would show through the glass
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
