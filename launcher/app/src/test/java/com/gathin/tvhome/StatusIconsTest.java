package com.gathin.tvhome;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.media.AudioDeviceInfo;
import android.view.KeyEvent;

import org.junit.Test;

/** Plain JVM tests for status_icons and for the keys that leave the wallpaper alone on screen. */
public class StatusIconsTest {
    @Test
    public void onlyABatteryKnownToBeLow() {
        assertTrue(StatusIcons.low(0.2f));
        assertTrue(StatusIcons.low(0.03f));
        assertFalse(StatusIcons.low(0.21f));
        assertFalse("0 is what a remote that does not know says", StatusIcons.low(0f));
        assertFalse(StatusIcons.low(-1f));
        assertFalse(StatusIcons.low(Float.NaN));
    }

    @Test
    public void headphonesAreNotTheTvsOwnOutputs() {
        assertTrue(StatusIcons.personal(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP));
        assertTrue(StatusIcons.personal(AudioDeviceInfo.TYPE_WIRED_HEADPHONES));
        assertFalse(StatusIcons.personal(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
        assertFalse(StatusIcons.personal(AudioDeviceInfo.TYPE_HDMI));
        assertFalse(StatusIcons.personal(AudioDeviceInfo.TYPE_HDMI_ARC));
        assertFalse(StatusIcons.personal(AudioDeviceInfo.TYPE_LINE_DIGITAL));
    }

    @Test
    public void volumeAndPlaybackKeysDoNotBringHomeBack() {
        assertTrue(RemoteKeys.isPlaybackKey(KeyEvent.KEYCODE_VOLUME_UP));
        assertTrue(RemoteKeys.isPlaybackKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE));
        assertFalse(RemoteKeys.isPlaybackKey(KeyEvent.KEYCODE_DPAD_CENTER));
        assertFalse(RemoteKeys.isPlaybackKey(KeyEvent.KEYCODE_BACK));
        assertFalse(RemoteKeys.isPlaybackKey(KeyEvent.KEYCODE_CHANNEL_UP));
    }
}
