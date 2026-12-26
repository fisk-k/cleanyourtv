package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * What the owner has put on an app's tile in place of its own banner: a picture sent from a phone, or the app's icon. They
 * have a folder of their own, like the added wallpapers, so pushing a theme leaves them alone.
 */
final class AppPictures {
    /** A tile on a 1080p TV. */
    static final int WIDE = 360, HIGH = 202;
    private static final String FOLDER = "my-app-pictures", PICTURE = ".picture", ICON = ".icon";
    private static final int MOST_BYTES = 10 << 20;

    private final Context ctx;
    private final Set<String> kept;

    /** What there is at this moment, to be asked for every tile without going back to the disk. */
    AppPictures(Context ctx) {
        this.ctx = ctx;
        String[] names = folder(ctx).list();
        kept = names == null ? new HashSet<>() : new HashSet<>(Arrays.asList(names));
    }

    private static File folder(Context ctx) {
        return new File(ctx.getFilesDir(), FOLDER);
    }

    boolean changed(String pkg) {
        return kept.contains(pkg + PICTURE) || kept.contains(pkg + ICON);
    }

    /** Whether the tile is to show the app's icon. */
    boolean icon(String pkg) {
        return kept.contains(pkg + ICON);
    }

    /** The picture put on the tile, or null. */
    Drawable of(String pkg) {
        if (!kept.contains(pkg + PICTURE)) return null;
        Bitmap picture = BitmapFactory.decodeFile(new File(folder(ctx), pkg + PICTURE).getPath());
        return picture == null ? null : new BitmapDrawable(ctx.getResources(), picture);
    }

    /** The app's own banner again. */
    static void forget(Context ctx, String pkg) {
        for (String kind : new String[] {PICTURE, ICON}) new File(folder(ctx), pkg + kind).delete();
    }

    static boolean useIcon(Context ctx, String pkg) {
        forget(ctx, pkg);
        folder(ctx).mkdirs();
        try {
            return new File(folder(ctx), pkg + ICON).createNewFile();
        } catch (IOException e) {
            return false;
        }
    }

    /** Keeps the picture, cut to a tile's shape and size. Not for the main thread. */
    static boolean take(Context ctx, String pkg, InputStream from) {
        File folder = folder(ctx), sent = new File(folder, "sent.tmp"), made = new File(folder, "made.tmp");
        folder.mkdirs();
        try {
            try (InputStream in = from; OutputStream out = new FileOutputStream(sent)) {
                byte[] block = new byte[16 * 1024];
                int total = 0;
                for (int n; (n = in.read(block)) > 0; out.write(block, 0, n)) {
                    if ((total += n) > MOST_BYTES) throw new IOException("Over 10 MB");
                }
            }
            Bitmap tile = cut(sent);
            if (tile == null) throw new IOException("Not a picture");
            try (OutputStream out = new FileOutputStream(made)) {
                tile.compress(tile.hasAlpha() ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 92, out);
            }
            forget(ctx, pkg);
            return made.renameTo(new File(folder, pkg + PICTURE));
        } catch (IOException | OutOfMemoryError failure) {
            Log.w("TvHome", "Could not keep the picture for " + pkg, failure);
            return false;
        } finally {
            sent.delete();
            made.delete();
        }
    }

    private static Bitmap cut(File picture) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(picture.getPath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inSampleSize = 1;
        while (options.outWidth / (options.inSampleSize * 2) >= WIDE && options.outHeight / (options.inSampleSize * 2) >= HIGH) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        Bitmap whole = BitmapFactory.decodeFile(picture.getPath(), options);
        if (whole == null) return null;
        int[] part = middle(whole.getWidth(), whole.getHeight());
        Bitmap tile = Bitmap.createBitmap(WIDE, HIGH, Bitmap.Config.ARGB_8888);
        tile.setHasAlpha(whole.hasAlpha());
        new android.graphics.Canvas(tile).drawBitmap(whole, new Rect(part[0], part[1], part[2], part[3]), new Rect(0, 0, WIDE, HIGH),
                new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
        whole.recycle();
        return tile;
    }

    /** The largest part of a picture of this size that has a tile's shape, from its middle: left, top, right, bottom. */
    static int[] middle(int wide, int high) {
        int w = Math.min(wide, Math.round(high * (float) WIDE / HIGH)), h = Math.min(high, Math.round(wide * (float) HIGH / WIDE));
        int left = (wide - w) / 2, top = (high - h) / 2;
        return new int[] {left, top, left + w, top + h};
    }
}
