package io.github.fiskk.addwallpapers;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

/** The code that makes a phone the TV's remote. Leaving this screen leaves the remote on (RemoteService). */
public final class RemoteActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_remote);
        findViewById(R.id.off).setOnClickListener(v -> {
            stopService(new Intent(this, RemoteService.class));
            finish();
        });
        findViewById(R.id.another).setOnClickListener(v -> {
            RemoteService.code(this, true);
            start();
        });
        AddActivity.wearLaunchersType(this, findViewById(R.id.screen));
        findViewById(R.id.done).setOnClickListener(v -> finish());
        findViewById(R.id.done).requestFocus();
    }

    @Override
    protected void onStart() {
        super.onStart();
        RemoteService.changed = this::show;
        if (RemoteService.works(this, "works", null, null)) start();
        show();
    }

    @Override
    protected void onStop() {
        super.onStop();
        RemoteService.changed = null;
    }

    private void start() {
        startForegroundService(new Intent(this, RemoteService.class));
    }

    private void show() {
        String address = RemoteService.address;
        boolean works = RemoteService.works(this, "works", null, null);
        QrView qr = findViewById(R.id.code);
        qr.setVisibility(address == null ? View.INVISIBLE : View.VISIBLE);
        if (address != null) qr.show("http://" + address);
        for (int id : new int[] {R.id.steps, R.id.off, R.id.another}) findViewById(id).setVisibility(works ? View.VISIBLE : View.GONE);
        ((TextView) findViewById(R.id.note)).setText(!works ? getString(R.string.remote_cannot) : address == null ? getString(R.string.no_network)
                : getString(R.string.remote_address, address));
    }
}
