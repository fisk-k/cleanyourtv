package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Whether the MyGlass updates add-on knows of a newer version. It is the one that looks, at most once a day, and that puts it
 * in: this launcher only asks it, while Home is on screen, and stays offline.
 */
final class Updates {
    private static final String PACKAGE = "io.github.fiskk.updates";
    private static final long ASK_MS = 60 * 60_000;

    /** The new version's name; null when there is none, or it was put off. */
    private static String ready;
    private static long asked;

    private Updates() {
    }

    /** Whether the add-on is on this TV, made by whoever made this launcher. */
    static boolean there(Context ctx) {
        return ctx.getPackageManager().checkSignatures(ctx.getPackageName(), PACKAGE) == PackageManager.SIGNATURE_MATCH;
    }

    static String ready() {
        return ready;
    }

    /** Asks, unless it was asked a short while ago; {@code then} runs on the main thread, after any answer. */
    static void look(Context context, Runnable then) {
        Context ctx = context.getApplicationContext();
        long now = SystemClock.elapsedRealtime();
        boolean there = there(ctx);
        if (!there) {
            ready = null;
            asked = 0;   // it may be put on the TV at any moment
        }
        if (!there || asked != 0 && now - asked < ASK_MS) {
            then.run();
            return;
        }
        asked = now;
        new Thread(() -> {
            String version = null;
            try (Cursor c = ctx.getContentResolver().query(Uri.parse("content://" + PACKAGE + "/state"), null, null, null, null)) {
                if (c != null && c.moveToFirst()) version = c.getString(0);
            } catch (RuntimeException gone) {
                // Taken off the TV just now.
            }
            String answer = version;
            new Handler(Looper.getMainLooper()).post(() -> {
                ready = answer;
                then.run();
            });
        }, "updates").start();
    }

    /** The add-on's own screen. What it knew is asked again after it. */
    static Intent screen() {
        asked = 0;
        return new Intent("com.gathin.tvhome.action.UPDATES").setPackage(PACKAGE);
    }
}
