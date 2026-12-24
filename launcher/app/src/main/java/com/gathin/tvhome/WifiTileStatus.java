package com.gathin.tvhome;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

/** Updates the quick tile only while the settings panel is visible. */
final class WifiTileStatus extends BroadcastReceiver {
    private final Context context;
    private final View tile;
    private final TextView status;
    private final ImageView icon;
    private final boolean colored;

    WifiTileStatus(Context context, View tile, boolean colored) {
        this.context = context;
        this.tile = tile;
        this.colored = colored;
        status = tile.findViewById(R.id.quickWifiStatus);
        icon = tile.findViewById(R.id.quickWifiIcon);
    }

    void start() {
        IntentFilter filter = new IntentFilter(WifiManager.RSSI_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(this, filter, Context.RECEIVER_NOT_EXPORTED);
        else context.registerReceiver(this, filter);
        update();
    }

    void stop() {
        context.unregisterReceiver(this);
    }

    @Override public void onReceive(Context ignored, Intent intent) {
        if (isInitialStickyBroadcast()) return;   // the state as it was when start() looked
        update();
    }

    @SuppressWarnings("deprecation")
    private void update() {
        ConnectivityManager cm = context.getSystemService(ConnectivityManager.class);
        boolean wifi = false;
        boolean ethernet = false;
        if (cm != null) {
            for (Network network : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                if (caps == null || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                wifi |= caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
                ethernet |= caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
            }
        }
        int label = ethernet ? R.string.quick_wired : R.string.quick_disconnected;
        int normal = ethernet ? 0xFFC8D6EA : 0xFFFFABA7;
        int focused = ethernet ? 0xFF384E69 : 0xFF8E2927;
        if (wifi) {
            WifiManager manager = context.getApplicationContext().getSystemService(WifiManager.class);
            WifiInfo info = manager == null ? null : manager.getConnectionInfo();
            int rssi = info == null ? -127 : info.getRssi();
            if (rssi <= -127 || rssi >= 0) {
                label = R.string.quick_connected;
                normal = 0xFFC8D6EA;
                focused = 0xFF384E69;
            } else {
                int level = WifiManager.calculateSignalLevel(rssi, 5);
                label = level >= 3 ? R.string.quick_strong : level == 2 ? R.string.quick_fair : R.string.quick_weak;
                normal = level >= 3 ? 0xFF82E6B6 : level == 2 ? 0xFFFFD391 : 0xFFFFABA7;
                focused = level >= 3 ? 0xFF126047 : level == 2 ? 0xFF81500D : 0xFF8E2927;
            }
        }
        ColorStateList tint = colored ? new ColorStateList(
                new int[][] {new int[] {android.R.attr.state_focused}, new int[] {}},
                new int[] {focused, normal}) : context.getColorStateList(R.color.quick_ink);
        icon.setImageTintList(tint);
        icon.setImageResource(!wifi && ethernet ? R.drawable.ic_ethernet : R.drawable.ic_wifi);
        status.setTextColor(tint);
        status.setText(label);
        tile.setContentDescription(context.getString(R.string.wifi) + ", " + context.getString(label));
    }
}
