package io.github.fiskk.homefeed;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/** The pictures of what apps list, made as tall as Home draws them and kept, so each is fetched once. */
final class Pictures {
    private static final int LARGEST = 8 << 20, KEPT = 240;

    private Pictures() {
    }

    /** The picture at {@code address}, {@code high} pixels tall. Waits for the network when it is not here yet. */
    static File get(Context context, String address, int high) throws IOException {
        File folder = new File(context.getCacheDir(), "pictures");
        File file = new File(folder, name(address, high));
        if (file.exists()) {
            file.setLastModified(System.currentTimeMillis());   // the ones not looked at for longest go first
            return file;
        }
        byte[] bytes = fetch(context, address);
        Bitmap picture = fit(bytes, high);
        if (picture == null) throw new IOException("Not a picture");
        folder.mkdirs();
        File part = File.createTempFile("part", null, folder);
        try (OutputStream out = new FileOutputStream(part)) {
            picture.compress(picture.hasAlpha() ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 88, out);
        }
        picture.recycle();
        if (!part.renameTo(file)) throw new IOException("Cannot keep it");
        trim(folder);
        return file;
    }

    static String name(String address, int high) {
        try {
            byte[] sum = MessageDigest.getInstance("SHA-1").digest(address.getBytes(StandardCharsets.UTF_8));
            return new BigInteger(1, sum).toString(36) + "-" + high;
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static byte[] fetch(Context context, String address) throws IOException {
        String scheme = String.valueOf(Uri.parse(address).getScheme());
        if (scheme.startsWith("http")) return Net.get(address, LARGEST);
        // Some apps lend theirs themselves (Jellyfin) or keep them inside (Spotify's own cover).
        if (!scheme.equals("content") && !scheme.equals("android.resource")) throw new IOException("Not fetched: " + scheme);
        try (InputStream in = context.getContentResolver().openInputStream(Uri.parse(address))) {
            if (in == null) throw new IOException("Not lent");
            return Net.read(in, LARGEST);
        } catch (RuntimeException refused) {
            throw new IOException(refused);
        }
    }

    private static Bitmap fit(byte[] bytes, int high) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inSampleSize = sample(options.outHeight, high);
        options.inJustDecodeBounds = false;
        Bitmap full = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (full == null || full.getHeight() <= high) return full;
        Bitmap small = Bitmap.createScaledBitmap(full, Math.max(1, Math.round(full.getWidth() * (float) high / full.getHeight())), high, true);
        if (small != full) full.recycle();
        return small;
    }

    /** The largest power of two that still leaves it as tall as asked for. */
    static int sample(int has, int wanted) {
        int sample = 1;
        while (has / (sample * 2) >= wanted) sample *= 2;
        return sample;
    }

    private static void trim(File folder) {
        File[] files = folder.listFiles();
        if (files == null || files.length <= KEPT) return;
        Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (int i = 0; i < files.length - KEPT; i++) files[i].delete();
    }
}
