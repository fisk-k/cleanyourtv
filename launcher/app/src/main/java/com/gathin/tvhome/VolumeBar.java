package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * volume_bar: the TV's volume as a piece of cool_glass, over whatever is on screen. Android brings a bar of its own at the
 * same moment, and nothing an app does stops it: on many TVs the firmware moves the volume before a helper sees the key. So
 * this one is a window of the key helper's, which Android draws above its own, a little larger. Android's slides in from the
 * edge of the screen and back out to it, so this one is a drop that hangs from the edge for as long as that takes: it lets go
 * once the other has come to rest under it, and joins the edge again before the other leaves.
 *
 * Over another app it has to hurry, with the launcher in the background. So its window is always there, drawn and clear, and
 * comes on in one frame; the processor draws it, as the graphics chip would have to be woken for so few pixels. That
 * Android's bar opens is heard from the window itself: the new volume is told of half a second late to an app that is not on
 * the screen. For the same reason it looks at the volume by itself for as long as it is seen, and only then.
 *
 * With volume_bar off there is no window, and Android's own bar is the one that is seen. The rest goes on: it is how a held volume
 * key goes on too (GamepadPassthrough), and that is not to depend on which bar one likes.
 */
final class VolumeBar extends BroadcastReceiver {
    /** In dp. Android's own is 48 by 273, 24 from the right edge and half way up. */
    private static final int WIDE = 56, TALL = 290, EDGE = 20, SPARE = 12;
    /** Android's takes 300 ms to come in and, a little over 3 seconds after the last change, 250 to go (SystemUI's VolumeDialogImpl). */
    private static final int COMES_MS = 300, JOINS_MS = 2_880, GOES_MS = 3_600;
    /** How much longer it stays when Android's may do so unseen (see {@link #stay}). */
    private static final int UNSURE_MS = 1_300;
    /** How often it looks at the volume while it is on the screen. */
    private static final int LOOKS_MS = 50;
    /** How soon after a key the volume moves because of it. */
    private static final int KEY_MS = 400;
    private static final String SYSTEM = "com.android.systemui";
    /** How much wider it is while it hangs from the edge: as far as there, and a little out of sight. */
    private static final float HANGING = 1.42f;
    private static final String CHANGED = "android.media.VOLUME_CHANGED_ACTION", MUTED = "android.media.STREAM_MUTE_CHANGED_ACTION",
            STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE", VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE",
            BEFORE = "android.media.EXTRA_PREV_VOLUME_STREAM_VALUE";

    private static VolumeBar running;

    private final HomeKeyService helper;
    /** volume_bar: whether there is a bar, or it only watches. */
    private final boolean drawn;
    private final AudioManager audio;
    private final WindowManager windows;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout window;
    private WindowManager.LayoutParams at;
    private Gauge gauge;
    /** What the window was made for: letters, language and density. */
    private Configuration madeFor;
    /** Whether a bar is on the screen, this one or Android's, and what it says there. */
    private boolean up, quiet;
    private int volume, most;
    /** When the bar came, and how many times the volume has moved since, that one included. */
    private long came;
    private int moves;
    /** When a volume key was last seen here, and whether it is still down. Every TV shows the helper Mute; many take the other two first. */
    private long seen;
    private boolean held;
    private final Runnable join = () -> gauge.join(), leave = this::leave, look = this::look;

    private VolumeBar(HomeKeyService helper, boolean drawn) {
        this.helper = helper;
        this.drawn = drawn;
        audio = helper.getSystemService(AudioManager.class);
        windows = helper.getSystemService(WindowManager.class);
        if (audio == null) return;
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        quiet = audio.isStreamMute(AudioManager.STREAM_MUSIC);
    }

    /** Begins or ends when the helper does, and draws or not as volume_bar says, when its switch is moved too. */
    static void prepare(HomeKeyService helper, Config config) {
        boolean drawn = config.extras.volumeBar;
        boolean on = helper != null && config.coolGlass && (drawn || config.keyFilter && config.volumePausesFilter);
        if (running != null && !on && running.helper == helper) running.listen(false, config.keyFilter);
        if (running != null && (!on || running.helper != helper || running.drawn != drawn)) stop();
        if (!on || running != null) return;
        running = new VolumeBar(helper, drawn);
        running.listen(true, config.keyFilter);
        IntentFilter filter = new IntentFilter(CHANGED);
        filter.addAction(MUTED);
        helper.registerReceiver(running, filter);
        if (drawn) running.add();
    }

    static void stop() {
        if (running == null) return;
        try {
            running.helper.unregisterReceiver(running);
        } catch (RuntimeException gone) {
            // The helper went first.
        }
        running.remove();
        running = null;
    }

    /** Has the helper told of the windows of Android's own interface, unless it is told of every app's already. */
    private void listen(boolean on, boolean keyFilter) {
        AccessibilityServiceInfo info = helper.getServiceInfo();
        if (info == null) return;
        boolean told = (info.eventTypes & AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) != 0;
        boolean mine = told && info.packageNames != null && info.packageNames.length == 1 && SYSTEM.equals(info.packageNames[0]);
        if (on ? told : !mine) return;
        info.eventTypes ^= AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        info.packageNames = on ? new String[] {SYSTEM} : null;
        // setServiceInfo() writes every flag again: the one for the remote's own keys has to go with them.
        if (keyFilter) info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        helper.setServiceInfo(info);
    }

    /** Whether it watches, with a bar or without. */
    static boolean on() {
        return running != null;
    }

    /** What to ask Android for along with a change of volume that no key began: its own bar, unless this one shows it. */
    static int flags() {
        return running == null || !running.drawn ? AudioManager.FLAG_SHOW_UI : 0;
    }

    /** A volume key, on a TV that shows them to the helper: as it goes down the bar is there before Android's is. */
    static void pressed(KeyEvent event) {
        if (running == null) return;
        int way = VolumeKeys.direction(event.getKeyCode());
        if (way == 0 && event.getKeyCode() != KeyEvent.KEYCODE_VOLUME_MUTE) return;
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (!down && !running.held) return;   // of a key that went down unseen: Android lets a few of those through
        running.held = down;
        running.seen = SystemClock.uptimeMillis();
        if (down && event.getRepeatCount() == 0) running.show(way, false);
        else if (running.up) running.stay();
    }

    /** No more keys are shown to the helper for now, not even the one that is down being let go of. */
    static void unseen() {
        if (running != null) running.held = false;
    }

    /** Whether a key that is seen moves it: held, it goes on by itself, and it says when it is let go of. */
    private boolean told() {
        return held || SystemClock.uptimeMillis() - seen < KEY_MS;
    }

    /** A window that has just opened, which may be Android's own bar. */
    static void opened(AccessibilityEvent event) {
        if (running == null || !androids(event.getPackageName(), event.getClassName())) return;
        long now = SystemClock.uptimeMillis();
        // Not for a key that is seen, Mute among them. A busy TV is slow to open this, but it stays for longer than that: it was that key
        // that opened it.
        if (!running.held && now - running.seen > JOINS_MS) GamepadPassthrough.stepped();
        // After the last key, or for the phone remote, this one is here already: it begins again, from the edge, with that one under it.
        if (running.up && now - running.came > COMES_MS) {
            if (running.drawn) running.gauge.there = false;
            running.came = now;
            running.moves = 1;
        }
        running.show(0, true);
    }

    static boolean androids(CharSequence app, CharSequence window) {
        return SYSTEM.contentEquals(String.valueOf(app)) && String.valueOf(window).contains("Volume");
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent.getIntExtra(STREAM, -1) != AudioManager.STREAM_MUSIC) return;
        boolean moved = MUTED.equals(intent.getAction()) || intent.getIntExtra(VALUE, 0) != intent.getIntExtra(BEFORE, 0);
        // Told late, of what it says already.
        if (up ? volume != audio.getStreamVolume(AudioManager.STREAM_MUSIC) || quiet != audio.isStreamMute(AudioManager.STREAM_MUSIC) : moved) show(0, true);
    }

    private void look() {
        handler.postDelayed(look, LOOKS_MS);
        if (volume != audio.getStreamVolume(AudioManager.STREAM_MUSIC) || quiet != audio.isStreamMute(AudioManager.STREAM_MUSIC)) show(0, true);
    }

    /**
     * @param way  where a key pushes it, up or down; 0 when it moved by itself
     * @param late whether Android's own bar may be on its way in already: always, but for a key that is seen
     */
    private void show(int way, boolean late) {
        PowerManager power = helper.getSystemService(PowerManager.class);
        if (audio == null || windows == null || audio.isVolumeFixed() || power != null && !power.isInteractive()) return;
        boolean fresh = !up, wasQuiet = quiet;
        int before = volume;
        if (fresh && madeFor != null && madeFor.diff(helper.getResources().getConfiguration()) != 0) remove();
        if (drawn && window == null && !add()) return;
        most = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        quiet = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        if (fresh) {
            up = true;
            moves = 0;
            came = SystemClock.uptimeMillis();
            handler.postDelayed(look, LOOKS_MS);
        }
        if (drawn) draw(way, late, fresh);
        boolean step = stepped(before, volume, quiet != wasQuiet);
        if (fresh || step && SystemClock.uptimeMillis() - came > COMES_MS) moves++;   // the bar may come a little before what it tells
        if (step && !told()) GamepadPassthrough.stepped();
        stay();
    }

    private void draw(int way, boolean late, boolean fresh) {
        if (fresh) {
            gauge.wake();
            opacity(1f);
        }
        gauge.set(volume, most, quiet || volume == 0, !fresh);
        gauge.come(late);
        if (way > 0 && volume >= most || way < 0 && volume <= 0) gauge.push(way);
    }

    /** Whether it has moved, and not only fallen silent or been heard again: Android sees to that by itself, a moment after Volume Down. */
    static boolean stepped(int from, int to, boolean soundCameOrWent) {
        return from != to && !soundCameOrWent;
    }

    /**
     * Until Android's has gone, which is so long after the last key is let go. Where the keys are kept from the helper it
     * cannot tell: one that is held down, or pressed with nothing left to move, keeps Android's there and says nothing.
     */
    private void stay() {
        handler.removeCallbacks(join);
        handler.removeCallbacks(leave);
        if (drawn) handler.postDelayed(join, JOINS_MS);
        handler.postDelayed(leave, goes(told(), moves, volume, most));
    }

    static int goes(boolean told, int moves, int now, int most) {
        return told || moves > 1 && now > 0 && now < most ? GOES_MS : GOES_MS + UNSURE_MS;
    }

    private void leave() {
        if (drawn) gauge.go(this::rest);
        else rest();
    }

    private boolean add() {
        if (windows == null) return false;
        float dp = helper.getResources().getDisplayMetrics().density;
        Context plain = new Plain(helper);
        FrameLayout room = new FrameLayout(plain);
        room.setClipChildren(false);
        room.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);   // Android's own says it aloud
        Gauge bar = new Gauge(plain, dp);
        room.addView(bar, new FrameLayout.LayoutParams(Math.round(WIDE * dp), Math.round(TALL * dp), Gravity.LEFT | Gravity.CENTER_VERTICAL));
        at = new WindowManager.LayoutParams(Math.round((WIDE + EDGE) * dp), Math.round((TALL + 2 * SPARE) * dp),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        at.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
        at.setTitle("Volume");
        at.alpha = 0f;
        try {
            windows.addView(room, at);
        } catch (RuntimeException notNow) {
            return false;   // the helper is on its way out: Android's own bar is there
        }
        window = room;
        gauge = bar;
        madeFor = new Configuration(helper.getResources().getConfiguration());
        return true;
    }

    /** At 0 Android leaves the window out of the picture, as if it were not there. */
    private void opacity(float alpha) {
        at.alpha = alpha;
        try {
            windows.updateViewLayout(window, at);
        } catch (RuntimeException gone) {
            // With the helper.
        }
    }

    /** Out of sight, and ready for the next time. */
    private void rest() {
        handler.removeCallbacksAndMessages(null);
        up = false;
        if (window == null) return;
        opacity(0f);
        gauge.sleep();
    }

    private void remove() {
        handler.removeCallbacksAndMessages(null);
        up = false;
        if (window == null) return;
        try {
            windows.removeViewImmediate(window);
        } catch (RuntimeException gone) {
            // With the helper.
        }
        window = null;
        gauge = null;
    }

    static float level(int now, int most) {
        return most <= 0 ? 0f : Fluid.unit(now / (float) most);
    }

    /** The helper, for a window without the graphics chip: Android gives one to every window of an app that asks for it. */
    private static final class Plain extends ContextWrapper {
        private final ApplicationInfo about;

        Plain(Context helper) {
            super(helper);
            about = new ApplicationInfo(helper.getApplicationInfo());
            about.flags &= ~ApplicationInfo.FLAG_HARDWARE_ACCELERATED;
        }

        @Override
        public ApplicationInfo getApplicationInfo() {
            return about;
        }
    }

    /** The bar: a piece of glass with light in it up to the volume, the number at the top and the loudspeaker at the foot. */
    private static final class Gauge extends View {
        private static final int LIGHT = 0xFFF4F6FA, DARK = 0xFF0F1B29;

        private final float dp;
        private final Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), well = new Paint(Paint.ANTI_ALIAS_FLAG),
                fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG),
                number = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF inner = new RectF();
        private final Drawable speaker, silence;
        private final FloatValueHolder height = new FloatValueHolder();
        private final SpringAnimation rise = new SpringAnimation(height);
        private final FloatValueHolder width = new FloatValueHolder(HANGING);
        private final SpringAnimation drop = new SpringAnimation(width);
        private final Runnable letGo = () -> stretch(1f, 300f, 0.6f);
        private String text = "";
        private boolean quiet, there;

        Gauge(Context context, float dp) {
            super(context);
            this.dp = dp;
            speaker = context.getDrawable(R.drawable.ic_volume);
            silence = context.getDrawable(R.drawable.ic_volume_off);
            edge.setColor(0xE6FFFFFF);
            number.setTypeface(UiFont.get(context, R.string.font_medium));
            number.setTextSize(17 * dp);
            number.setTextAlign(Paint.Align.CENTER);
            rise.setSpring(new SpringForce().setStiffness(420f).setDampingRatio(1f));
            rise.setMinimumVisibleChange(0.001f);
            rise.addUpdateListener((animation, value, velocity) -> invalidate());
            drop.setMinimumVisibleChange(0.002f);
            drop.addUpdateListener((animation, value, velocity) -> {
                setScaleX(value);
                invalidate();   // the number and the loudspeaker keep their shape
            });
            setPivotX(0f);
            setScaleX(HANGING);
            setTranslationX((WIDE + EDGE) * dp);
        }

        /** In the wallpaper's tone, and with what is behind it, as they are now. */
        void wake() {
            tint();
            LiquidGlass.on(this, WIDE / 2f * dp).behind(Frost.home(), true);
        }

        /** Lets go of the glass, which is a picture of what was behind it. */
        void sleep() {
            setBackground(null);
        }

        private void tint() {
            float in = 5 * dp, h = getHeight();
            well.setColor(Tone.of(0x3D05101C));
            // As good as opaque is not enough over Android's own bar: its white line would show through.
            solid.setShader(new LinearGradient(0, 0, 0, h, Tone.of(0xFF223344), Tone.of(0xFF111A29), Shader.TileMode.CLAMP));
            fill.setShader(new LinearGradient(0, in, 0, h - in, Tone.of(0xFFE3F3FD), Tone.of(0xFF8FD0F5), Shader.TileMode.CLAMP));
        }

        void set(int now, int most, boolean quiet, boolean moves) {
            text = String.valueOf(now);
            this.quiet = quiet;
            if (moves) {
                rise.animateToFinalPosition(level(now, most));
            } else {
                height.setValue(level(now, most));
            }
            invalidate();
        }

        /**
         * In from the edge, still joined to it; from there it lets go once Android's own is under it. When that one is ahead
         * it is all but in its place from the first frame.
         */
        void come(boolean late) {
            if (there) return;
            there = true;
            removeCallbacks(letGo);
            stretch(HANGING, 900f, 1f);
            if (late) setTranslationX(Math.min(getTranslationX(), 10 * dp));
            Fluid.of(this, late ? 140 : 260, Fluid.ARRIVE).translationX(0f).start();
            postDelayed(letGo, late ? COMES_MS : COMES_MS - 40);
        }

        void join() {
            there = false;
            removeCallbacks(letGo);
            stretch(HANGING, 170f, 1f);
        }

        void go(Runnable gone) {
            Fluid.of(this, 230, Fluid.LEAVE).translationX((WIDE + EDGE) * dp).withEndAction(gone).start();
        }

        private void stretch(float to, float stiffness, float damping) {
            drop.setSpring(new SpringForce(to).setStiffness(stiffness).setDampingRatio(damping));
            drop.start();
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(letGo);
            drop.cancel();
            rise.cancel();
        }

        /** There is no more of it that way: it gives a little, and springs back. */
        void push(int way) {
            setPivotY(way > 0 ? getHeight() : 0f);
            Fluid.spring(this, R.id.spring_scale_y, DynamicAnimation.SCALE_Y, 620f, 0.42f).setStartVelocity(1.1f).animateToFinalPosition(1f);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            float in = 5 * dp;
            inner.set(in, in, w - in, h - in);
            tint();
            int half = Math.round(11 * dp), foot = Math.round(h - in - 13 * dp);
            speaker.setBounds(-half, foot - 2 * half, half, foot);
            silence.setBounds(speaker.getBounds());
        }

        @Override
        public void draw(Canvas canvas) {
            float round = getWidth() / 2f;
            canvas.drawRoundRect(0, 0, getWidth(), getHeight(), round, round, solid);
            super.draw(canvas);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float round = inner.width() / 2f, top = inner.bottom - inner.height() * Fluid.unit(height.getValue());
            canvas.drawRoundRect(inner, round, round, well);
            // Cut straight with clipRect, which stays on the GPU: the same round shape, seen up to the volume.
            fill.setAlpha(quiet ? 0x59 : 0xF2);
            part(canvas, top, inner.bottom, fill);
            if (top > inner.top && top < inner.bottom - dp) {
                edge.setAlpha(quiet ? 0x40 : 0xE6);
                part(canvas, top, top + 1.5f * dp, edge);
            }
            write(canvas, 0, top, LIGHT);
            write(canvas, top, getHeight(), quiet ? LIGHT : DARK);
        }

        private void part(Canvas canvas, float from, float to, Paint paint) {
            if (to <= from) return;
            canvas.save();
            canvas.clipRect(inner.left, from, inner.right, to);
            canvas.drawRoundRect(inner, inner.width() / 2f, inner.width() / 2f, paint);
            canvas.restore();
        }

        /** The number and the loudspeaker, in the colour that can be read on what is behind them there. */
        private void write(Canvas canvas, float from, float to, int colour) {
            if (to <= from) return;
            // In the middle of what is seen of it, and as wide as ever however far it is stretched.
            float stretched = getScaleX(), seen = Math.min(getWidth() * stretched, (WIDE + EDGE) * dp);
            canvas.save();
            canvas.clipRect(0, from, getWidth(), to);
            canvas.translate(seen / 2f / stretched, 0f);
            canvas.scale(1f / stretched, 1f);
            number.setColor(colour);
            canvas.drawText(text, 0f, inner.top + 28 * dp, number);
            Drawable icon = quiet ? silence : speaker;
            icon.setTint(colour);
            icon.draw(canvas);
            canvas.restore();
        }
    }
}
