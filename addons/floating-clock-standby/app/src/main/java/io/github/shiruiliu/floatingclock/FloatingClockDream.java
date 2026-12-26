package io.github.shiruiliu.floatingclock;

import android.service.dreams.DreamService;
import android.view.KeyEvent;
import android.view.MotionEvent;

/** The Android TV system screensaver: floating clock until a key wakes the TV, other than those that go through its pictures. */
public class FloatingClockDream extends DreamService {

    private FloatingClockView clock;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(true);   // or Android would wake the TV with every key before the clock sees it
        setFullscreen(true);
        setScreenBright(false);
        clock = new FloatingClockView(this);
        setContentView(clock);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (!clock.key(event)) wakeUp();
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        wakeUp();
        return true;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        wakeUp();
        return true;
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        clock.start();
    }

    @Override
    public void onDreamingStopped() {
        clock.stop();
        super.onDreamingStopped();
    }
}
