package io.github.shiruiliu.floatingclock;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

/** Full-screen idle clock opened explicitly by Home. */
public class FloatingClockActivity extends Activity {

    private FloatingClockView clock;
    private final BroadcastReceiver sleepReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Dismissing the system dream should take the user all the way back to Home.
            finish();
        }
    };

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        IntentFilter sleepEvents = new IntentFilter(Intent.ACTION_DREAMING_STARTED);
        sleepEvents.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(sleepReceiver, sleepEvents);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE);
        clock = new FloatingClockView(this);
        setContentView(clock);
    }

    @Override
    protected void onResume() {
        super.onResume();
        clock.start();
    }

    @Override
    protected void onPause() {
        clock.stop();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(sleepReceiver);
        super.onDestroy();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (clock.key(event)) return true;
        if (event.getAction() == KeyEvent.ACTION_UP) finish();
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        finish();
        return true;
    }
}
