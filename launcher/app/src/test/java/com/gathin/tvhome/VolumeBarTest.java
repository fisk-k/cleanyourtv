package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

    /** Android's own bar is known by its window, as Android TV 14 names it; the rest of its interface is not the volume. */
    @Test
    public void androidsOwnBarIsKnownByItsWindow() {
        assertTrue(VolumeBar.androids("com.android.systemui", "com.android.systemui.volume.VolumeDialogImpl$CustomDialog"));
        assertFalse(VolumeBar.androids("com.android.systemui", "com.android.systemui.globalactions.GlobalActionsDialog"));
        assertFalse(VolumeBar.androids("com.example.player", "com.example.player.VolumeDialog"));
        assertFalse(VolumeBar.androids(null, null));
    }

    /** Where the keys are kept from the helper, a single step may be a key still held down, which keeps Android's bar there. */
    @Test
    public void itStaysLongerWhenItCannotTellThatTheKeyWasLetGo() {
        int sure = VolumeBar.goes(true, 1, 24, 100), unsure = VolumeBar.goes(false, 1, 24, 100);
        assertTrue(unsure > sure);
        assertEquals("several steps are several presses", sure, VolumeBar.goes(false, 3, 24, 100));
        assertEquals("nothing left to move", unsure, VolumeBar.goes(false, 3, 0, 100));
        assertEquals("nothing left to move", unsure, VolumeBar.goes(false, 3, 100, 100));
        assertEquals("the key says when it is let go", sure, VolumeBar.goes(true, 3, 100, 100));
    }

    /** On a silent TV one press of Volume Down moves it, and brings the sound back a moment later: a single step, still. */
    @Test
    public void theSoundComingBackIsNotOneMoreStep() {
        assertTrue(VolumeBar.stepped(34, 33, false));
        assertFalse("the sound is back", VolumeBar.stepped(0, 34, true));
        assertFalse("the sound is gone", VolumeBar.stepped(35, 0, true));
        assertFalse("nothing left to move", VolumeBar.stepped(0, 0, false));
    }

    /** With the bar off, a volume the launcher moves goes on showing Android's own. */
    @Test
    public void withoutItAndroidShowsItsOwn() {
        assertEquals(AudioManager.FLAG_SHOW_UI, VolumeBar.flags());
    }
}
