package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** home_weather: the sky, the temperature and the next rain, under the clock. It takes no focus. */
final class WeatherLine {
    private final Activity home;
    private final boolean moves;
    private final String clockFormat;
    private final float dp;
    private final LinearLayout line;
    private final ImageView icon;
    private final TextView degrees, words;

    WeatherLine(Activity home, ViewGroup parent, String clockFormat, boolean moves) {
        this.home = home;
        this.clockFormat = clockFormat;
        this.moves = moves;
        dp = home.getResources().getDisplayMetrics().density;
        line = new LinearLayout(home);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setVisibility(View.GONE);
        icon = new ImageView(home);
        line.addView(icon, new LinearLayout.LayoutParams(Math.round(25 * dp), Math.round(25 * dp)));
        degrees = NowLine.text(home, 18, 0xFFFFFFFF, R.string.font_medium);
        words = NowLine.text(home, 15, 0xD9E3EEF7, R.string.font_regular);
        add(degrees, 8);
        add(words, 9);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(Math.round(30 * dp));   // from what is playing, when something is
        parent.addView(line, 0, lp);
    }

    /** The icon over a dark one of itself, as the words beside it have their shadow: a light picture would swallow it. */
    private Drawable shaded(int id) {
        Drawable shade = home.getDrawable(id).mutate();
        shade.setTint(0x66061018);
        LayerDrawable both = new LayerDrawable(new Drawable[] {shade, home.getDrawable(id)});
        int down = Math.round(1.5f * dp);
        both.setLayerInset(0, 0, down, 0, -down);
        return both;
    }

    private void add(View view, int after) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Math.round(after * dp));
        line.addView(view, lp);
    }

    /** @param weather null while there is nothing to say: no city, or no news of it */
    void show(Weather weather) {
        boolean was = line.getVisibility() == View.VISIBLE;
        line.setVisibility(weather == null ? View.GONE : View.VISIBLE);
        if (weather == null) return;
        icon.setImageDrawable(shaded(Weather.icon(weather.code, weather.day)));
        degrees.setText(home.getString(R.string.sky_degrees, weather.degrees));
        String said = home.getString(Weather.words(weather.code));
        if (weather.nextCode != 0 && weather.nextAt > System.currentTimeMillis()) {
            CharSequence hour = DateFormat.format(ClockFormat.is24(home, clockFormat) ? "HH:mm" : "h a", weather.nextAt);
            said += "  \u00B7  " + home.getString(Weather.soon(weather.nextCode), hour);
        }
        words.setText(said);
        if (!was && moves && ((View) line.getParent()).getAlpha() > 0f) Fluid.enter(line, -24 * dp, 0f, 0);
    }
}
