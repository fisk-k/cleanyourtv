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
    /** What the picture is called, for whoever asks; null when Home does not say. */
    final String title;
    /** How dark the picture is made, 0 to 255. */
    final int shade;
    /** Minutes until the next picture; 0 keeps this one. */
    final int minutes;
    /** Where the picture's horizon is (Horizon.read); null when the clock goes over all of it. */
    final String horizon;

    private HomeFeed(boolean hour24, String name, String title, Bitmap picture, int shade, int minutes, String horizon) {
        this.hour24 = hour24;
        this.horizon = picture == null ? null : horizon;
        this.title = title;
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
                String title = row.getColumnCount() > 4 ? row.getString(4) : null;   // older launchers do not name it
                String horizon = row.getColumnCount() > 5 ? row.getString(5) : null;
                return new HomeFeed(row.getInt(3) == 1, name, title, picture, row.getInt(1) * 255 / 100, row.getInt(2), horizon);
            }
        } catch (RuntimeException unavailable) {
            // No launcher, an older one, or no permission: the clock stands on its own.
        }
        return new HomeFeed(DateFormat.is24HourFormat(ctx), null, null, null, 0, 0, null);
    }

    /** What an app on the TV is playing, "song  \u00B7  artist"; null when nothing is, or Home does not say. */
    static String playing(Context ctx) {
        try (Cursor row = ctx.getContentResolver().query(Uri.parse(FEED + "now"), null, null, null, null)) {
            if (row == null || !row.moveToFirst()) return null;
            return row.isNull(1) ? row.getString(0) : row.getString(0) + "  \u00B7  " + row.getString(1);
        } catch (RuntimeException unavailable) {
            return null;   // no launcher, or one from before it said
        }
    }

    /**
     * Degrees, WMO weather code and 1 by day or 0 by night, for the city Home tells the weather of; null when it does not. It may
     * wait for the network, which is another add-on's: this one never goes online.
     */
    static int[] weather(Context ctx) {
        try (Cursor row = ctx.getContentResolver().query(Uri.parse(FEED + "weather"), null, null, null, null)) {
            return row == null || !row.moveToFirst() ? null : new int[]{row.getInt(0), row.getInt(1), row.getInt(2)};
        } catch (RuntimeException unavailable) {
            return null;   // as above
        }
    }

    /** A picture already seen, with everything else as it was then; its {@code picture} is null when it is gone. */
    static HomeFeed again(Context ctx, HomeFeed seen) {
        return new HomeFeed(seen.hour24, seen.name, seen.title, decode(ctx, seen.name), seen.shade, seen.minutes, seen.horizon);
    }

    /** The same answer without its pixels, to remember it by. */
    HomeFeed withoutPicture() {
        return new HomeFeed(this);
    }

    private HomeFeed(HomeFeed of) {
        hour24 = of.hour24;
        name = of.name;
        title = of.title;
        picture = null;
        shade = of.shade;
        minutes = of.minutes;
        horizon = of.horizon;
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
