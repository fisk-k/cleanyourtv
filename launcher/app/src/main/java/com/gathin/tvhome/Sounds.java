package com.gathin.tvhome;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * nav_sounds: a short tick of glass as focus moves, heard from the side it moves to, and two rising notes as an app
 * opens. Both are worked out here the first time, so the launcher carries no sound files.
 */
final class Sounds {
    static final int RATE = 44_100;
    /** Two ticks closer than this are one: a key held down repeats about every 50 ms. */
    private static final long APART_MS = 55;
    /** Moves this close belong to a quick trip, which ticks more softly. */
    private static final long TRIP_MS = 180;
    /** Some 9 dB under a film's voices for the tick, which is heard often, and 3 dB under them for the notes. */
    private static final float TICK = 0.22f, NOTES = 0.2f;

    /** The whole launcher's; null while nav_sounds is off. Main thread only. */
    private static Sounds current;

    private final SoundPool pool;
    private volatile int tick, notes;
    private long last;

    private Sounds(Context app) {
        pool = new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        File folder = new File(app.getCacheDir(), "sounds");
        new Thread(() -> {
            try {
                tick = load(new File(folder, "tick-1.wav"), true);
                notes = load(new File(folder, "notes-1.wav"), false);
            } catch (IOException | RuntimeException e) {
                Log.w("TvHome.Sounds", "No sounds: " + e.getMessage());
            }
        }, "sounds").start();
    }

    /** Each of the launcher's screens says as it opens whether it is on. */
    static void turn(Context context, boolean on) {
        if (on == (current != null)) return;
        if (on) {
            current = new Sounds(context.getApplicationContext());
        } else {
            current.pool.release();
            current = null;
        }
    }

    /** Ticks as focus goes from one place of {@code screen} to another. */
    static void watch(View screen) {
        screen.getViewTreeObserver().addOnGlobalFocusChangeListener(Sounds::moved);
    }

    /** Focus that is only put somewhere, as a screen opens or closes, comes from nowhere and says nothing. */
    static void moved(View from, View to) {
        if (current == null || from == null || to == null || from == to || !from.isShown() || !to.isShown()) return;
        int[] at = new int[2];
        to.getLocationOnScreen(at);
        float middle = to.getResources().getDisplayMetrics().widthPixels / 2f;
        current.tick((at[0] + to.getWidth() / 2f - middle) / middle);
    }

    static void open() {
        if (current != null) current.pool.play(current.notes, NOTES, NOTES, 1, 0, 1f);
    }

    private void tick(float side) {
        long now = SystemClock.uptimeMillis(), since = now - last;
        if (since < APART_MS) return;
        last = now;
        float volume = since < TRIP_MS ? TICK * 0.55f : TICK;
        // A little higher to the right than to the left, as along a row of glasses.
        pool.play(tick, volume * left(side), volume * left(-side), 0, 0, 1f + 0.03f * Math.max(-1f, Math.min(1f, side)));
    }

    /** How much of a sound at {@code side}, -1 to 1, the left loudspeaker gives. */
    static float left(float side) {
        return 1f - 0.45f * Math.max(0f, Math.min(1f, side));
    }

    private int load(File file, boolean isTick) throws IOException {
        if (!file.isFile()) {
            File folder = file.getParentFile();
            if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("no folder");
            File part = new File(folder, file.getName() + ".part");
            try (FileOutputStream out = new FileOutputStream(part)) {
                out.write(wav(isTick ? tick() : notes()));
            }
            if (!part.renameTo(file)) throw new IOException("could not keep " + file.getName());
        }
        return pool.load(file.getPath(), 1);
    }

    /** 50 ms: two high partials that die at once over a lower one that gives the glass some weight. */
    static float[] tick() {
        float[] out = new float[RATE / 20];
        strike(out, 0, 1760f, 0.50f, 0.008f);
        strike(out, 0, 2637f, 0.22f, 0.005f);
        strike(out, 0, 587f, 0.34f, 0.011f);
        return out;
    }

    /** A fifth, one note after the other, each with a faint octave above it. */
    static float[] notes() {
        float[] out = new float[RATE * 32 / 100];
        for (int i = 0; i < 2; i++) {
            float pitch = i == 0 ? 880f : 1318.5f;
            strike(out, i * RATE * 6 / 100, pitch, 0.34f, 0.055f);
            strike(out, i * RATE * 6 / 100, pitch * 2, 0.09f, 0.03f);
        }
        return out;
    }

    /** Adds a tone that is there within a millisecond and a half and falls to a third every {@code fall} seconds. */
    private static void strike(float[] out, int from, float pitch, float loud, float fall) {
        float rise = 0.0015f * RATE;
        for (int i = from; i < out.length; i++) {
            int n = i - from;
            double tone = Math.sin(2 * Math.PI * pitch * n / RATE) * Math.exp(-n / (fall * RATE));
            // The end comes down to nothing too, or it would click.
            double edge = Math.min(1.0, Math.min(n / rise, (out.length - 1 - i) / rise));
            out[i] += (float) (tone * loud * edge);
        }
    }

    /** One channel of 16 bits, which every Android plays. */
    static byte[] wav(float[] samples) {
        int size = samples.length * 2;
        ByteBuffer out = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN);
        out.put(new byte[] {'R', 'I', 'F', 'F'}).putInt(36 + size).put(new byte[] {'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
        out.putInt(16).putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16);
        out.put(new byte[] {'d', 'a', 't', 'a'}).putInt(size);
        for (float s : samples) out.putShort((short) Math.round(Math.max(-1f, Math.min(1f, s)) * 32767));
        return out.array();
    }
}
