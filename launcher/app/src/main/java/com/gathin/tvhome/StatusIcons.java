package com.gathin.tvhome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.hardware.BatteryState;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

/**
 * status_icons: what is worth knowing, beside Home's buttons and only while it lasts: a newer version of this launcher
 * (Updates), no internet, the minutes left on the sleep timer, sound that goes to headphones, a remote low on battery. They
 * take no focus, and most of the time there is nothing there.
 */
final class StatusIcons {
    /** A connection that is back sooner than this is not worth a word: every start and every change of network has a gap. */
    private static final long PATIENCE_MS = 8_000;
    private static final long BATTERY_MS = 10 * 60_000;
    private static final float LOW = 0.2f;
    private static final int INK = 0xE6E3EEF7, WARNING = 0xFFFFABA7;

    private final Activity home;
    private final boolean moves;
    private final float dp;
    private final AudioManager audio;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LinearLayout row;
    private final TextView update, offline, timer, headphones, remote;
    private boolean watching;
    private long batteryRead;
    private final Runnable sayOffline;
    private final AudioDeviceCallback outputs = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
            readOutputs();
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
            readOutputs();
        }
    };

    StatusIcons(Activity home, boolean moves) {
        this.home = home;
        this.moves = moves;
        dp = home.getResources().getDisplayMetrics().density;
        audio = home.getSystemService(AudioManager.class);
        row = new LinearLayout(home);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(false);
        row.setClipChildren(false);
        update = add(R.drawable.ic_menu_update, INK);
        update.setText(R.string.status_update);
        offline = add(R.drawable.ic_status_offline, WARNING);
        offline.setText(R.string.status_no_internet);
        timer = add(R.drawable.ic_quick_timer, INK);
        headphones = add(R.drawable.ic_status_headphones, INK);
        headphones.setContentDescription(home.getString(R.string.status_headphones));
        remote = add(R.drawable.ic_status_battery, WARNING);
        sayOffline = () -> show(offline, true);
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.addRule(RelativeLayout.START_OF, R.id.stats);   // or of the buttons, while memory and storage are not shown
        lp.addRule(RelativeLayout.ALIGN_TOP, R.id.leftBlock);
        lp.setMarginEnd(Math.round(16 * dp));
        ((ViewGroup) home.findViewById(R.id.topButtons).getParent()).addView(row, lp);
    }

    View view() {
        return row;
    }

    /** Home is in front. The connection comes by itself, through {@link #internet}. */
    void start() {
        if (watching) return;
        watching = true;
        if (audio != null) audio.registerAudioDeviceCallback(outputs, handler);   // it is told of the ones there are at once
        minute();
    }

    void stop() {
        if (!watching) return;
        watching = false;
        if (audio != null) audio.unregisterAudioDeviceCallback(outputs);
        handler.removeCallbacks(sayOffline);
    }

    /** Whether the TV reaches the internet now, whenever that may have changed. */
    void internet(boolean reached) {
        handler.removeCallbacks(sayOffline);
        if (reached) show(offline, false);
        else if (offline.getVisibility() != View.VISIBLE) handler.postDelayed(sayOffline, PATIENCE_MS);
    }

    /** A newer version of this launcher, or none any more. */
    void update(boolean there) {
        show(update, there);
    }

    /** What changes with the minutes. */
    void minute() {
        int left = HomeKeyService.sleepMinutesLeft();
        if (left > 0) {
            timer.setText(home.getString(R.string.quick_timer_minutes, left));
            timer.setContentDescription(home.getString(R.string.quick_timer) + ", " + timer.getText());
        }
        show(timer, left > 0);
        long now = SystemClock.elapsedRealtime();
        if (batteryRead != 0 && now - batteryRead < BATTERY_MS) return;
        batteryRead = now;
        new Thread(() -> {
            int percent = lowBattery();
            handler.post(() -> {
                if (percent > 0) remote.setText(home.getString(R.string.status_remote, percent));
                show(remote, percent > 0);
            });
        }, "remote-battery").start();
    }

    /** The emptiest remote's battery in percent when it is low; 0 when none is, or none says (none does before Android 12). */
    private static int lowBattery() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return 0;
        float least = 1f;
        try {
            for (int id : InputDevice.getDeviceIds()) {
                InputDevice device = InputDevice.getDevice(id);
                if (device == null) continue;
                BatteryState battery = device.getBatteryState();
                if (battery.isPresent() && battery.getStatus() != BatteryState.STATUS_CHARGING && low(battery.getCapacity())) {
                    least = Math.min(least, battery.getCapacity());
                }
            }
        } catch (RuntimeException unsupported) {
            return 0;
        }
        return least < 1f ? Math.max(1, Math.round(least * 100)) : 0;
    }

    /** Some remotes answer nothing, not a number, or 0 when they do not know. */
    static boolean low(float capacity) {
        return capacity > 0f && capacity <= LOW;
    }

    private void readOutputs() {
        boolean personal = false;
        for (AudioDeviceInfo output : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) personal |= personal(output.getType());
        show(headphones, personal);
    }

    /** An output that is not the TV's own loudspeakers or a cable to an amplifier. */
    static boolean personal(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case AudioDeviceInfo.TYPE_BLE_HEADSET:
            case AudioDeviceInfo.TYPE_HEARING_AID:
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_USB_HEADSET:
                return true;
            default:
                return false;
        }
    }

    private void show(View item, boolean on) {
        if (on == (item.getVisibility() == View.VISIBLE)) return;
        item.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on && moves) Fluid.enter(item, 16 * dp, 0f, 0);
    }

    private TextView add(int icon, int color) {
        TextView item = new TextView(home);
        item.setCompoundDrawablesRelativeWithIntrinsicBounds(shadowed(icon, color), null, null, null);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setSingleLine(true);
        item.setTextSize(13);
        item.setTextColor(0xD9E3EEF7);
        item.setTypeface(UiFont.get(home, R.string.font_medium));
        item.setShadowLayer(8 * dp, 0, dp, 0x73061018);
        item.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Math.round(8 * dp));
        row.addView(item, lp);
        return item;
    }

    /** The icon over the same soft shadow as the text beside it, drawn once. */
    private Drawable shadowed(int icon, int color) {
        int size = Math.round(18 * dp), room = Math.round(6 * dp), whole = size + 2 * room;
        Drawable shape = home.getDrawable(icon).mutate();
        shape.setBounds(room, room, room + size, room + size);
        Bitmap plain = Bitmap.createBitmap(whole, whole, Bitmap.Config.ARGB_8888);
        shape.draw(new Canvas(plain));
        Bitmap out = Bitmap.createBitmap(whole, whole, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint soft = new Paint(Paint.ANTI_ALIAS_FLAG);
        soft.setColor(0x99061018);
        soft.setMaskFilter(new BlurMaskFilter(4 * dp, BlurMaskFilter.Blur.NORMAL));
        canvas.drawBitmap(plain.extractAlpha(), 0, dp, soft);
        shape.setTint(color);
        shape.draw(canvas);
        plain.recycle();
        return new BitmapDrawable(home.getResources(), out);
    }
}
