package com.gathin.tvhome;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** now_playing on Home: the cover, the song and who plays it, under the clock and only while it plays. It takes no focus. */
final class NowLine {
    private final Activity home;
    private final boolean moves;
    private final float dp;
    private final LinearLayout line;
    private final ImageView art;
    private final TextView title, by;

    NowLine(Activity home, ViewGroup parent, boolean moves) {
        this.home = home;
        this.moves = moves;
        dp = home.getResources().getDisplayMetrics().density;
        line = new LinearLayout(home);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setVisibility(View.GONE);
        line.setFocusable(false);
        art = new ImageView(home);
        round(art, 9 * dp);
        line.addView(art, new LinearLayout.LayoutParams(Math.round(40 * dp), Math.round(40 * dp)));
        LinearLayout words = new LinearLayout(home);
        words.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Math.round(12 * dp));
        line.addView(words, lp);
        title = text(home, 15, 0xFFFFFFFF, R.string.font_medium);
        by = text(home, 13, 0xD9E3EEF7, R.string.font_regular);
        words.addView(title);
        words.addView(by);
        parent.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    void show(NowPlaying.Track track) {
        boolean on = track != null && track.playing;
        if (on) {
            title.setText(track.title);
            by.setText(track.by);
            by.setVisibility(track.by == null ? View.GONE : View.VISIBLE);
            cover(home, art, track, 6 * dp);
        }
        if (on == (line.getVisibility() == View.VISIBLE)) return;
        line.setVisibility(on ? View.VISIBLE : View.GONE);
        if (!on) art.setImageDrawable(null);
        else if (moves && ((View) line.getParent()).getAlpha() > 0f) Fluid.enter(line, -24 * dp, 0f, 0);
    }

    /** The cover, or the app's icon in its place. */
    static void cover(Activity activity, ImageView art, NowPlaying.Track track, float room) {
        if (track.art != null) {
            art.setPadding(0, 0, 0, 0);
            art.setBackground(null);
            art.setImageBitmap(track.art);
            return;
        }
        Drawable icon;
        try {
            icon = activity.getPackageManager().getApplicationIcon(track.app);
        } catch (PackageManager.NameNotFoundException gone) {
            icon = null;
        }
        int around = Math.round(room);
        art.setPadding(around, around, around, around);
        art.setBackgroundColor(Tone.of(0x33CFE6F7));
        art.setImageDrawable(icon);
    }

    static void round(View view, float radius) {
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        view.setClipToOutline(true);
    }

    /** One of the texts under the clock, legible over any picture. */
    static TextView text(Activity home, int size, int color, int font) {
        float dp = home.getResources().getDisplayMetrics().density;
        TextView view = new TextView(home);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(UiFont.get(home, font));
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setMaxWidth(Math.round(380 * dp));
        view.setShadowLayer(8 * dp, 0, dp, 0x99061018);
        return view;
    }
}
