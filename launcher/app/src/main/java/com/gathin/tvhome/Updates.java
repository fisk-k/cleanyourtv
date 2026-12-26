package com.gathin.tvhome;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

/**
 * Whether the MyGlass updates add-on knows of a newer version. It is the one that looks, at most once a day, and that puts it
 * in: this launcher only asks it, while Home is on screen, and stays offline. The add-on says when it will look again, and
 * until then its answer is remembered, so that it takes no memory the rest of the time.
 */
final class Updates {
    private static final String PACKAGE = "io.github.fiskk.updates";
    private static final long HOUR_MS = 60 * 60_000L, DAY_MS = 24 * HOUR_MS;

    /** The new version's name; null when there is none, or it was put off. */
    private static String ready;

    private Updates() {
    }

    /** Whether the add-on is on this TV, made by whoever made this launcher. */
    static boolean there(Context ctx) {
        return ctx.getPackageManager().checkSignatures(ctx.getPackageName(), PACKAGE) == PackageManager.SIGNATURE_MATCH;
    }

    static String ready() {
        return ready;
    }

    /** Whether to ask now: when the add-on is to look again, and each time while a version waits, which may be in by now. */
    static boolean due(long now, long again, boolean waiting) {
        return waiting || now >= again || again - now > DAY_MS;   // the last, for a clock that was wrong and has been set right
    }

    /**
     * Tells what is known, and asks if it is time to; {@code then} runs each time, on the main thread.
     *
     * @param online whether the TV reaches the internet: as it is turned on it does not yet, and the add-on would look in vain
     */
    static void look(Context context, boolean online, Runnable then) {
        Context ctx = context.getApplicationContext();
        SharedPreferences said = said(ctx);
        long now = System.currentTimeMillis();
        boolean there = there(ctx);
        ready = there ? said.getString("ready", null) : null;
        then.run();
        if (!there || !online || !due(now, said.getLong("again", 0), ready != null)) return;
        said.edit().putLong("again", now + HOUR_MS).apply();
        new Thread(() -> {
            String version = null;
            long next = now + HOUR_MS;
            try (Cursor c = ctx.getContentResolver().query(Uri.parse("content://" + PACKAGE + "/state"), null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    version = c.getString(0);
                    next = c.getLong(1);
                }
            } catch (RuntimeException gone) {
                // Taken off the TV just now.
            }
            String answer = version;
            said.edit().putString("ready", answer).putLong("again", next).apply();
            new Handler(Looper.getMainLooper()).post(() -> {
                ready = answer;
                then.run();
            });
        }, "updates").start();
    }

    private static SharedPreferences said(Context ctx) {
        return ctx.getSharedPreferences("updates", Context.MODE_PRIVATE);
    }

    /** The add-on's own screen. What it said is forgotten, and asked again after it. */
    static Intent screen(Context context) {
        said(context).edit().clear().apply();
        return new Intent("com.gathin.tvhome.action.UPDATES").setPackage(PACKAGE);
    }
}
