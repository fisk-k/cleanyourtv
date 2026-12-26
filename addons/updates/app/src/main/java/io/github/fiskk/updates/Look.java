package io.github.fiskk.updates;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.List;

/** Looks for a new version: on GitHub at most once a day, and otherwise in what was read there last. */
final class Look {
    static final String LAUNCHER = "com.gathin.tvhome";
    private static final String FILE = "myglass.txt";
    private static final long DAY_MS = 22 * 60 * 60_000L, RETRY_MS = 3 * 60 * 60_000L, LATER_MS = 7 * 24 * 60 * 60_000L;

    private Look() {
    }

    /**
     * @param now also when it is not a day yet since the last time; it throws what the network says then
     * @return null while nothing has been published
     */
    static Release release(Context ctx, boolean now) throws IOException {
        SharedPreferences kept = prefs(ctx);
        long clock = System.currentTimeMillis(), next = kept.getLong("next", 0);
        // A clock that was wrong and has been set right: "next" may be years away.
        if (now || clock >= next || next - clock > DAY_MS) {
            kept.edit().putLong("next", clock + RETRY_MS).apply();
            try {
                String text = new String(get(FILE, 32 * 1024, null), StandardCharsets.UTF_8);
                if (Release.read(text) == null) throw new IOException("Not a release");
                kept.edit().putString("text", text).putLong("next", clock + DAY_MS).apply();
            } catch (FileNotFoundException nothingYet) {
                kept.edit().remove("text").putLong("next", clock + DAY_MS).apply();
            } catch (IOException offline) {
                if (now) throw offline;
            }
        }
        return Release.read(kept.getString("text", null));
    }

    /** When it will go online by itself again: about a day after it found out, sooner when it could not. */
    static long next(Context ctx) {
        return prefs(ctx).getLong("next", 0);
    }

    /** What of it is newer than this TV's; nothing when its APKs are not signed as this TV's are, which Android would refuse. */
    static List<Release.Part> newer(Context ctx, Release release) {
        if (release == null || !release.signer.equals(signer(ctx, LAUNCHER))) return Collections.emptyList();
        return release.newer(app -> code(ctx, app), LAUNCHER, ctx.getPackageName());
    }

    static long code(Context ctx, String app) {
        PackageManager pm = ctx.getPackageManager();
        if (pm.checkSignatures(app, ctx.getPackageName()) != PackageManager.SIGNATURE_MATCH) return 0;
        try {
            return code(pm.getPackageInfo(app, 0));
        } catch (PackageManager.NameNotFoundException gone) {
            return 0;
        }
    }

    static long code(PackageInfo app) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? app.getLongVersionCode() : app.versionCode;
    }

    static String name(Context ctx) {
        try {
            return ctx.getPackageManager().getPackageInfo(LAUNCHER, 0).versionName;
        } catch (PackageManager.NameNotFoundException gone) {
            return "";
        }
    }

    // ---- not now ------------------------------------------------------------------------------------

    static void later(Context ctx, Release release) {
        prefs(ctx).edit().putString("later", release.version).putLong("later_until", System.currentTimeMillis() + LATER_MS).apply();
    }

    /** Whether to keep quiet about it on Home for now. */
    static boolean putOff(Context ctx, Release release) {
        long until = prefs(ctx).getLong("later_until", 0) - System.currentTimeMillis();
        return release.version.equals(prefs(ctx).getString("later", null)) && until > 0 && until <= LATER_MS;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("look", Context.MODE_PRIVATE);
    }

    // ---- signatures ---------------------------------------------------------------------------------

    /** The SHA-256 of the certificate an app on this TV is signed with; null when it is not there. */
    static String signer(Context ctx, String app) {
        try {
            return signer(ctx.getPackageManager().getPackageInfo(app, signingFlag()));
        } catch (PackageManager.NameNotFoundException gone) {
            return null;
        }
    }

    static int signingFlag() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    static String signer(PackageInfo app) {
        Signature[] all = app.signatures;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            SigningInfo info = app.signingInfo;
            all = info == null ? null : info.getApkContentsSigners();
        }
        return all == null || all.length != 1 ? null : hex(digest().digest(all[0].toByteArray()));
    }

    static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException never) {
            throw new IllegalStateException(never);
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte one : bytes) out.append(Character.forDigit(one >> 4 & 0xF, 16)).append(Character.forDigit(one & 0xF, 16));
        return out.toString();
    }

    // ---- the network --------------------------------------------------------------------------------

    interface Progress {
        /** @return false to leave it */
        boolean read(int bytes);
    }

    /** A file of the latest version published, from the one address there is. */
    static byte[] get(String file, int most, Progress progress) throws IOException {
        HttpURLConnection line = (HttpURLConnection) new URL(BuildConfig.RELEASES + file).openConnection();
        line.setConnectTimeout(8_000);
        line.setReadTimeout(12_000);
        line.setRequestProperty("User-Agent", "MyGlassUpdates/1.0");   // Android's own names the TV's model
        try {
            int answer = line.getResponseCode();
            if (answer == HttpURLConnection.HTTP_NOT_FOUND) throw new FileNotFoundException(file);
            if (answer != HttpURLConnection.HTTP_OK) throw new IOException("Answered " + answer);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = line.getInputStream()) {
                byte[] block = new byte[16 * 1024];
                for (int n; (n = in.read(block)) > 0; ) {
                    if (out.size() + n > most) throw new IOException("Longer than " + most);
                    out.write(block, 0, n);
                    if (progress != null && !progress.read(n)) throw new IOException("Left");
                }
            }
            return out.toByteArray();
        } finally {
            line.disconnect();
        }
    }
}
