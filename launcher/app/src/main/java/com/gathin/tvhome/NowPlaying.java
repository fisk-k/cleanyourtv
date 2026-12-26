package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * now_playing: the song or the film an app is playing, as that app describes it to Android, and the few things that can be
 * asked of it. Android shows them only to an app with notification access (GuardRevival), and they stay on the TV.
 */
final class NowPlaying {
    interface Listener {
        /** @param track null when nothing plays */
        void onNowPlaying(Track track);
    }

    /** Something paused for longer than this has been left behind. */
    private static final long LEFT_BEHIND_MS = 30 * 60_000;
    private static final int ART = 180;

    static final class Track {
        final String title, by, app;
        /** The cover, small; null when the app gives none. */
        final Bitmap art;
        final boolean playing;
        final boolean previous, next;
        private final MediaController controller;

        private Track(MediaController controller, MediaMetadata about, PlaybackState state, Track before) {
            this.controller = controller;
            app = controller.getPackageName();
            title = title(about);
            by = by(about);
            playing = playing(state.getState());
            previous = (state.getActions() & PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0;
            next = (state.getActions() & PlaybackState.ACTION_SKIP_TO_NEXT) != 0;
            // The same song tells of itself at every pause: its cover is made small once.
            art = before != null && before.art != null && sameThing(before) ? before.art : small(about);
        }

        private boolean sameThing(Track other) {
            return other != null && app.equals(other.app) && title.equals(other.title) && Objects.equals(by, other.by);
        }

        /** Whether there is nothing in {@code other} to draw again. */
        boolean looksLike(Track other) {
            return sameThing(other) && playing == other.playing && previous == other.previous && next == other.next && art == other.art;
        }

        void playOrPause() {
            if (playing) controller.getTransportControls().pause();
            else controller.getTransportControls().play();
        }

        void skip(int way) {
            if (way > 0) controller.getTransportControls().skipToNext();
            else controller.getTransportControls().skipToPrevious();
        }

        private static Bitmap small(MediaMetadata about) {
            Bitmap art = cover(about);
            float scale = art == null ? 1f : ART / (float) Math.min(art.getWidth(), art.getHeight());
            if (scale >= 1f) return art;
            return Bitmap.createScaledBitmap(art, Math.round(art.getWidth() * scale), Math.round(art.getHeight() * scale), true);
        }
    }

    private final MediaSessionManager manager;
    private final ComponentName access;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private MediaController watched;
    private Track track;
    private boolean listening;
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = this::choose;
    private final MediaController.Callback changes = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            tell();
        }

        @Override
        public void onMetadataChanged(MediaMetadata about) {
            tell();
        }

        @Override
        public void onSessionDestroyed() {
            choose(active());
        }
    };

    NowPlaying(Context context, Listener listener) {
        manager = context.getApplicationContext().getSystemService(MediaSessionManager.class);
        access = new ComponentName(context, GuardRevival.class);
        this.listener = listener;
    }

    /** Whether this launcher has the notification access that Android asks for. */
    static boolean allowed(Context context) {
        String on = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        ComponentName ours = new ComponentName(context, GuardRevival.class);
        return on != null && (on.contains(ours.flattenToString()) || on.contains(ours.flattenToShortString()));
    }

    /** What plays at this moment, for whoever only asks once; null for nothing. */
    static Track now(Context context) {
        NowPlaying once = new NowPlaying(context, null);
        MediaController best = best(once.active());
        return best == null ? null : track(best, null);
    }

    void start() {
        if (listening || manager == null) return;
        try {
            manager.addOnActiveSessionsChangedListener(sessions, access, handler);
        } catch (SecurityException noAccess) {
            return;
        }
        listening = true;
        choose(active());
    }

    void stop() {
        if (!listening) return;
        listening = false;
        manager.removeOnActiveSessionsChangedListener(sessions);
        if (watched != null) watched.unregisterCallback(changes);
        watched = null;
    }

    Track track() {
        return track;
    }

    private List<MediaController> active() {
        try {
            return manager == null ? Collections.emptyList() : manager.getActiveSessions(access);
        } catch (SecurityException noAccess) {
            return Collections.emptyList();
        }
    }

    private void choose(List<MediaController> controllers) {
        if (!listening) return;
        MediaController best = best(controllers == null ? Collections.emptyList() : controllers);
        boolean same = best != null && watched != null && best.getSessionToken().equals(watched.getSessionToken());
        if (!same) {
            if (watched != null) watched.unregisterCallback(changes);
            watched = best;
            if (best != null) best.registerCallback(changes, handler);
        }
        tell();
    }

    private void tell() {
        if (!listening) return;
        Track now = watched == null ? null : track(watched, track);
        if (now == null ? track == null : now.looksLike(track)) return;
        track = now;
        listener.onNowPlaying(now);
    }

    /** The one that plays, or else the first that was paused a short while ago. Android lists the latest first. */
    private static MediaController best(List<MediaController> controllers) {
        MediaController paused = null;
        for (MediaController controller : controllers) {
            if (!shows(controller.getPlaybackState(), controller.getMetadata())) continue;
            if (playing(controller.getPlaybackState().getState())) return controller;
            if (paused == null) paused = controller;
        }
        return paused;
    }

    private static boolean shows(PlaybackState state, MediaMetadata about) {
        return state != null && about != null && title(about) != null
                && worthShowing(state.getState(), SystemClock.elapsedRealtime() - state.getLastPositionUpdateTime());
    }

    static String title(MediaMetadata about) {
        return first(about.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE), about.getString(MediaMetadata.METADATA_KEY_TITLE));
    }

    static String by(MediaMetadata about) {
        return first(about.getString(MediaMetadata.METADATA_KEY_ARTIST), about.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
                about.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST), about.getString(MediaMetadata.METADATA_KEY_ALBUM));
    }

    /** As large as the app gives it; null when it gives none. */
    static Bitmap cover(MediaMetadata about) {
        for (String key : new String[] {MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON}) {
            Bitmap art = about.getBitmap(key);
            if (art != null && art.getWidth() > 0 && art.getHeight() > 0) return art;
        }
        return null;
    }

    private static Track track(MediaController controller, Track before) {
        PlaybackState state = controller.getPlaybackState();
        MediaMetadata about = controller.getMetadata();
        return shows(state, about) ? new Track(controller, about, state, before) : null;
    }

    static boolean playing(int state) {
        switch (state) {
            case PlaybackState.STATE_PLAYING: case PlaybackState.STATE_BUFFERING: case PlaybackState.STATE_CONNECTING:
            case PlaybackState.STATE_FAST_FORWARDING: case PlaybackState.STATE_REWINDING: case PlaybackState.STATE_SKIPPING_TO_NEXT:
            case PlaybackState.STATE_SKIPPING_TO_PREVIOUS: case PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM:
                return true;
            default:
                return false;
        }
    }

    /** @param since how long ago the app last told of a change, in milliseconds */
    static boolean worthShowing(int state, long since) {
        return playing(state) || state == PlaybackState.STATE_PAUSED && since < LEFT_BEHIND_MS;
    }

    /** The first text there is; null when there is none. */
    static String first(String... texts) {
        for (String text : texts) if (text != null && !text.trim().isEmpty()) return text.trim();
        return null;
    }
}
