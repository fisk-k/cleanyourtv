package io.github.shiruiliu.floatingclock;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Shader;

/**
 * What stands in front of the clock: the mountains, or the Earth, of a picture whose theme says where its horizon is. The
 * clock is drawn between the sky and this, and comes out from behind it.
 */
final class Horizon {
    /** A digit's own height, as a part of the clock's letter size. */
    static final float DIGIT = 0.72f;
    /** How much of the digits is hidden, on the whole, and at most of one of them, while they are at rest. */
    private static final float HIDDEN = 0.2f, MOST = 0.45f;
    private static final float HIGHEST = 0.2f, LOWEST = 0.66f;

    final Bitmap front;
    /** Where the front begins, in pixels from the top of the screen. */
    final int top;
    /** The middle of the clock's digits over this horizon, likewise. */
    final float middle;

    private Horizon(Bitmap front, int top, float middle) {
        this.front = front;
        this.top = top;
        this.middle = middle;
    }

    /**
     * The horizon as a theme writes it: from left to right, how far down it is, two digits of base 36 for each place, 1295
     * being the foot of the picture. Null for what is not one.
     */
    static float[] read(String said) {
        if (said == null || said.length() < 8 || said.length() % 2 != 0) return null;
        float[] out = new float[said.length() / 2];
        try {
            for (int i = 0; i < out.length; i++) out[i] = Integer.parseInt(said.substring(2 * i, 2 * i + 2), 36) / 1295f;
        } catch (NumberFormatException other) {
            return null;
        }
        return out;
    }

    /** The same on a screen that the picture covers from its middle: one height in pixels for every column. */
    static float[] onScreen(float[] horizon, int pictureWide, int pictureHigh, int wide, int high) {
        float[] out = new float[wide];
        float left = (pictureWide - wide) / 2f, above = (pictureHigh - high) / 2f;
        for (int x = 0; x < wide; x++) {
            float at = Math.max(0f, Math.min(1f, (x + left) / (pictureWide - 1f))) * (horizon.length - 1);
            int i = Math.min(horizon.length - 2, (int) at);
            out[x] = (horizon[i] + (horizon[i + 1] - horizon[i]) * (at - i)) * pictureHigh - above;
        }
        return out;
    }

    /**
     * Where the middle of the digits goes so that about a fifth of them is behind the horizon, and nowhere so much that the
     * hour cannot be read.
     *
     * @param from the columns that the digits take up, to {@code to}, in {@code slots} equal places
     * @param tall how tall a digit is
     */
    static float middle(float[] line, int from, int to, int slots, float tall, int high) {
        float sum = 0f, least = Float.MAX_VALUE;
        for (int s = 0; s < slots; s++) {
            int a = from + (to - from) * s / slots, b = from + (to - from) * (s + 1) / slots;
            float part = 0f;
            for (int x = a; x < b; x++) part += line[Math.max(0, Math.min(line.length - 1, x))];
            part /= Math.max(1, b - a);
            sum += part;
            least = Math.min(least, part);
        }
        float middle = Math.min(sum / slots - (0.5f - HIDDEN) * tall, least - (0.5f - MOST) * tall);
        return Math.max(HIGHEST * high, Math.min(LOWEST * high, middle));
    }

    /** @param shade how dark the picture is behind the clock, 0 to 255: its front is no lighter */
    static Horizon of(Bitmap picture, float[] horizon, int shade, int wide, int high, int from, int to, int slots, float tall) {
        float[] line = onScreen(horizon, picture.getWidth(), picture.getHeight(), wide, high);
        float highest = high;
        for (float y : line) highest = Math.min(highest, y);
        int top = Math.max(0, (int) highest - 4);
        if (top >= high) return null;
        Path ground = new Path();
        ground.moveTo(-8, high + 8);
        ground.lineTo(-8, line[0]);
        for (int x = 0; x < wide; x += 2) ground.lineTo(x, line[x]);
        ground.lineTo(wide + 8, line[wide - 1]);
        ground.lineTo(wide + 8, high + 8);
        ground.close();
        ground.offset(0, -top);
        Bitmap front = Bitmap.createBitmap(wide, high - top, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(front);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Matrix place = new Matrix();
        place.setTranslate((wide - picture.getWidth()) / 2, (high - picture.getHeight()) / 2 - top);   // whole pixels, as Gravity.CENTER puts the picture
        BitmapShader shader = new BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        shader.setLocalMatrix(place);
        paint.setShader(shader);
        paint.setMaskFilter(new BlurMaskFilter(1.6f, BlurMaskFilter.Blur.NORMAL));   // no cut edge against the digits
        canvas.drawPath(ground, paint);
        canvas.drawColor(shade << 24, PorterDuff.Mode.SRC_ATOP);
        return new Horizon(front, top, middle(line, from, to, slots, tall, high));
    }
}
