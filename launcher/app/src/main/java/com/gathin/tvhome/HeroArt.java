package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * The cinematic shelf's backdrop: an app's artwork reduced to 48×27 pixels, saturated and smoothed,
 * then stretched over the screen by its ImageView. Bilinear filtering of an image that small is a
 * blur that costs one tiny texture; a real blur would mean RenderScript or a shader pass per frame,
 * which a 1 GB TV cannot spare.
 */
final class HeroArt {
    static final int W = 48, H = 27;
    private static final float SATURATION = 1.7f;

    private HeroArt() {
    }

    /** The softened artwork, about 5 KB; null when there is nothing to draw. */
    static Bitmap from(Drawable live) {
        if (live == null) return null;
        // Draw a private copy: changing the bounds of the drawable a tile shows would blank the tile.
        Drawable d = live.getConstantState() != null ? live.getConstantState().newDrawable().mutate() : live;
        Rect saved = new Rect(d.getBounds());
        Bitmap big = Bitmap.createBitmap(W * 4, H * 4, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(big);
        c.drawColor(Color.BLACK);
        d.setBounds(0, 0, big.getWidth(), big.getHeight());
        d.draw(c);
        d.setBounds(saved);
        // Halve twice: each filtered halving averages 2×2 pixels, where one 4× step would skip most of them.
        Bitmap half = Bitmap.createScaledBitmap(big, W * 2, H * 2, true);
        big.recycle();
        Bitmap small = Bitmap.createScaledBitmap(half, W, H, true);
        half.recycle();

        int[] px = new int[W * H];
        int[] scratch = new int[px.length];
        small.getPixels(px, 0, W, 0, 0, W, H);
        saturate(px);
        // Three box passes approximate a gaussian, so the stretched image shows no seams between pixels.
        for (int pass = 0; pass < 3; pass++) {
            boxBlur(px, scratch, H, W, 1, W);
            boxBlur(scratch, px, W, H, W, 1);
        }
        Bitmap out = small.isMutable() ? small : small.copy(Bitmap.Config.ARGB_8888, true);
        if (out != small) small.recycle();
        out.setPixels(px, 0, W, 0, 0, W, H);
        return out;
    }

    private static void saturate(int[] px) {
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int r = Color.red(p), g = Color.green(p), b = Color.blue(p);
            float lum = 0.2126f * r + 0.7152f * g + 0.0722f * b;
            px[i] = Color.rgb(clamp(lum + (r - lum) * SATURATION), clamp(lum + (g - lum) * SATURATION),
                    clamp(lum + (b - lum) * SATURATION));
        }
    }

    private static int clamp(float v) {
        return v < 0 ? 0 : v > 255 ? 255 : Math.round(v);
    }

    /** Five-pixel box along each row or column. Slide the sum by one pixel and repeat the edge at either end. */
    private static void boxBlur(int[] src, int[] dst, int lines, int length, int stride, int lineStep) {
        for (int line = 0; line < lines; line++) {
            int base = line * lineStep;
            int first = src[base];
            int second = src[base + stride];
            int third = src[base + 2 * stride];
            int r = 3 * Color.red(first) + Color.red(second) + Color.red(third);
            int g = 3 * Color.green(first) + Color.green(second) + Color.green(third);
            int b = 3 * Color.blue(first) + Color.blue(second) + Color.blue(third);
            dst[base] = Color.rgb(r / 5, g / 5, b / 5);
            for (int i = 1; i < length; i++) {
                int leaving = src[base + Math.max(0, i - 3) * stride];
                int entering = src[base + Math.min(length - 1, i + 2) * stride];
                r += Color.red(entering) - Color.red(leaving);
                g += Color.green(entering) - Color.green(leaving);
                b += Color.blue(entering) - Color.blue(leaving);
                dst[base + i * stride] = Color.rgb(r / 5, g / 5, b / 5);
            }
        }
    }
}
