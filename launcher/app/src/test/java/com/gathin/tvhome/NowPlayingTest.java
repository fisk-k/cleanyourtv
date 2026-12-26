package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.media.session.PlaybackState;

import org.junit.Test;

/** Plain JVM tests for now_playing and panel_notifications: what is worth showing and what is not. */
public class NowPlayingTest {
    private static final long MINUTE = 60_000;

    @Test
    public void whatPlaysAndWhatWasPausedAShortWhileAgo() {
        assertTrue(NowPlaying.worthShowing(PlaybackState.STATE_PLAYING, 500 * MINUTE));
        assertTrue(NowPlaying.worthShowing(PlaybackState.STATE_BUFFERING, 0));
        assertTrue(NowPlaying.worthShowing(PlaybackState.STATE_PAUSED, 5 * MINUTE));
        assertFalse("left behind", NowPlaying.worthShowing(PlaybackState.STATE_PAUSED, 45 * MINUTE));
        assertFalse(NowPlaying.worthShowing(PlaybackState.STATE_STOPPED, 0));
        assertFalse(NowPlaying.worthShowing(PlaybackState.STATE_NONE, 0));
        assertFalse(NowPlaying.worthShowing(PlaybackState.STATE_ERROR, 0));
        assertFalse("paused is not playing", NowPlaying.playing(PlaybackState.STATE_PAUSED));
    }

    @Test
    public void theFirstTextThatSaysSomething() {
        assertEquals("song", NowPlaying.first(null, "  ", " song ", "other"));
        assertNull(NowPlaying.first(null, ""));
        assertNull(NowPlaying.first());
    }

    @Test
    public void notificationsThatAreNews() {
        assertTrue(PanelNotices.shows(0, false, "Update ready"));
        assertTrue(PanelNotices.shows(Notification.FLAG_AUTO_CANCEL, false, "Update ready"));
        assertFalse("something running", PanelNotices.shows(Notification.FLAG_ONGOING_EVENT, false, "Casting"));
        assertFalse(PanelNotices.shows(Notification.FLAG_FOREGROUND_SERVICE | Notification.FLAG_NO_CLEAR, false, "Server"));
        assertFalse("the rows under it say it all", PanelNotices.shows(Notification.FLAG_GROUP_SUMMARY, false, "3 messages"));
        assertFalse("playback has its own card", PanelNotices.shows(0, true, "Song"));
        assertFalse(PanelNotices.shows(0, false, null));
        assertFalse(PanelNotices.shows(0, false, "  "));
    }
}
