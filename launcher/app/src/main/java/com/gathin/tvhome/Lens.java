package com.gathin.tvhome;

import android.graphics.Bitmap;

/**
 * Works out one piece of LiquidGlass, pixel by pixel and at a third of its size (everything in it is soft): the picture
 * behind, tinted for the text in the middle, bent outwards and clearer towards the edge as through a rounded rim, with
 * the light that rim catches from the top left and passes on to the opposite corner.
 */
final class Lens {
    private static final int STEP = 3;
    /** How far in from the edge the rim's curve reaches, and how far out it looks, in dp. */
    private static final float RIM = 17f, BEND = 74f;

    private final int[] frost;
    private final float screenW, screenH, left, top, width, height, radius, dp;

    Lens(int[] frost, float screenW, float screenH, float left, float top, float width, float height, float radius, float dp) {
        this.frost = frost;
        this.screenW = screenW;
        this.screenH = screenH;
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = height;
        this.radius = radius;
        this.dp = dp;
    }

    Bitmap work() {
        int w = Math.max(1, Math.round(width / STEP)), h = Math.max(1, Math.round(height / STEP));
        return Bitmap.createBitmap(pixels(w, h), w, h, Bitmap.Config.ARGB_8888);
    }

    int[] pixels(int w, int h) {
        int[] out = new int[w * h];
        // The glass's own slate, near black and light, or the wallpaper's (Tone).
        int slate = Tone.of(0xFF1E3248), foot = Tone.of(0xFF0B1423), bright = Tone.of(0xFFEAF6FF);
        float halfW = width / 2, halfH = height / 2, rim = Math.min(RIM * dp, Math.min(halfW, halfH) * 0.8f), bend = BEND * dp;
        for (int j = 0; j < h; j++) {
            float y = (j + 0.5f) * height / h - halfH;
            float down = (j + 0.5f) / h;
            for (int i = 0; i < w; i++) {
                float x = (i + 0.5f) * width / w - halfW;
                // Distance to the rounded edge and the way out to it.
                float qx = Math.abs(x) - halfW + radius, qy = Math.abs(y) - halfH + radius;
                float nx, ny, depth;
                if (qx > 0 && qy > 0) {
                    float far = (float) Math.sqrt(qx * qx + qy * qy);
                    depth = radius - far;
                    nx = qx / far;
                    ny = qy / far;
                } else if (qx > qy) {
                    depth = radius - qx;
                    nx = 1f;
                    ny = 0f;
                } else {
                    depth = radius - qy;
                    nx = 0f;
                    ny = 1f;
                }
                if (x < 0) nx = -nx;
                if (y < 0) ny = -ny;
                float t = 1f - Math.max(0f, Math.min(1f, depth / rim));
                float curve = t * t * (3f - 2f * t);
                float push = bend * curve * curve;
                int behind = sample(left + halfW + x + nx * push, top + halfH + y + ny * push);
                // The tint: from slate at the top to near black at the foot, thinner under the rim.
                float over = Fluid.mix(0.55f, 0.72f, down) * (1f - 0.5f * curve);
                int shade = SwitchDrawable.blend(slate, foot, down);
                int p = SwitchDrawable.blend(behind, shade, over);
                float facing = -(nx * 0.55f + ny * 0.83f);
                float light = curve * t * (facing > 0 ? 0.30f * facing * facing : 0.16f * facing * facing) + 0.035f * (1f - down);
                p = SwitchDrawable.blend(p, bright, light);
                out[j * w + i] = 0xFF000000 | p & 0xFFFFFF;
            }
        }
        return out;
    }

    /** The picture at a place on the screen, between its pixels; past the screen's edge it is mirrored. */
    private int sample(float x, float y) {
        float u = Math.max(0f, Math.min(Frost.WIDTH - 1.001f, mirror(x / screenW) * Frost.WIDTH - 0.5f));
        float v = Math.max(0f, Math.min(Frost.HEIGHT - 1.001f, mirror(y / screenH) * Frost.HEIGHT - 0.5f));
        int i = (int) u, j = (int) v, at = j * Frost.WIDTH + i;
        float fx = u - i, fy = v - j;
        return SwitchDrawable.blend(SwitchDrawable.blend(frost[at], frost[at + 1], fx),
                SwitchDrawable.blend(frost[at + Frost.WIDTH], frost[at + Frost.WIDTH + 1], fx), fy);
    }

    private static float mirror(float t) {
        return t < 0f ? -t : t > 1f ? 2f - t : t;
    }
}
