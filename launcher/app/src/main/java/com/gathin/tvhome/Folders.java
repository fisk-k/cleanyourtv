package com.gathin.tvhome;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Several apps behind one tile. Each folder has a key like an app's, so it is moved and kept in the owner's order (Order) as
 * they are; an app that has been taken off the TV keeps its place in it, for when it comes back.
 */
final class Folders {
    private static final String PREFS = "folders", ALL = "all", CLASS = "folder-";

    static final class Folder {
        final int id;
        String name;
        /** Packages, in the order they were put in. */
        final List<String> apps = new ArrayList<>();

        Folder(int id, String name) {
            this.id = id;
            this.name = name;
        }

        ComponentName component(Context ctx) {
            return new ComponentName(ctx, CLASS + id);
        }
    }

    private Folders() {
    }

    static List<Folder> load(Context ctx) {
        return read(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ALL, ""));
    }

    static void save(Context ctx, List<Folder> folders) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ALL, write(folders)).apply();
    }

    /** One folder to a line: its number, its name and its apps, with tabs between them and commas between the apps. */
    static List<Folder> read(String text) {
        List<Folder> out = new ArrayList<>();
        for (String line : text.split("\n")) {
            String[] parts = line.split("\t");
            if (parts.length != 3 || !parts[0].matches("[0-9]{1,6}") || parts[2].isEmpty()) continue;
            Folder folder = new Folder(Integer.parseInt(parts[0]), parts[1]);
            folder.apps.addAll(Arrays.asList(parts[2].split(",")));
            out.add(folder);
        }
        return out;
    }

    static String write(List<Folder> folders) {
        StringBuilder out = new StringBuilder();
        for (Folder folder : folders) {
            if (folder.apps.isEmpty()) continue;
            out.append(folder.id).append('\t').append(folder.name.replaceAll("[\t\n]", " ")).append('\t')
                    .append(String.join(",", folder.apps)).append('\n');
        }
        return out.toString();
    }

    /** The folder whose tile has this key; null for an app's. */
    static Folder of(Context ctx, List<Folder> folders, String key) {
        for (Folder folder : folders) if (folder.component(ctx).flattenToShortString().equals(key)) return folder;
        return null;
    }

    /** A folder with this app in it, which leaves any other; numbers are not used again while a folder has them. */
    static Folder add(List<Folder> folders, String name, String pkg) {
        int id = 1;
        for (Folder one : folders) id = Math.max(id, one.id + 1);
        Folder folder = new Folder(id, name);
        folders.add(folder);
        put(folders, folder, pkg);
        return folder;
    }

    static void put(List<Folder> folders, Folder into, String pkg) {
        for (Folder one : folders) one.apps.remove(pkg);
        into.apps.add(pkg);
        folders.removeIf(one -> one.apps.isEmpty());
    }

    /** The owner's order with {@code gone} replaced by {@code first}, and {@code rest} after everything else. */
    static List<String> order(List<String> keys, String gone, String first, List<String> rest) {
        List<String> out = new ArrayList<>(keys);
        int at = out.indexOf(gone);
        if (at < 0) out.add(first);
        else out.set(at, first);
        for (String key : rest) if (!out.contains(key)) out.add(key);
        return out;
    }

    // ---- its tile -----------------------------------------------------------------------------------

    private static final int EDGE = 15, GAP = 11, CORNER = 12;

    /** Glass that lets the wallpaper through, with the first four apps in small. */
    static Drawable tile(Context ctx, List<Drawable> pictures) {
        int w = AppPictures.WIDE, h = AppPictures.HIGH;
        Bitmap tile = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(tile);
        Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
        glass.setShader(new LinearGradient(0, 0, 0, h, 0x73CFE6F7, 0x33B4D2E8, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, glass);
        int high = (h - 2 * EDGE - GAP) / 2, wide = Math.round(high * (float) w / h), left = (w - 2 * wide - GAP) / 2;
        for (int i = 0; i < Math.min(4, pictures.size()); i++) {
            RectF at = new RectF(0, 0, wide, high);
            at.offset(left + i % 2 * (wide + GAP), EDGE + i / 2 * (high + GAP));
            mini(canvas, pictures.get(i), at);
        }
        return new BitmapDrawable(ctx.getResources(), tile);
    }

    private static void mini(Canvas canvas, Drawable picture, RectF at) {
        int w = Math.round(at.width()), h = Math.round(at.height());
        Bitmap small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas inside = new Canvas(small);
        int pw = Math.max(1, picture.getIntrinsicWidth()), ph = Math.max(1, picture.getIntrinsicHeight());
        boolean banner = pw > ph * 1.4f;
        // A banner fills its place; an icon stands in the middle of a dark one, as on an app's own tile.
        float scale = banner ? Math.max(w / (float) pw, h / (float) ph) : h * 0.62f / Math.max(pw, ph);
        if (!banner) inside.drawColor(0xFF15202B);
        int dw = Math.round(pw * scale), dh = Math.round(ph * scale);
        picture.setBounds((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh);
        picture.draw(inside);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader shader = new BitmapShader(small, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        android.graphics.Matrix place = new android.graphics.Matrix();
        place.setTranslate(at.left, at.top);
        shader.setLocalMatrix(place);
        paint.setShader(shader);
        canvas.drawRoundRect(at, CORNER, CORNER, paint);
    }
}
