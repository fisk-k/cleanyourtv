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
 * clock has no wallpaper), its darkening, how long it lasts and whether Home's clock is a 24-hour one.
 * Without ?previous= it is the picture Home is showing.
 */
public final class ClockWallpaperProvider extends ContentProvider {
    private final Random random = new Random();

    @Override public boolean onCreate() { return true; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        if (!"/next".equals(uri.getPath())) throw new IllegalArgumentException("Unknown collection");
        MatrixCursor row = new MatrixCursor(new String[]{"name", "dim", "minutes", "hour24"});
        Config config = Config.load(getContext());
        File file = null;
        if (config.clockWallpaper && config.wallpaperEnabled && !config.wallpapers.isEmpty()) {
            String previous = uri.getQueryParameter("previous");
            if (previous == null) {
                file = WallpaperRotation.find(config.wallpapers, getContext()
                        .getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE).getString("image", ""));
            }
            if (file == null) file = WallpaperRotation.pick(config.wallpapers, previous, config.wallpaperOrder, random);
        }
        row.addRow(new Object[]{file == null ? null : file.getName(), config.clockWallpaperDim,
                config.wallpapers.size() > 1 ? config.wallpaperRotationMinutes : 0,
                ClockFormat.is24(getContext(), config.clockFormat) ? 1 : 0});
        return row;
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
