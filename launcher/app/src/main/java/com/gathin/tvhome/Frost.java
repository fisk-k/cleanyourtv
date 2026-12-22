package com.gathin.tvhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;
import android.view.Window;

import java.lang.ref.WeakReference;

/**
 * What liquid glass (LiquidGlass) shows of the screen behind it: one tiny picture, blurred once as a menu opens and then
 * stretched over it. Nothing is blurred while anything moves, which these TVs' GPUs could not keep up with.
 */
final class Frost {
    static final int WIDTH = 160, HEIGHT = 90;
    private static final int RADIUS = 5;

    /** Home's window while Home is on screen: what the quick panel opens over, in an activity of its own. */
    private static WeakReference<Window> home = new WeakReference<>(null);

    /** Drops in behind the glass once the picture is there. */
    interface Ready {
        void with(int[] blurred);
    }

    private static Handler worker;

    private Frost() {
    }

    /** Runs {@code work} on the one thread all glass is made on, which exists from the first piece on. */
    static synchronized void later(Runnable work) {
        worker().post(work);
    }

    private static synchronized Handler worker() {
        if (worker == null) {
            HandlerThread thread = new HandlerThread("glass");
            thread.start();
            worker = new Handler(thread.getLooper());
        }
        return worker;
    }

    static void homeShown(Window window) {
        home = new WeakReference<>(window);
    }

    /** Home's window, or null while another app is on screen. */
    static Window home() {
        return home.get();
    }

    /** Copies what {@code window} shows right now; {@code ready} runs on the main thread, or not at all if it cannot be read. */
    static void of(Window window, Ready ready) {
        View decor = window == null ? null : window.peekDecorView();
        if (decor == null || !decor.isAttachedToWindow() || decor.getWidth() == 0) return;
        Bitmap small = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(window, small, result -> {
                if (result != PixelCopy.SUCCESS) return;
                int[] blurred = blur(small);
                new Handler(Looper.getMainLooper()).post(() -> ready.with(blurred));
            }, worker());
        } catch (IllegalArgumentException noSurface) {
            // Not drawn yet or already gone: the glass keeps its plain tint.
        }
    }

    /** A picture as the screen shows it, filling {@code screenW} by {@code screenH} of its middle. */
    static int[] of(Bitmap picture, int screenW, int screenH) {
        Bitmap small = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        int w = picture.getWidth(), h = picture.getHeight();
        float scale = Math.min(w / (float) screenW, h / (float) screenH);
        int cw = Math.round(screenW * scale), ch = Math.round(screenH * scale);
        Rect from = new Rect((w - cw) / 2, (h - ch) / 2, (w + cw) / 2, (h + ch) / 2);
        new Canvas(small).drawBitmap(picture, from, new Rect(0, 0, WIDTH, HEIGHT), new Paint(Paint.FILTER_BITMAP_FLAG));
        return blur(small);
    }

    /** Three box blurs, close to a Gaussian, with the colours made a little richer and the brightest held back for the text. */
    private static int[] blur(Bitmap picture) {
        int w = picture.getWidth(), h = picture.getHeight();
        int[] a = new int[w * h], b = new int[w * h];
        picture.getPixels(a, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            box(a, b, w, h);   // along the rows, turned a quarter
            box(b, a, h, w);   // and back
        }
        for (int i = 0; i < a.length; i++) a[i] = tone(a[i]);
        picture.recycle();
        return a;
    }

    /** One box blur along each row of {@code in}, written as the columns of {@code out}. */
    static void box(int[] in, int[] out, int w, int h) {
        int size = 2 * RADIUS + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w, r = 0, g = 0, b = 0;
            for (int i = -RADIUS; i <= RADIUS; i++) {
                int p = in[row + Math.max(0, Math.min(w - 1, i))];
                r += p >> 16 & 0xFF;
                g += p >> 8 & 0xFF;
                b += p & 0xFF;
            }
            for (int x = 0; x < w; x++) {
                out[x * h + y] = 0xFF000000 | r / size << 16 | g / size << 8 | b / size;
                int add = in[row + Math.min(w - 1, x + RADIUS + 1)], drop = in[row + Math.max(0, x - RADIUS)];
                r += (add >> 16 & 0xFF) - (drop >> 16 & 0xFF);
                g += (add >> 8 & 0xFF) - (drop >> 8 & 0xFF);
                b += (add & 0xFF) - (drop & 0xFF);
            }
        }
    }

    /** More saturated, and white no brighter than about two thirds. */
    static int tone(int argb) {
        int r = argb >> 16 & 0xFF, g = argb >> 8 & 0xFF, b = argb & 0xFF;
        float grey = 0.3f * r + 0.59f * g + 0.11f * b, hold = 1f - 0.34f * grey / 255f;
        return 0xFF000000 | channel(r, grey, hold) << 16 | channel(g, grey, hold) << 8 | channel(b, grey, hold);
    }

    private static int channel(int value, float grey, float hold) {
        return Math.max(0, Math.min(255, Math.round((grey + (value - grey) * 1.4f) * hold)));
    }
}
