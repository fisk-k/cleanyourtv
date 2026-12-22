package io.github.shiruiliu.floatingclock;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.text.format.DateFormat;
import android.util.DisplayMetrics;

/**
 * One answer from the launcher's ClockWallpaperProvider: the picture to draw behind the clock and Home's clock format.
 * Without the launcher, or with one that has no such feed, the clock keeps its glow and the TV's own format.
 * Reads a file and decodes it: call it off the main thread.
 */
final class HomeFeed {
    private static final String FEED = "content://com.gathin.tvhome.clockwallpapers/";

    final boolean hour24;
    /** The picture's name and pixels; both null when there is none to show. */
    final String name;
    final Bitmap picture;
    /** How dark the picture is made, 0 to 255. */
    final int shade;
    /** Minutes until the next picture; 0 keeps this one. */
    final int minutes;

    private HomeFeed(boolean hour24, String name, Bitmap picture, int shade, int minutes) {
        this.hour24 = hour24;
        this.name = picture == null ? null : name;
        this.picture = picture;
        this.shade = shade;
        this.minutes = picture == null ? 0 : minutes;
    }

    /** previous is the picture on screen, or null for the one Home is showing. */
    static HomeFeed read(Context ctx, String previous) {
        Uri next = Uri.parse(FEED + "next");
        if (previous != null) next = next.buildUpon().appendQueryParameter("previous", previous).build();
        try (Cursor row = ctx.getContentResolver().query(next, null, null, null, null)) {
            if (row != null && row.moveToFirst()) {
                String name = row.getString(0);
                Bitmap picture = name == null ? null : decode(ctx, name);
                return new HomeFeed(row.getInt(3) == 1, name, picture, row.getInt(1) * 255 / 100, row.getInt(2));
            }
        } catch (RuntimeException unavailable) {
            // No launcher, an older one, or no permission: the clock stands on its own.
        }
        return new HomeFeed(DateFormat.is24HourFormat(ctx), null, null, 0, 0);
    }

    /** At screen size in RGB_565 (under 2 MB at 720p), like the launcher's own clock. */
    private static Bitmap decode(Context ctx, String name) {
        Uri uri = Uri.parse(FEED + "image").buildUpon().appendPath(name).build();
        try (ParcelFileDescriptor file = ctx.getContentResolver().openFileDescriptor(uri, "r")) {
            if (file == null) return null;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFileDescriptor(file.getFileDescriptor(), null, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) return null;
            DisplayMetrics screen = ctx.getResources().getDisplayMetrics();
            float cover = Math.max((float) screen.widthPixels / options.outWidth,
                    (float) screen.heightPixels / options.outHeight);
            options.inJustDecodeBounds = false;
            options.inSampleSize = sampleSize(cover);
            if (cover * options.inSampleSize < 1f) {
                options.inScaled = true;
                options.inDensity = options.outWidth / options.inSampleSize;
                options.inTargetDensity = Math.round(options.outWidth * cover);
            }
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap picture = BitmapFactory.decodeFileDescriptor(file.getFileDescriptor(), null, options);
            if (picture != null) picture.setDensity(Bitmap.DENSITY_NONE);   // drawn pixel for pixel
            return picture;
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }

    /** The largest power of two that still leaves the picture at least as big as the screen. */
    static int sampleSize(float cover) {
        int sample = 1;
        while (cover * sample * 2 <= 1f) sample *= 2;
        return sample;
    }
}
