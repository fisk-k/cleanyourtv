package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

/**
 * wallpaper_tint: turns the pale blue that cool_glass is drawn in towards the main colour of the picture behind it. It is
 * one turn of the colour wheel for every tone of the glass, so they keep their lightness and go on belonging together. A
 * picture with hardly any colour leaves the glass as it is.
 */
final class Tone {
    /** The size a picture is looked at in. */
    static final int WIDTH = 32, HEIGHT = 18;
    private static final int BINS = 24;
    /** A picture with less colour than this counts as grey. */
    private static final float LEAST = 0.12f;
    /** The glass's rim, which the turn is measured on. */
    private static final int OWN = 0xFFCFE6F7;

    /** The tone in force; null for the glass's own blue. */
    private static volatile Tone now;

    /** Three rows that make the new red, green and blue out of the old ones. */
    private final float[] turn;

    private Tone(float[] turn) {
        this.turn = turn;
    }

    static void use(Tone tone) {
        now = tone;
    }

    static Tone inForce() {
        return now;
    }

    /** One of the glass's colours, as the picture on Home has it. */
    static int of(int argb) {
        Tone tone = now;
        return tone == null ? argb : turned(tone.turn, argb);
    }

    static int[] of(int[] colors) {
        int[] out = new int[colors.length];
        for (int i = 0; i < out.length; i++) out[i] = of(colors[i]);
        return out;
    }

    /** The same turn for the glass that resources draw; null while there is none. */
    static ColorFilter filter() {
        Tone tone = now;
        if (tone == null) return null;
        float[] t = tone.turn;
        return new ColorMatrixColorFilter(new float[] {
                t[0], t[1], t[2], 0, 0, t[3], t[4], t[5], 0, 0, t[6], t[7], t[8], 0, 0, 0, 0, 0, 1, 0});
    }

    /** Gives a view's own glass the tone in force. Panels and lists read theirs as they are drawn. */
    static void wash(View view) {
        Drawable glass = view.getBackground();
        if (glass != null && !(glass instanceof LiquidGlass) && !(glass instanceof Glider)) {
            glass.mutate().setColorFilter(filter());
        }
    }

    /** {@link #wash} for everything in {@code group} but {@code not}. */
    static void washAll(ViewGroup group, View not) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == not) continue;
            wash(child);
            if (child instanceof ViewGroup) washAll((ViewGroup) child, not);
        }
    }

    /** Draws everything in {@code view} again: switches, lists and panes read the tone as they are drawn. */
    static void redraw(View view) {
        view.invalidate();
        if (!(view instanceof ViewGroup)) return;
        for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) redraw(((ViewGroup) view).getChildAt(i));
    }

    /** A picture's tone; null for one that is nearly grey. */
    static Tone read(Bitmap picture) {
        Bitmap small = Bitmap.createScaledBitmap(picture, WIDTH, HEIGHT, true);
        int[] pixels = new int[WIDTH * HEIGHT];
        small.getPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
        if (small != picture) small.recycle();
        return from(main(pixels));
    }

    /** @param main as {@link #main(int[])} gives it */
    static Tone from(float[] main) {
        if (main[1] < LEAST) return null;
        int best = 0;
        float nearest = 360f;
        for (int degrees = 0; degrees < 360; degrees += 3) {
            float off = Math.abs((hue(turned(matrix(degrees, 1f), OWN)) - main[0] + 540f) % 360f - 180f);
            if (off < nearest) {
                nearest = off;
                best = degrees;
            }
        }
        return new Tone(matrix(best, 0.8f + 0.9f * main[1]));
    }

    /** The hue that covers most of a picture, bright and saturated places counting more, and how strong it is, 0 to 1. */
    static float[] main(int[] pixels) {
        float[] weight = new float[BINS], x = new float[BINS], y = new float[BINS];
        for (int p : pixels) {
            int r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF, max = Math.max(r, Math.max(g, b));
            float value = max / 255f, saturation = max == 0 ? 0f : (max - Math.min(r, Math.min(g, b))) / (float) max;
            if (saturation < 0.18f || value < 0.14f) continue;
            float hue = hue(p), w = saturation * value;
            int bin = (int) (hue / 360f * BINS) % BINS;
            weight[bin] += w;
            x[bin] += (float) Math.cos(Math.toRadians(hue)) * w;
            y[bin] += (float) Math.sin(Math.toRadians(hue)) * w;
        }
        int best = 0;
        float most = -1f;
        for (int i = 0; i < BINS; i++) {
            float near = weight[i] + 0.5f * (weight[(i + BINS - 1) % BINS] + weight[(i + 1) % BINS]);
            if (near > most) {
                most = near;
                best = i;
            }
        }
        float sumX = 0f, sumY = 0f;
        for (int i = best + BINS - 1; i <= best + BINS + 1; i++) {
            sumX += x[i % BINS];
            sumY += y[i % BINS];
        }
        float hue = (float) Math.toDegrees(Math.atan2(sumY, sumX));
        return new float[] {(hue + 360f) % 360f, Math.min(1f, most / pixels.length / 0.10f)};
    }

    /** 0 to 360; 0 for a grey. */
    static float hue(int argb) {
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        int max = Math.max(r, Math.max(g, b)), span = max - Math.min(r, Math.min(g, b));
        if (span == 0) return 0f;
        float sixth = max == r ? (g - b) / (float) span : max == g ? 2f + (b - r) / (float) span : 4f + (r - g) / (float) span;
        return (sixth * 60f + 360f) % 360f;
    }

    /** A turn of the colour wheel that keeps each colour's lightness, after making it {@code richer} times as saturated. */
    private static float[] matrix(float degrees, float richer) {
        float c = (float) Math.cos(Math.toRadians(degrees)), s = (float) Math.sin(Math.toRadians(degrees));
        float[] turn = {
                .213f + c * .787f - s * .213f, .715f - c * .715f - s * .715f, .072f - c * .072f + s * .928f,
                .213f - c * .213f + s * .143f, .715f + c * .285f + s * .140f, .072f - c * .072f - s * .283f,
                .213f - c * .213f - s * .787f, .715f - c * .715f + s * .715f, .072f + c * .928f + s * .072f};
        float[] light = {.213f, .715f, .072f}, out = new float[9];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                for (int n = 0; n < 3; n++) out[i * 3 + j] += (light[n] * (1f - richer) + (n == i ? richer : 0f)) * turn[n * 3 + j];
            }
        }
        return out;
    }

    private static int turned(float[] m, int argb) {
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF, out = argb & 0xFF000000;
        for (int i = 0; i < 3; i++) {
            int value = Math.round(m[i * 3] * r + m[i * 3 + 1] * g + m[i * 3 + 2] * b);
            out |= Math.max(0, Math.min(255, value)) << (16 - 8 * i);
        }
        return out;
    }
}
