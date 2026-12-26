package io.github.shiruiliu.floatingclock;

import android.animation.ArgbEvaluator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.TransitionDrawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Full-screen floating digital clock (HH : MM . S1 S2) over a slow subtle ambient glow:
 * - First five digits and separators float organically in place with staggered offsets and
 *   independent slow bobbing/tilt; across a carry (+/- 1.6 s) the outgoing digit drifts slowly
 *   upward while the incoming digit floats up from below.
 * - Only the last second digit flows continuously upward as a swaying, fading stream.
 * - Behind it, Home's own wallpaper when the launcher offers one (HomeFeed), and Home's 12- or 24-hour format.
 * - Draws about 30 times a second: the motion is slow, and a TV with 1 GB of RAM has a slow GPU.
 * - Uses hardware Canvas translation + SUBPIXEL_TEXT_FLAG | LINEAR_TEXT_FLAG + HINTING_OFF
 *   for jitter-free motion, plus slow continuous Lissajous burn-in drift.
 */
final class FloatingClockView extends View {

    private static final String GLYPHS = "0123456789:.";
    static final float CARRY_HALF_SEC = 1.6f;
    /** Under two 60 Hz frames (33.3 ms), so ordinary jitter does not turn every second frame into every third. */
    private static final long FRAME_NS = 30_000_000L;
    private static final int CROSSFADE_MS = 1200;
    /** A picture asked for with the remote comes in sooner than one whose turn it is. */
    private static final int ASKED_MS = 450;
    private static final int NAME_MS = 3_500, NAME_FADE_MS = 350;
    private static final int REMEMBERED = 30;
    /** How often Home is asked what plays. */
    private static final int ASK_MS = 5_000;
    private static final int PLAYING_FADE_MS = 600;
    /** How often Home is asked for the weather, which it does not look up every time. */
    private static final int WEATHER_MS = 10 * 60_000;

    /** Subtle low-brightness ambient glow palette cycled smoothly over time. */
    private static final int[] PALETTE = {0x2B5CFF, 0x00A39A, 0x8A3FFC, 0xE0661B, 0xD6336C};
    private static final float GLOW_CYCLE_SEC = 60f;

    // Independent slow periods (rad/s) and staggered resting poses per glyph slot.
    private static final float[] FREQ_Y = {0.72f, 0.86f, 0.64f, 0.91f, 0.78f, 0.69f, 0.83f};
    private static final float[] FREQ_X = {0.48f, 0.57f, 0.43f, 0.53f, 0.61f, 0.49f, 0.55f};
    private static final float[] FREQ_R = {0.37f, 0.44f, 0.33f, 0.47f, 0.39f, 0.35f, 0.42f};
    private static final float[] PHASE  = {0.0f, 1.4f, 2.7f, 3.9f, 5.1f, 0.9f, 2.3f};
    private static final float[] BASE_Y = {-7f, 8f, -3f, -10f, 9f, -4f, -8f};
    private static final float[] BASE_R = {-6.5f, 5.5f, -3.0f, 7.0f, -7.5f, 4.0f, 6.0f};

    private final Paint paint = new Paint(
            Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG);
    /** AM or PM beside a 12-hour clock. */
    private final Paint halfDay;
    /** What the picture is called, at the foot of the screen for a moment after Up. */
    private final Paint title;
    private long titleAt = Long.MIN_VALUE / 2;
    /** What plays, at the foot of the screen; the last text stays while it fades out. */
    private String playing = "";
    private boolean plays;
    private long playsSince = Long.MIN_VALUE / 2;
    private final Paint bars = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** The weather, at the other end of the foot; null without any. */
    private Drawable sky;
    private String degrees;
    private float degreesWide;
    private long skySince;
    /** What the clock comes out from behind, and what it did over the last picture; null for a picture without a horizon. */
    private Horizon ground, groundBefore;
    private float middleBefore;
    private long groundSince = Long.MIN_VALUE / 2;
    private int groundMs = CROSSFADE_MS;
    private final Paint groundPaint = new Paint();
    /** The picture whose name has been told, and the press that asked for it. */
    private String named;
    private long namedBy = -1;
    private final GradientDrawable glow = new GradientDrawable();
    private final ArgbEvaluator argb = new ArgbEvaluator();
    private final float[] carry = new float[3];

    private final float dp;
    private final float sz;
    private final float step;
    private final float fadeR;
    private final float carryTravel;
    private final float dw;
    private final float pw;
    private final float streamGap;
    private final float baseline;

    private boolean running;
    private long startUptimeMs;
    private int lastGlowStep = -1;
    private long lastFrameNs;
    private boolean hour24 = true;
    /** The picture behind the clock; null while the glow is up. */
    private Drawable picture;
    private String pictureName;
    /** The pictures shown, in order, and which of them is on screen: Left goes back along them. */
    private final List<HomeFeed> seen = new ArrayList<>();
    private int at = -1;
    /** A picture is being read for a key; more keys wait for it instead of piling up. */
    private boolean asked;
    /** One number per start: an answer that belongs to an earlier one is dropped. Main thread only. */
    private int generation;

    private final Choreographer.FrameCallback frame = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long now) {
            if (!running) return;
            if (now - lastFrameNs >= FRAME_NS) {
                lastFrameNs = now;
                invalidate();
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };
    private final Runnable nextPicture = this::readHome;
    private final Runnable askPlaying = this::readPlaying;
    private final Runnable askWeather = this::readWeather;

    FloatingClockView(Context ctx) {
        super(ctx);
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        dp = dm.density;
        sz = 94f * dp;
        step = sz * 0.98f;
        fadeR = step * 2.75f;
        carryTravel = sz * 1.55f;

        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(sz);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setHinting(Paint.HINTING_OFF);
        try {
            paint.setTypeface(ctx.getResources().getFont(R.font.outfit_extralight));
        } catch (Exception ignored) {
            paint.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        }

        title = new Paint(paint);
        title.setTextAlign(Paint.Align.LEFT);
        title.setTextSize(21f * dp);
        title.setShadowLayer(8f * dp, 0f, dp, 0xB3000000);
        try {
            title.setTypeface(ctx.getResources().getFont(R.font.outfit_regular));
        } catch (Exception ignored) {
            title.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }

        halfDay = new Paint(paint);
        halfDay.setTextSize(sz * 0.24f);
        halfDay.setAlpha(200);

        float maxW = 0f;
        for (int i = 0; i <= 9; i++) {
            maxW = Math.max(maxW, paint.measureText(GLYPHS, i, i + 1));
        }
        dw = maxW * 1.16f;
        pw = dw * 0.58f;
        streamGap = dw * 0.16f;
        Paint.FontMetrics fm = paint.getFontMetrics();
        baseline = -(fm.ascent + fm.descent) * 0.5f;

        hour24 = DateFormat.is24HourFormat(ctx);
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientCenter(0.5f, 0.5f);
        setBackground(glow);
        updateGlow(0f);
    }

    void start() {
        if (running) return;
        running = true;
        startUptimeMs = SystemClock.uptimeMillis();
        Choreographer.getInstance().postFrameCallback(frame);
        readHome();
        readPlaying();
        readWeather();
    }

    void stop() {
        running = false;
        asked = false;
        generation++;
        Choreographer.getInstance().removeFrameCallback(frame);
        removeCallbacks(nextPicture);
        removeCallbacks(askPlaying);
        removeCallbacks(askWeather);
    }

    /**
     * Channel Up and Down go through Home's pictures, as they do on Home, and Up tells the name of the one on screen, once.
     * Any other key, and Up again, is left to whoever holds the clock; with no picture behind the clock every key is.
     */
    boolean key(KeyEvent event) {
        if (pictureName == null) return false;
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        int way = way(event.getKeyCode());
        if (way != 0) {
            if (down) turn(way);
            return true;
        }
        if (event.getKeyCode() != KeyEvent.KEYCODE_DPAD_UP) return false;
        if (event.getDownTime() == namedBy) return true;   // the rest of the press that asked
        if (!down || pictureName.equals(named) || seen.get(at).title == null) return false;
        namedBy = event.getDownTime();
        named = pictureName;
        titleAt = SystemClock.uptimeMillis();
        return true;
    }

    /** Which way a key goes through the pictures: on (1), back (-1), or nowhere (0). */
    static int way(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_CHANNEL_UP ? 1 : keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN ? -1 : 0;
    }

    /** One picture on (1) or back (-1). Past the last one seen, Home chooses the next. */
    private void turn(int way) {
        int to = at + way;
        if (asked || !running || to < 0) return;
        asked = true;
        HomeFeed again = to < seen.size() ? seen.get(to) : null;
        String shown = pictureName;
        read(ctx -> again == null ? HomeFeed.read(ctx, shown) : HomeFeed.again(ctx, again), feed -> {
            asked = false;
            if (again != null && feed.picture != null) at = to;
            show(feed, ASKED_MS, again == null);
        });
    }

    private void readHome() {
        String previous = pictureName;
        read(ctx -> HomeFeed.read(ctx, previous), feed -> show(feed, CROSSFADE_MS, true));
    }

    private void readPlaying() {
        read(HomeFeed::playing, text -> {
            boolean now = text != null;
            if (now != plays) playsSince = SystemClock.uptimeMillis();
            plays = now;
            if (now) playing = TextUtils.ellipsize(text, new TextPaint(title), getWidth() * 0.62f, TextUtils.TruncateAt.END).toString();
            postDelayed(askPlaying, ASK_MS);
        });
    }

    private void readWeather() {
        read(HomeFeed::weather, now -> {
            if (now == null) {
                sky = null;
            } else {
                if (sky == null) skySince = SystemClock.uptimeMillis();
                sky = getContext().getDrawable(sky(now[1], now[2] == 1));
                int size = Math.round(27f * dp);
                sky.setBounds(0, 0, size, size);
                degrees = now[0] + "\u00B0";
                degreesWide = title.measureText(degrees);
            }
            postDelayed(askWeather, WEATHER_MS);
        });
    }

    /** A WMO weather code, drawn as Home draws it. */
    static int sky(int code, boolean day) {
        if (code <= 1) return day ? R.drawable.sky_clear : R.drawable.sky_night;
        if (code == 2) return day ? R.drawable.sky_partly : R.drawable.sky_partly_night;
        if (code == 45 || code == 48) return R.drawable.sky_fog;
        if (code < 51) return R.drawable.sky_cloudy;
        if (code >= 95) return R.drawable.sky_storm;
        return code >= 71 && code <= 77 || code == 85 || code == 86 ? R.drawable.sky_snow : R.drawable.sky_rain;
    }

    private <T> void read(Function<Context, T> from, Consumer<T> then) {
        int mine = generation;
        Context ctx = getContext().getApplicationContext();
        new Thread(() -> {
            T feed = from.apply(ctx);
            post(() -> {
                if (mine == generation && running) then.accept(feed);
            });
        }, "home-feed").start();
    }

    /** @param fresh a picture Home has just chosen, which goes after the others seen */
    private void show(HomeFeed feed, int fadeMs, boolean fresh) {
        hour24 = feed.hour24;
        if (feed.picture == null) return;   // the glow, or the picture already up, stays
        if (fresh) {
            seen.add(feed.withoutPicture());
            if (seen.size() > REMEMBERED) seen.remove(0);
            at = seen.size() - 1;
        }
        pictureName = feed.name;
        if (titleShows()) {   // now it is this one's name
            titleAt = SystemClock.uptimeMillis();
            named = pictureName;
        }
        standOn(feed, fadeMs);
        BitmapDrawable image = new BitmapDrawable(getResources(), feed.picture);
        // Decoded to cover the screen: centred, so another shape is cropped; only a small picture is stretched.
        boolean covers = feed.picture.getWidth() >= getWidth() && feed.picture.getHeight() >= getHeight();
        image.setGravity(covers ? Gravity.CENTER : Gravity.FILL);
        Drawable next = new LayerDrawable(new Drawable[]{image, new ColorDrawable(feed.shade << 24)});
        TransitionDrawable fade = new TransitionDrawable(new Drawable[]{picture == null ? glow : picture, next});
        picture = next;
        setBackground(fade);
        fade.startTransition(fadeMs);
        // Then the new picture alone, so the old one's memory goes.
        postDelayed(() -> {
            if (picture == next) setBackground(next);
        }, fadeMs + 100);
        removeCallbacks(nextPicture);
        if (feed.minutes > 0) postDelayed(nextPicture, feed.minutes * 60_000L);
    }

    /** Works out the new picture's horizon away from the main thread, and then changes over with the picture. */
    private void standOn(HomeFeed feed, int fadeMs) {
        int wide = getWidth(), high = getHeight();
        float[] line = Horizon.read(feed.horizon);
        boolean covers = feed.picture.getWidth() >= wide && feed.picture.getHeight() >= high;
        if (line == null || !covers || wide == 0) {
            standOn((Horizon) null, fadeMs);
            return;
        }
        int from = Math.round((wide - clockWide()) / 2f), to = wide - from;
        String name = feed.name;
        read(ctx -> Horizon.of(feed.picture, line, feed.shade, wide, high, from, to, 7, Horizon.DIGIT * sz), found -> {
            if (name.equals(pictureName)) standOn(found, fadeMs);
        });
    }

    private void standOn(Horizon next, int fadeMs) {
        middleBefore = middle(SystemClock.uptimeMillis());
        groundBefore = ground;
        ground = next;
        groundSince = SystemClock.uptimeMillis();
        groundMs = fadeMs;
    }

    private float clockWide() {
        return dw * 6f + pw * 2f + streamGap;
    }

    /** How far the change from the last horizon to this one has got, 0 to 1. */
    private float changed(long now) {
        float t = Math.max(0f, Math.min(1f, (now - groundSince) / (float) groundMs));
        return t * t * (3f - 2f * t);
    }

    /** Where the middle of the digits is: over the horizon, or the middle of the screen. */
    private float middle(long now) {
        float to = ground == null ? getHeight() * 0.5f : ground.middle;
        float from = groundSince < 0 ? to : middleBefore;
        return from + (to - from) * changed(now);
    }

    private void drawGround(Canvas c, Horizon which, float alpha) {
        if (which == null || alpha <= 0f) return;
        groundPaint.setAlpha(Math.round(255 * alpha));
        c.drawBitmap(which.front, 0f, which.top, groundPaint);
    }

    private boolean titleShows() {
        return SystemClock.uptimeMillis() - titleAt < NAME_MS;
    }

    /** How much of the name shows {@code ms} after it was asked for, 0 to 1. */
    static float titleAlpha(long ms) {
        if (ms < 0 || ms >= NAME_MS) return 0f;
        return Math.min(1f, Math.min(ms, NAME_MS - ms) / (float) NAME_FADE_MS);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        glow.setGradientRadius(Math.max(w, h) * 0.55f);
    }

    @Override
    protected void onDraw(Canvas c) {
        LocalDateTime now = LocalDateTime.now();
        int sc = now.getSecond();
        float frac = now.getNano() * 1e-9f;
        float sec = now.getHour() * 3600 + now.getMinute() * 60 + sc + frac;
        float t = (SystemClock.uptimeMillis() - startUptimeMs) * 0.001f;

        // Update the subtle radial ambient glow ~2 times per second to keep GPU work minimal.
        int glowStep = (int) (t * 2f);
        if (picture == null && glowStep != lastGlowStep) {
            lastGlowStep = glowStep;
            updateGlow(t);
        }

        // Imperceptible slow Lissajous burn-in drift (~4 min cycle) around screen center.
        float driftX = (float) Math.sin(t * 0.025f) * getWidth() * 0.045f;
        float driftY = (float) Math.sin(t * 0.018f + 1.1f) * getHeight() * 0.035f;
        float totalW = clockWide();
        float x = (getWidth() - totalW) * 0.5f + driftX + dw * 0.5f;
        long uptime = SystemClock.uptimeMillis();
        float changed = changed(uptime);
        // Behind a horizon the digits stay closer to their places: it is the horizon that hides them, and not too much.
        float free = 1f - 0.5f * ((ground == null ? 0f : changed) + (groundBefore == null ? 0f : 1f - changed));
        float cy = middle(uptime) + driftY * free;

        for (int i = 0; i < 7; i++) {
            float bx = x + (float) Math.cos(t * FREQ_X[i] + PHASE[i]) * 4.5f * dp;
            float by = cy + (BASE_Y[i] + (float) Math.sin(t * FREQ_Y[i] + PHASE[i]) * 9f) * dp * free;
            float br = BASE_R[i] + (float) Math.sin(t * FREQ_R[i] + PHASE[i]) * 3.8f;

            if (i % 3 == 2) {
                glyph(c, 10 + i / 5, bx, by - (i == 2 ? sz * 0.05f : 0f), br, 235);
            } else if (!carryState(i - i / 3, sec, hour24, carry)) {
                if (!blank(i, carry[0])) glyph(c, (int) carry[0], bx, by, br, 255);
            } else {
                float p = carry[2];
                int outA = Math.round(255f * (1f - p));
                if (outA > 2 && !blank(i, carry[0])) {
                    glyph(c, (int) carry[0],
                            bx - (float) Math.sin(p * Math.PI) * 9.9f * dp,
                            by - p * carryTravel, br - p * 9.5f, outA);
                }
                int inA = Math.round(255f * p);
                if (inA > 2 && !blank(i, carry[1])) {
                    glyph(c, (int) carry[1],
                            bx + (float) Math.sin((1f - p) * Math.PI) * 9.9f * dp,
                            by + (1f - p) * carryTravel, br + (1f - p) * 9.5f, inA);
                }
            }
            x += (i % 3 != 0) ? (dw + pw) * 0.5f : dw;
        }

        // Last digit (seconds ones): continuous upward floating stream with gentle S-wave.
        float sx = x + streamGap;
        for (int k = -3; k <= 4; k++) {
            float dy = (k - frac) * step;
            float n = Math.abs(dy) / fadeR;
            if (n >= 1f) continue;
            int a = Math.round(255f * Math.max(0f, 1f - (float) Math.pow(n, 1.2)));
            if (a <= 2) continue;
            float arg = (dy / step) * 0.85f - t * 0.88f;
            glyph(c, (sc + k + 10) % 10,
                    sx + (float) Math.sin(arg) * 16f * dp, cy + dy,
                    (float) Math.cos(arg) * 10.5f, a);
        }

        if (!hour24) {
            c.drawText(now.getHour() < 12 ? "AM" : "PM", sx + dw * 1.25f, cy + sz * 0.33f, halfDay);
        }
        drawGround(c, groundBefore, 1f - changed);
        drawGround(c, ground, changed);
        if (changed >= 1f) groundBefore = null;

        float footX = 56f * dp + driftX * 0.4f, footY = getHeight() - 44f * dp + driftY * 0.4f;
        float heard = Math.min(1f, (SystemClock.uptimeMillis() - playsSince) / (float) PLAYING_FADE_MS);
        if (!plays) heard = 1f - heard;
        if (heard > 0f && !playing.isEmpty()) {
            bars.setColor(Math.round(205 * heard) << 24 | 0xFFFFFF);
            for (int i = 0; i < 3; i++) {
                float tall = (7f + 5f * (float) Math.sin(t * (4.1f + 1.3f * i) + 2f * i)) * dp, left = footX + 5.5f * i * dp;
                c.drawRoundRect(left, footY - tall, left + 3f * dp, footY, 1.5f * dp, 1.5f * dp, bars);
            }
            title.setAlpha(Math.round(215 * heard));
            c.drawText(playing, footX + 28f * dp, footY, title);
        }
        float named = titleAlpha(SystemClock.uptimeMillis() - titleAt);
        if (named > 0f && at >= 0 && seen.get(at).title != null) {
            title.setAlpha(Math.round(235 * named));
            c.drawText(seen.get(at).title, footX, footY - 36f * heard * dp, title);
        }

        if (sky != null) {
            float clear = Math.min(1f, (SystemClock.uptimeMillis() - skySince) / (float) PLAYING_FADE_MS);
            float end = getWidth() - 56f * dp + driftX * 0.4f, high = sky.getBounds().height();
            title.setAlpha(Math.round(215 * clear));
            c.drawText(degrees, end - degreesWide, footY, title);
            sky.setAlpha(Math.round(225 * clear));
            c.save();
            c.translate(end - degreesWide - 9f * dp - high, footY - 7.5f * dp - high / 2f);
            sky.draw(c);
            c.restore();
        }
    }

    /** A 12-hour clock has no leading zero: 9:41, not 09:41. */
    private boolean blank(int slot, float digit) {
        return slot == 0 && !hour24 && digit == 0f;
    }

    private void updateGlow(float t) {
        float pos = (t / GLOW_CYCLE_SEC) % PALETTE.length;
        int idx = (int) pos;
        int next = (idx + 1) % PALETTE.length;
        int rgb = ((int) argb.evaluate(pos - idx, 0xFF000000 | PALETTE[idx], 0xFF000000 | PALETTE[next])) & 0x00FFFFFF;
        glow.setColors(new int[]{0x38000000 | rgb, 0x12000000 | rgb, 0xFF000000});
    }

    private void glyph(Canvas c, int idx, float x, float y, float deg, int a) {
        paint.setAlpha(a);
        c.save();
        c.translate(x, y);
        c.rotate(deg);
        c.drawText(GLYPHS, idx, idx + 1, 0f, baseline, paint);
        c.restore();
    }

    /** The hour as the clock shows it: 0 to 23, or 12, 1 to 11. */
    static int hour(int hour, boolean hour24) {
        return hour24 ? hour : hour % 12 == 0 ? 12 : hour % 12;
    }

    private static int digit(int sec, int col, boolean hour24) {
        int v = col < 2 ? hour(sec / 3600, hour24) : col < 4 ? (sec / 60) % 60 : sec % 60;
        return (col & 1) == 0 ? v / 10 : v % 10;
    }

    /**
     * Computes carry state for column {@code col} (0..4 for H1, H2, M1, M2, S1).
     * Writes [fromDigit, toDigit, quintic smootherstep p] into {@code out}.
     */
    static boolean carryState(int col, float sec, boolean hour24, float[] out) {
        int d0 = digit((int) ((sec + 86400f - CARRY_HALF_SEC) % 86400f), col, hour24);
        int d1 = digit((int) ((sec + CARRY_HALF_SEC) % 86400f), col, hour24);
        out[0] = d0;
        if (d0 == d1) return false;
        float u = ((sec + CARRY_HALF_SEC) % 10f) / (CARRY_HALF_SEC * 2f);
        u = Math.max(0f, Math.min(1f, u));
        out[1] = d1;
        out[2] = u * u * u * (u * (u * 6f - 15f) + 10f);
        return true;
    }
}
