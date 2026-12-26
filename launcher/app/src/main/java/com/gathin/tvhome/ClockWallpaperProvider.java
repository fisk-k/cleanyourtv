package com.gathin.tvhome;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;
import java.util.Random;

/**
 * Read-only feed for the signed clock add-on: /next answers one row with the picture to show (name null when the
 * clock has no wallpaper), its darkening, how long it lasts, whether Home's clock is a 24-hour one, what the picture is
 * called and, with clock_depth, where its horizon is.
 * Without ?previous= it is the picture Home is showing. /now answers what an app is playing, and /weather the sky over
 * the city of the Home feed add-on, as that add-on tells it.
 */
public final class ClockWallpaperProvider extends ContentProvider {
    private final Random random = new Random();

    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        if ("/now".equals(uri.getPath())) return now();
        if ("/weather".equals(uri.getPath())) return weather();
        if (!"/next".equals(uri.getPath())) throw new IllegalArgumentException("Unknown collection");
        MatrixCursor row = new MatrixCursor(new String[]{"name", "dim", "minutes", "hour24", "title", "horizon"});
        Config config = Config.load(getContext());
        File file = null;
        if (config.clockWallpaper && config.wallpaperEnabled && !config.wallpapers.isEmpty()) {
            String previous = uri.getQueryParameter("previous");
            if (previous == null) {
                file = WallpaperRotation.find(config.wallpapers, getContext()
                        .getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE).getString("image", ""));
            }
            if (file == null) file = next(config, previous);
        }
        row.addRow(new Object[]{file == null ? null : file.getName(), config.clockWallpaperDim,
                config.wallpapers.size() > 1 ? config.wallpaperRotationMinutes : 0,
                ClockFormat.is24(getContext(), config.clockFormat) ? 1 : 0,
                file == null ? null : WallpaperCaptions.title(file.getName(), WallpaperShelf.names(Config.dir(getContext()))),
                file == null || !config.extras.clockDepth ? null : config.extras.horizons.get(file.getName())});
        return row;
    }

    /** What plays at this moment, for the clock to say: no row when nothing does, or now_playing is off. */
    private Cursor now() {
        MatrixCursor row = new MatrixCursor(new String[]{"title", "by"});
        Context context = getContext();
        if (!Config.current(context).extras.nowPlaying) return row;
        long identity = android.os.Binder.clearCallingIdentity();   // the access to what plays is this app's, not the clock's
        try {
            NowPlaying.Track track = NowPlaying.now(context);
            if (track != null && track.playing) row.addRow(new Object[]{track.title, track.by});
        } finally {
            android.os.Binder.restoreCallingIdentity(identity);
        }
        return row;
    }

    /** No row without the add-on or a city, or with home_weather off. It may wait for the network: the clock asks from a thread. */
    private Cursor weather() {
        MatrixCursor row = new MatrixCursor(new String[]{"degrees", "code", "day"});
        Context context = getContext();
        if (!Config.current(context).extras.homeWeather) return row;
        long identity = android.os.Binder.clearCallingIdentity();   // the add-on answers this app, not the clock
        try {
            Weather weather = HomeFeed.weatherNow(context);
            if (weather != null) row.addRow(new Object[]{weather.degrees, weather.code, weather.day ? 1 : 0});
        } finally {
            android.os.Binder.restoreCallingIdentity(identity);
        }
        return row;
    }

    /** The clock takes the same turns as Home: what one has shown the other leaves for the next round. */
    private File next(Config config, String previous) {
        Context context = getContext();
        boolean byLight = config.extras.wallpaperByLight && config.wallpaperMoods.isEmpty();
        List<java.util.Set<String>> suited = !byLight ? java.util.Collections.emptyList()
                : WallpaperTurns.suited(WallpaperLight.groups(context, config.wallpapers), WallpaperMood.now(context));
        File file = WallpaperTurns.next(config.wallpapers, WallpaperTurns.seen(context), previous, config.wallpaperOrder, suited, random);
        if (file == null) return config.wallpapers.isEmpty() ? null : config.wallpapers.get(0);   // the only one there is
        WallpaperTurns.mark(context, config.wallpapers, file.getName());
        return file;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        List<String> parts = uri.getPathSegments();
        if (!"r".equals(mode) || parts.size() != 2 || !"image".equals(parts.get(0))) throw new FileNotFoundException();
        Config config = Config.load(getContext());
        if (config.clockWallpaper && config.wallpaperEnabled) {
            for (File candidate : config.wallpapers) {
                if (candidate.getName().equals(parts.get(1))) {
                    return ParcelFileDescriptor.open(candidate, ParcelFileDescriptor.MODE_READ_ONLY);
                }
            }
        }
        throw new FileNotFoundException();
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
}
