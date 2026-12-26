package com.gathin.tvhome;

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.service.notification.StatusBarNotification;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** panel_notifications: the TV's notifications as a page of the quick panel. They are read as the page opens, and kept nowhere. */
final class PanelNotices {
    private PanelNotices() {
    }

    /**
     * What Android shows because something is running, the summary over a group and an app's playback controls are no news;
     * the last have a card of their own (NowPlaying).
     */
    static boolean shows(int flags, boolean media, CharSequence title) {
        int noNews = Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE | Notification.FLAG_GROUP_SUMMARY;
        return (flags & noNews) == 0 && !media && title != null && title.toString().trim().length() > 0;
    }

    /** What a notification says first: its title, or its text when it has none. */
    static CharSequence title(Notification n) {
        CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        return title != null && title.length() > 0 ? title : n.extras.getCharSequence(Notification.EXTRA_TEXT);
    }

    /**
     * One row for each: OK opens it, holding OK takes it away.
     *
     * @param opened runs once one has been opened
     */
    static void fill(LinearLayout list, List<StatusBarNotification> notices, Runnable opened) {
        Context context = list.getContext();
        for (StatusBarNotification notice : notices) {
            Notification n = notice.getNotification();
            View row = LayoutInflater.from(context).inflate(R.layout.item_notice, list, false);
            CharSequence title = title(n), text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            ((TextView) row.findViewById(R.id.noticeTitle)).setText(title);
            TextView more = row.findViewById(R.id.noticeText);
            if (text == null || text.length() == 0 || text.equals(title)) more.setVisibility(View.GONE);
            else more.setText(text);
            long now = System.currentTimeMillis();   // "0 min. ago" reads worse than one
            ((TextView) row.findViewById(R.id.noticeWhen)).setText(DateUtils.getRelativeTimeSpanString(
                    Math.min(notice.getPostTime(), now - DateUtils.MINUTE_IN_MILLIS), now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_ALL));
            try {
                ((ImageView) row.findViewById(R.id.noticeIcon)).setImageDrawable(context.getPackageManager().getApplicationIcon(notice.getPackageName()));
            } catch (PackageManager.NameNotFoundException gone) {
                row.findViewById(R.id.noticeIcon).setVisibility(View.INVISIBLE);
            }
            row.setOnClickListener(v -> {
                if (!open(context, n.contentIntent)) return;
                if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0) GuardRevival.dismiss(notice.getKey());
                opened.run();
            });
            row.setOnLongClickListener(v -> {
                GuardRevival.dismiss(notice.getKey());
                return true;
            });
            list.addView(row);
        }
    }

    private static boolean open(Context context, PendingIntent target) {
        if (target == null) return false;
        ActivityOptions options = ActivityOptions.makeBasic();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
        }
        try {
            target.send(context, 0, null, null, null, null, options.toBundle());
            return true;
        } catch (PendingIntent.CanceledException gone) {
            return false;
        }
    }
}
