package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

/**
 * The quick panel's sleep timer. An ordinary app cannot put Android to sleep, so it runs inside HomeKeyService, whose
 * "lock screen" global action does it (Android 9 and later). Nothing is registered or queued while it is off, and
 * switching the TV off by hand cancels it, so it never fires after the next power-on.
 */
final class SleepTimer extends BroadcastReceiver {
    private static final int[] CHOICES = {0, 15, 30, 60, 90, 120};
    static final long MINUTE_MS = 60_000L;

    private final AccessibilityService service;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int minutes;
    private long end;

    SleepTimer(AccessibilityService service) {
        this.service = service;
    }

    /** The choice after this one, back to off (0) after the longest. */
    static int next(int minutes) {
        for (int choice : CHOICES) if (choice > minutes) return choice;
        return 0;
    }

    /** Whole minutes to show, rounded up: a timer just set to 15 says 15, and never 0 while it runs. */
    static int minutesLeft(long end, long now) {
        return (int) Math.max(1, (end - now + MINUTE_MS - 1) / MINUTE_MS);
    }

    /** Minutes left, or 0 when off. */
    int left() {
        return minutes == 0 ? 0 : minutesLeft(end, SystemClock.elapsedRealtime());
    }

    void cycle() {
        int choice = next(minutes);
        cancel();
        if (choice == 0) return;
        minutes = choice;
        long ms = choice * MINUTE_MS;
        end = SystemClock.elapsedRealtime() + ms;
        service.registerReceiver(this, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        handler.postDelayed(() -> Toast.makeText(service, R.string.quick_timer_soon, Toast.LENGTH_LONG).show(),
                ms - MINUTE_MS);
        handler.postDelayed(() -> {
            cancel();
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN);
        }, ms);
    }

    void cancel() {
        if (minutes == 0) return;
        minutes = 0;
        handler.removeCallbacksAndMessages(null);
        service.unregisterReceiver(this);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        cancel();
    }
}
