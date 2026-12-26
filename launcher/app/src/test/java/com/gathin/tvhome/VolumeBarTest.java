package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import android.media.AudioManager;

import org.junit.Test;

public class VolumeBarTest {
    @Test
    public void theLightStandsAtTheVolume() {
        assertEquals(0.51f, VolumeBar.level(51, 100), 0.0001f);
        assertEquals(1f, VolumeBar.level(15, 15), 0f);
        assertEquals(0f, VolumeBar.level(0, 100), 0f);
        assertEquals("never past the top", 1f, VolumeBar.level(30, 25), 0f);
        assertEquals("a TV that gives no range", 0f, VolumeBar.level(7, 0), 0f);
    }

    /** With the bar off, a volume the launcher moves goes on showing Android's own. */
    @Test
    public void withoutItAndroidShowsItsOwn() {
        assertEquals(AudioManager.FLAG_SHOW_UI, VolumeBar.flags());
    }
}
