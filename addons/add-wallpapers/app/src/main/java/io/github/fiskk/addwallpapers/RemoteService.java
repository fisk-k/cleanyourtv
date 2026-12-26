package io.github.fiskk.addwallpapers;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.io.IOException;
import java.net.InetAddress;

/**
 * Keeps the phone's remote working while other apps are used on the TV. It ends with the TV, half an hour after the last
 * press, or from its own screen (RemoteActivity). The presses are the launcher's to make: this app only passes them on.
 */
public final class RemoteService extends Service implements RemoteServer.Tv {
    private static final Uri LAUNCHER = Uri.parse("content://com.gathin.tvhome.remote");
    private static final String CHANNEL = "remote";
    private static final long IDLE_MS = 30 * 60_000, LOOK_MS = 5 * 60_000;

    /** What the phone opens, without "http://"; null while the remote is off. Main thread only. */
    static String address;
    /** Runs when {@link #address} has changed. */
    static Runnable changed;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable look = this::endIfIdle;
    private final BroadcastReceiver off = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            stopSelf();
        }
    };
    private RemoteServer server;
    private volatile long used;

    /** The code that a phone keeps in its address: the same every time, until another is asked for. */
    static String code(Context context, boolean another) {
        SharedPreferences prefs = context.getSharedPreferences("remote", MODE_PRIVATE);
        String code = prefs.getString("code", null);
        if (code == null || another) {
            code = Door.newCode() + Door.newCode();   // it opens the whole TV, not just a folder for photos
            prefs.edit().putString("code", code).apply();
        }
        return code;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager notes = getSystemService(NotificationManager.class);
        notes.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.remote), NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.icon).setContentTitle(getString(R.string.remote)).build());
        registerReceiver(off, new IntentFilter(Intent.ACTION_SCREEN_OFF));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (server != null) server.close();   // the network, or the code, may be another
        used = SystemClock.elapsedRealtime();
        String code = code(this, false);
        InetAddress home = HomeNetwork.address();
        String at = null;
        if (home != null) {
            server = new RemoteServer(code, AddActivity.raw(this, R.raw.remote).getBytes(java.nio.charset.StandardCharsets.UTF_8), this);
            try {
                at = home.getHostAddress() + ":" + server.open(home, RemoteServer.PORT) + "/" + code;
            } catch (IOException e) {
                Log.w("PhoneRemote", "Cannot listen", e);
            }
        }
        tell(at);
        if (at == null) stopSelf();
        main.removeCallbacks(look);
        main.postDelayed(look, LOOK_MS);
        return START_NOT_STICKY;
    }

    private void endIfIdle() {
        if (SystemClock.elapsedRealtime() - used > IDLE_MS) stopSelf();
        else main.postDelayed(look, LOOK_MS);
    }

    private static void tell(String now) {
        address = now;
        if (changed != null) changed.run();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        unregisterReceiver(off);
        main.removeCallbacksAndMessages(null);
        if (server != null) server.close();
        tell(null);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---- the phone, on its own threads ----------------------------------------------------------------

    @Override
    public boolean press(String button) {
        return ask("press", button, null);
    }

    @Override
    public boolean write(int erase, String text) {
        Bundle more = new Bundle();
        more.putInt("erase", erase);
        return ask("write", text, more);
    }

    private boolean ask(String what, String about, Bundle more) {
        used = SystemClock.elapsedRealtime();
        return works(this, what, about, more);
    }

    /** Whether the launcher did it; "works" only asks whether it can. */
    static boolean works(Context context, String what, String about, Bundle more) {
        try {
            Bundle answer = context.getContentResolver().call(LAUNCHER, what, about, more);
            return answer != null && answer.getBoolean("done");
        } catch (RuntimeException refused) {
            return false;   // no launcher, one with other keys, or with the remote switched off
        }
    }
}
