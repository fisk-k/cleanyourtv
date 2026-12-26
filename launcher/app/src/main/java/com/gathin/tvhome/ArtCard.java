package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;

/**
 * One thing an app lists: its picture, how far one got in it along the foot and, among those of other apps and while it has
 * focus, whose it is in a corner. The picture is painted straight into the rounded shape, which spares the GPU a clip for each card.
 */
final class ArtCard extends View {
    private static final float ZOOM = 1.12f, TALLEST = 0.62f, WIDEST = 1.8f;

    final HomeFeed.Item item;
    private final Bitmap badge;
    private final float dp;
    private float radius;
    private final RectF box = new RectF(), bar = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint foot = new Paint(Paint.ANTI_ALIAS_FLAG), ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private HomeFeed.Art art;
    /** In the picture's place until it comes, or when it never does. */
    private StaticLayout name;

    ArtCard(Context context, HomeFeed.Item item, Bitmap badge, float radius) {
        super(context);
        this.item = item;
        this.badge = badge;
        this.radius = radius;
        dp = getResources().getDisplayMetrics().density;
        setId(R.id.content_card);
        setFocusable(true);
        setClickable(true);
        setDefaultFocusHighlightEnabled(false);
        setSoundEffectsEnabled(true);
        setContentDescription(item.detail == null ? item.title : item.title + ", " + item.detail);
    }

    void show(HomeFeed.Art picture) {
        art = picture;
        shade();
        invalidate();
    }

    void round(float radius) {
        this.radius = radius;
        invalidate();
    }

    /** What stands out in its picture, or {@code otherwise} without one. */
    int colour(int otherwise) {
        return art == null ? otherwise : art.colour;
    }

    int widthFor(int high) {
        float ratio = art == null ? item.ratio : art.picture.getWidth() / (float) art.picture.getHeight();
        return Math.round(high * Math.max(TALLEST, Math.min(WIDEST, ratio)));
    }

    void zoom(boolean on, boolean moves) {
        if (badge != null) invalidate();   // whose it is shows on this one only: on all of them it would be a row of logos
        float size = on ? ZOOM : 1f;
        if (!moves) {
            setScaleX(size);
            setScaleY(size);
            return;
        }
        Fluid.spring(this, R.id.spring_scale_x, DynamicAnimation.SCALE_X, on ? 360f : 300f, on ? 0.7f : 1f).animateToFinalPosition(size);
        Fluid.spring(this, R.id.spring_scale_y, DynamicAnimation.SCALE_Y, on ? 360f : 300f, on ? 0.7f : 1f).animateToFinalPosition(size);
    }

    static float zoom() {
        return ZOOM;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        shade();
    }

    private void shade() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        box.set(0, 0, w, h);
        name = null;
        if (art == null) {
            paint.setShader(new LinearGradient(0, 0, 0, h, Tone.of(0x52B4D2E8), Tone.of(0x29B4D2E8), Shader.TileMode.CLAMP));
            TextPaint words = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            words.setColor(0xF2FFFFFF);
            words.setTypeface(UiFont.get(getContext(), R.string.font_medium));
            words.setTextSize(13 * getResources().getDisplayMetrics().scaledDensity);
            name = StaticLayout.Builder.obtain(item.title, 0, item.title.length(), words, Math.max(1, w - Math.round(18 * dp)))
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(3).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build();
        } else {
            Bitmap picture = art.picture;
            float scale = Math.max(w / (float) picture.getWidth(), h / (float) picture.getHeight());
            Matrix fill = new Matrix();
            fill.setScale(scale, scale);
            fill.postTranslate((w - picture.getWidth() * scale) / 2f, (h - picture.getHeight() * scale) / 2f);
            BitmapShader shader = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(fill);
            paint.setShader(shader);
        }
        foot.setShader(new LinearGradient(0, h - 36 * dp, 0, h, 0x00000000, 0xA6000000, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawRoundRect(box, radius, radius, paint);
        if (name != null) {
            canvas.save();
            canvas.translate((getWidth() - name.getWidth()) / 2f, (getHeight() - name.getHeight()) / 2f);
            name.draw(canvas);
            canvas.restore();
        }
        if (item.done > 0) {
            if (art != null) canvas.drawRoundRect(box, radius, radius, foot);
            float in = 10 * dp, thick = 3.5f * dp, round = thick / 2;
            bar.set(in, getHeight() - 10 * dp - thick, getWidth() - in, getHeight() - 10 * dp);
            ink.setColor(0x66FFFFFF);
            canvas.drawRoundRect(bar, round, round, ink);
            bar.right = bar.left + Math.max(thick, bar.width() * item.done / 1000f);
            ink.setColor(0xFFFFFFFF);
            canvas.drawRoundRect(bar, round, round, ink);
        }
        if (badge != null && isFocused()) canvas.drawBitmap(badge, 8 * dp, 8 * dp, null);
    }

    @Override
    public boolean hasOverlappingRendering() {
        return false;   // it fades as it comes and goes: each part by itself, without a buffer
    }
}
