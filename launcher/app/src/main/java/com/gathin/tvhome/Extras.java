package com.gathin.tvhome;

import android.content.SharedPreferences;

/**
 * What MyGlass can do beyond CleanYourTV's own options. {@link Config} reads them like all the others, off in
 * res/values/config.xml until a theme's config.json or Launcher settings turns them on; they are kept together here so
 * that taking in a newer launcher does not mean threading each of them through Config's constructor again.
 */
final class Extras {
    static final String IDLE_PICTURE_KEY = "home_idle_picture_seconds";
    static final String BY_LIGHT_KEY = "wallpaper_by_light";
    static final String TINT_KEY = "wallpaper_tint";
    static final String STATUS_KEY = "status_icons";
    static final String TILT_KEY = "tile_tilt";
    static final String SOUNDS_KEY = "nav_sounds";
    static final String NOW_KEY = "now_playing";
    static final String NOTICES_KEY = "panel_notifications";
    static final String RECENT_KEY = "recent_apps";
    static final String WEATHER_KEY = "home_weather";
    static final String APP_CONTENT_KEY = "app_content";
    static final String CONTINUE_KEY = "continue_watching";
    static final String HALO_KEY = "focus_halo";
    static final String CORNERS_KEY = "tile_corners";
    static final String DEPTH_KEY = "clock_depth";
    static final String REMOTE_KEY = "phone_remote";
    static final String VOLUME_KEY = "volume_bar";
    /** Config's own too, set in Launcher settings: a held volume key goes on after a first press. */
    static final String HOLD_KEY = "volume_pauses_filter";
    /** Config's own keys that "Look" sets (LookPanel): they are read with the rest of Config, and cleared with these. */
    static final String GLASS_KEY = "glass_style", WHITE_KEY = "cinematic_white_focus", COLOUR_KEY = "app_glow", BAND_KEY = "dock_band", TITLE_KEY = "dock_title",
            DOTS_KEY = "cinematic_dots";
    static final String[] CORNERS = {"round", "soft", "square"};
    /** What Launcher settings can set over the theme, as Config's own list. */
    static final String[] ON_TV_KEYS = {IDLE_PICTURE_KEY, BY_LIGHT_KEY, TINT_KEY, STATUS_KEY, TILT_KEY, SOUNDS_KEY,
            NOW_KEY, NOTICES_KEY, RECENT_KEY, WEATHER_KEY, APP_CONTENT_KEY, CONTINUE_KEY, HALO_KEY, CORNERS_KEY, DEPTH_KEY, REMOTE_KEY,
            VOLUME_KEY, HOLD_KEY, GLASS_KEY, WHITE_KEY, COLOUR_KEY, BAND_KEY, TITLE_KEY, DOTS_KEY};

    static final Extras NONE = new Extras(0, false, false, false, false, false, false, false, false, false, false, false, false, false, true, "round", false,
            java.util.Collections.emptyMap(), false, false);

    /** Seconds without a key before Home shows its picture alone; 0 never does. */
    final int idlePictureSeconds;
    /** The rotation takes the light pictures in the morning and the dark ones at night (WallpaperLight). */
    final boolean wallpaperByLight;
    /** cool_glass takes the main colour of the picture behind it (Tone). */
    final boolean wallpaperTint;
    /** On Home, Channel Up shows the next wallpaper and Channel Down the one before. */
    final boolean wallpaperChannelKeys;
    /** No internet, the sleep timer, headphones and a remote low on battery, beside Home's buttons while they last. */
    final boolean statusIcons;
    /** The focused app turns a little the way focus came in, with its highlight. */
    final boolean tileTilt;
    /** A tick as focus moves and two notes as an app opens (Sounds). */
    final boolean navSounds;
    /** A power button in the quick panel: turn the TV off now, or restart it. */
    final boolean panelPower;
    /** What an app plays: on Home under the clock, in the quick panel with its buttons, and on the clock (NowPlaying). */
    final boolean nowPlaying;
    /** The TV's notifications in the quick panel (PanelNotices). */
    final boolean panelNotifications;
    /** Pressing Home twice opens the apps opened last (RecentApps). */
    final boolean recentApps;
    /** From the Home feed add-on (HomeContent): the weather under the clock, and on the clock add-on. */
    final boolean homeWeather;
    /** Over the dock, what the app with focus lists on the TV, from it too, and what was last played in it here (Played). */
    final boolean appContent;
    /** And under the dock, what is half watched in any app. */
    final boolean continueWatching;
    /** With cool_glass, a light in the colour of the app with focus, behind it (Aura). */
    final boolean focusHalo;
    /** One of {@link #CORNERS}. */
    final String tileCorners;
    /** The Floating Clock add-on comes out from behind the horizon of a picture that has one here. */
    final boolean clockDepth;
    /** Where the horizon of some of the theme's pictures is, by file name, as that add-on reads it (its Horizon). */
    final java.util.Map<String, String> horizons;
    /** A phone may press the TV's buttons, through an add-on signed with this launcher's key (PhoneRemote). */
    final boolean phoneRemote;
    /** The volume in this launcher's glass, over Android's own bar (VolumeBar). */
    final boolean volumeBar;

    private Extras(int idlePictureSeconds, boolean wallpaperByLight, boolean wallpaperTint, boolean wallpaperChannelKeys,
                   boolean statusIcons, boolean tileTilt, boolean navSounds, boolean panelPower, boolean nowPlaying,
                   boolean panelNotifications, boolean recentApps, boolean homeWeather, boolean appContent, boolean continueWatching,
                   boolean focusHalo, String tileCorners, boolean clockDepth, java.util.Map<String, String> horizons,
                   boolean phoneRemote, boolean volumeBar) {
        this.idlePictureSeconds = Math.max(0, idlePictureSeconds);
        this.wallpaperByLight = wallpaperByLight;
        this.wallpaperTint = wallpaperTint;
        this.wallpaperChannelKeys = wallpaperChannelKeys;
        this.statusIcons = statusIcons;
        this.tileTilt = tileTilt;
        this.navSounds = navSounds;
        this.panelPower = panelPower;
        this.nowPlaying = nowPlaying;
        this.panelNotifications = panelNotifications;
        this.recentApps = recentApps;
        this.homeWeather = homeWeather;
        this.appContent = appContent;
        this.continueWatching = continueWatching;
        this.focusHalo = focusHalo;
        this.tileCorners = tileCorners;
        this.clockDepth = clockDepth;
        this.horizons = horizons;
        this.phoneRemote = phoneRemote;
        this.volumeBar = volumeBar;
    }

    /** The theme's values, under what was chosen in Launcher settings, which {@code tv} holds. */
    Extras(SharedPreferences tv, int idlePictureSeconds, boolean wallpaperByLight, boolean wallpaperTint, boolean wallpaperChannelKeys,
           boolean statusIcons, boolean tileTilt, boolean navSounds, boolean panelPower, boolean nowPlaying, boolean panelNotifications,
           boolean recentApps, boolean homeWeather, boolean appContent, boolean continueWatching, boolean focusHalo, String tileCorners,
           boolean clockDepth, java.util.Map<String, String> horizons, boolean phoneRemote, boolean volumeBar) {
        this(tv.getInt(IDLE_PICTURE_KEY, idlePictureSeconds), tv.getBoolean(BY_LIGHT_KEY, wallpaperByLight),
                tv.getBoolean(TINT_KEY, wallpaperTint), wallpaperChannelKeys, tv.getBoolean(STATUS_KEY, statusIcons),
                tv.getBoolean(TILT_KEY, tileTilt), tv.getBoolean(SOUNDS_KEY, navSounds), panelPower,
                tv.getBoolean(NOW_KEY, nowPlaying), tv.getBoolean(NOTICES_KEY, panelNotifications), tv.getBoolean(RECENT_KEY, recentApps),
                tv.getBoolean(WEATHER_KEY, homeWeather), tv.getBoolean(APP_CONTENT_KEY, appContent), tv.getBoolean(CONTINUE_KEY, continueWatching),
                tv.getBoolean(HALO_KEY, focusHalo), tv.getString(CORNERS_KEY, tileCorners),
                tv.getBoolean(DEPTH_KEY, clockDepth), horizons, tv.getBoolean(REMOTE_KEY, phoneRemote), tv.getBoolean(VOLUME_KEY, volumeBar));
    }

    /** How round a tile is with tile_corners at {@code corners}, 1 being the design's; what it does not know is round. */
    static float roundness(String corners) {
        return CORNERS[1].equals(corners) ? 0.5f : CORNERS[2].equals(corners) ? 0.14f : 1f;
    }

    /** Anything that the Home feed add-on is asked for. */
    boolean feed() {
        return homeWeather || appContent || continueWatching;
    }
}
