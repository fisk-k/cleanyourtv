package com.gathin.tvhome;

import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.UserManager;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/**
 * Starts this launcher's process after the firmware has killed it.
 *
 * A notification listener keeps its approval across a force stop, and the system binds it again
 * once the process is gone. That rebind is what brings Home back on TCL and Xiaomi. No notification
 * is read, but by the quick panel while it is open with {@code panel_notifications}; the same access lets
 * {@code now_playing} see what an app plays, and {@code app_content} remember it for that app's row (Played). Enable with
 * {@code cmd notification allow_listener com.gathin.tvhome/.GuardRevival}.
 */
public class GuardRevival extends NotificationListenerService {
    /** Connected by Android; null while it is not, or its access is off. */
    private static volatile GuardRevival running;
    /** Told on the main thread that a notification came or went: the quick panel, while it is open. */
    private static volatile Runnable watcher;
    private BroadcastReceiver unlocked;

    static void watch(Runnable onChange) {
        watcher = onChange;
    }

    /** The notifications worth a line in the quick panel, the newest first. */
    static List<StatusBarNotification> notices() {
        GuardRevival service = running;
        List<StatusBarNotification> out = new ArrayList<>();
        try {
            StatusBarNotification[] all = service == null ? null : service.getActiveNotifications();
            if (all == null) return out;
            for (StatusBarNotification one : all) {
                Notification n = one.getNotification();
                boolean media = n.extras.get(Notification.EXTRA_MEDIA_SESSION) != null;
                if (PanelNotices.shows(n.flags, media, PanelNotices.title(n))) out.add(one);
            }
        } catch (RuntimeException disconnected) {
            return out;
        }
        out.sort((a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        return out;
    }

    static void dismiss(String key) {
        GuardRevival service = running;
        if (service != null) service.cancelNotification(key);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification posted) {
        Runnable told = watcher;
        if (told != null) told.run();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification removed) {
        Runnable told = watcher;
        if (told != null) told.run();
    }

    @Override
    public void onListenerDisconnected() {
        running = null;
        Played.rest();
    }

    @Override
    public void onListenerConnected() {
        running = this;
        UserManager users = getSystemService(UserManager.class);
        if (users != null && !users.isUserUnlocked()) {
            if (unlocked != null) return;
            unlocked = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    stopWaiting();
                    ready();
                }
            };
            registerReceiver(unlocked, new IntentFilter(Intent.ACTION_USER_UNLOCKED));
            if (users.isUserUnlocked()) {
                stopWaiting();
                ready();
            }
            return;
        }
        ready();
    }

    private void ready() {
        GuardKeep.ensureHomeKey(this);
        Played.prepare(this);
    }

    private void stopWaiting() {
        if (unlocked == null) return;
        try {
            unregisterReceiver(unlocked);
        } catch (RuntimeException ignored) {
        }
        unlocked = null;
    }

    @Override
    public void onDestroy() {
        running = null;
        Played.rest();
        stopWaiting();
        super.onDestroy();
    }
}
