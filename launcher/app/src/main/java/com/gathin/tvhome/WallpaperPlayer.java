package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.dynamicanimation.animation.DynamicAnimation;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Displays and rotates a theme's local wallpaper images while Home is visible. */
final class WallpaperPlayer {
    private final FrameLayout root;
    private final ImageView image;
    /**
     * cool_glass: the picture is a little larger than the screen and drifts behind what moves in front of it, and the
     * next picture fades in over it. {@code stage} holds both; null leaves the picture still and the change a cut.
     */
    private final FrameLayout stage;
    private ImageView incoming;
    /** The picture under {@code incoming}, released once the fade is over. */
    private Bitmap outgoing;
    static final float OVERSIZE = 1.08f;
    private final Drawable shade;
    private final int backgroundColor;
    private final List<File> files;
    private final long interval;
    private final String order;
    private final SharedPreferences preferences;
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private final Random random = new Random();
    private final int width;
    /** config wallpaper_true_color: ARGB_8888 instead of RGB_565. */
    private final Bitmap.Config bitmapConfig;
    private final int height;
    /** wallpaper_dim as an ARGB black, painted into each picture once instead of a full-screen shade view. */
    private final int dimColor;
    /** The picture on screen, released once the next one has been drawn. */
    private Bitmap current;
    private boolean active;
    private boolean closed;
    private boolean loading;
    private String displayed = "";
    /** wallpaper_captions: the shown picture's name from wallpapers/captions.txt; null when off or there are none. */
    private final TextView caption;
    private final Map<String, String> names;
    /** The grid is scrolled away from the dock, so the caption is faded out (scrolledAway). */
    private boolean captionAway;
    /** wallpaper_moods: the collection's groups by time of day; empty rotates through all of it. */
    private final Map<String, Set<String>> moods;
    /** wallpaper_by_light: which pictures go first at each time of day, once they have been measured (WallpaperLight). */
    private final boolean byLight;
    private Map<String, Set<String>> light;
    /** wallpaper_tint: the tone of each picture decoded so far, null for a grey one, and what Home does about a new one. */
    private final boolean tint;
    private final Map<String, Tone> tones = Collections.synchronizedMap(new HashMap<>());
    private Runnable onTone;
    /** The pictures shown before this one, the last one first, for step(-1). */
    private final ArrayDeque<String> before = new ArrayDeque<>();
    private static final int REMEMBERED = 30;
    private boolean goingBack;
    /** Chosen with step(): it stays its whole turn, also outside the time of day's group. */
    private boolean kept;
    /** home_idle_picture_seconds: the picture by itself, over everything on Home; null while Home is there. */
    private FrameLayout alone;
    /** config.xml latitude and longitude for the sun's times, and today's {sunrise, sunset} once worked out. */
    private final String latitude, longitude;
    private LocalDate sunDay;
    private int[] sun;

    /** @param shade painted into each picture, over the whole of it; null for none. */
    WallpaperPlayer(Context context, FrameLayout root, Config config, Drawable shade) {
        this.root = root;
        this.shade = shade;
        backgroundColor = config.backgroundColor;
        files = new ArrayList<>(config.wallpapers);
        interval = config.wallpaperRotationMinutes * 60_000L;
        // The shade's long gradients would show as steps in 16 bits.
        bitmapConfig = config.wallpaperTrueColor || shade != null ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565;
        // The dim is painted into the picture (decode), so no full-screen shade layer is drawn on every frame.
        dimColor = config.wallpaperDim > 0 ? (config.wallpaperDim * 255 / 100) << 24 : 0;
        order = config.wallpaperOrder;
        preferences = context.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE);
        byLight = config.extras.wallpaperByLight && config.wallpaperMoods.isEmpty() && files.size() >= WallpaperMood.ALL.length;
        light = byLight ? WallpaperLight.groups(context, files) : Collections.emptyMap();
        moods = config.wallpaperMoods;
        latitude = moods.isEmpty() ? "" : context.getString(R.string.latitude);
        longitude = moods.isEmpty() ? "" : context.getString(R.string.longitude);
        tint = config.extras.wallpaperTint && config.coolGlass && config.wallpaperEnabled && !files.isEmpty();
        if (!tint) Tone.use(null);
        // Playback state belongs to one collection. Changing the collection starts from its first
        // picture instead of resuming a filename that belonged to the previous one.
        String collection = collectionKey(files);
        if (!collection.equals(preferences.getString("collection", ""))) {
            preferences.edit().putString("collection", collection)
                    .remove("image").remove("changed").apply();
        }
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        boolean alive = config.coolGlass && config.advancedEffects && !config.reducedMotion;
        width = Math.round(metrics.widthPixels * (alive ? OVERSIZE : 1f));
        height = Math.round(metrics.heightPixels * (alive ? OVERSIZE : 1f));
        stage = alive ? new FrameLayout(context) : null;
        image = new ImageView(context);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        names = config.wallpaperCaptions && config.wallpaperEnabled && !files.isEmpty()
                ? WallpaperShelf.names(Config.dir(context)) : Collections.emptyMap();
        caption = names.isEmpty() ? null : makeCaption(context, root);
        if (config.wallpaperEnabled && !files.isEmpty()) {
            FrameLayout.LayoutParams full = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            if (stage == null) {
                root.addView(image, 0, full);
            } else {
                incoming = new ImageView(context);
                incoming.setScaleType(ImageView.ScaleType.CENTER_CROP);
                incoming.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                incoming.setVisibility(View.GONE);
                stage.addView(image, full);
                stage.addView(incoming, new FrameLayout.LayoutParams(full));
                root.addView(stage, 0, new FrameLayout.LayoutParams(width, height, Gravity.CENTER));
            }
            showFirst();
        }
    }

    /**
     * The picture Home opens with is decoded right here, on the main thread, as the single wallpaper always was:
     * Home's first frame already has it instead of drawing the plain colour and the picture popping in later.
     * Only the later changes of a rotation decode in the background.
     */
    private void showFirst() {
        String previous = preferences.getString("image", "");
        List<File> playable = playable();
        File first = WallpaperRotation.find(playable, previous);
        if (first == null) first = next(playable, previous);
        while (first != null) {
            Bitmap bitmap = decode(first, true);
            if (bitmap != null) {
                show(bitmap, false);
                // The picture covers the whole screen: the root's plain colour under it is overdraw.
                root.setBackground(null);
                shown(first.getName(), false);
                if (!displayed.equals(previous)) {
                    preferences.edit().putString("image", displayed)
                            .putLong("changed", System.currentTimeMillis()).apply();
                }
                return;
            }
            files.remove(first);   // unreadable or over 4K: try another, or keep the plain colour
            playable = playable();
            first = next(playable, previous);
        }
    }

    void start() {
        active = true;
        if (byLight && light.isEmpty() && !closed) {
            Context context = root.getContext().getApplicationContext();
            List<File> pictures = new ArrayList<>(files);
            decoder.execute(() -> {
                WallpaperLight.measure(context, pictures);
                Map<String, Set<String>> groups = WallpaperLight.groups(context, pictures);
                root.post(() -> light = groups);
            });
        }
        update();
    }

    /** {@code then} runs whenever another tone comes into force (Tone). */
    void onTone(Runnable then) {
        onTone = then;
    }

    void stop() {
        active = false;
        endFade();
    }

    /** Whether the picture on screen carries the shade; not when none could be read and the plain colour stands in. */
    boolean shaded() {
        return shade != null && current != null;
    }

    /** The grid is {@code pixels} down from the dock: the picture follows it up, a tenth as far. */
    void scrolled(float pixels) {
        if (stage != null) stage.setTranslationY(-Math.min(height * (OVERSIZE - 1f) / 2.2f, pixels * 0.1f));
    }

    /** Focus is {@code side} of the way from the middle column (-1 to 1): the picture gives way to the other side. */
    void lean(float side) {
        if (stage != null) Fluid.spring(stage, R.id.spring_x, DynamicAnimation.TRANSLATION_X, 70f, 1f)
                .animateToFinalPosition(-side * width * (OVERSIZE - 1f) / 4f);
    }

    /** Home has just come back: the picture settles into place behind it. */
    void arrive() {
        if (stage == null) return;
        android.view.ViewPropertyAnimator in = Fluid.of(stage, 1100, Fluid.ARRIVE);
        stage.setScaleX(1.09f);
        stage.setScaleY(1.09f);
        in.scaleX(1f).scaleY(1f).start();
    }

    /** Drops the wallpaper texture when Home is hidden and Android asks the process to free memory. */
    void releaseForMemoryPressure() {
        endAlone(false);
        if (current == null) return;
        endFade();
        image.setImageDrawable(null);
        // The renderer may still have a queued frame that references this hardware bitmap. Drop our references and
        // let Android reclaim its native buffer after rendering releases it instead of recycling it mid-frame.
        current = null;
        displayed = "";
        root.setBackgroundColor(backgroundColor);
    }

    /** The pictures the rotation picks from now: wallpaper_moods' group for the time of day, or the whole collection. */
    private List<File> playable() {
        if (moods.isEmpty()) return files;
        LocalDateTime now = LocalDateTime.now();
        if (!now.toLocalDate().equals(sunDay)) {
            sunDay = now.toLocalDate();
            sun = WallpaperMood.sun(sunDay, latitude, longitude, ZoneId.systemDefault());
        }
        return WallpaperMood.select(files, moods, WallpaperMood.timeOfDay(now.getHour() * 60 + now.getMinute(), sun[0], sun[1]));
    }

    void close() {
        active = false;
        closed = true;
        decoder.shutdownNow();
    }

    void update() {
        if (!active || closed || loading || files.isEmpty()) return;
        String previous = preferences.getString("image", "");
        // A picture outside the time of day's group (the group changed) is replaced at once, not after the interval.
        List<File> playable = playable();
        File selected = WallpaperRotation.find(kept ? files : playable, previous);
        long changed = preferences.getLong("changed", 0);
        if (selected == null || WallpaperRotation.due(changed, System.currentTimeMillis(), interval)) {
            selected = next(playable, previous);
            kept = false;
        }
        if (selected == null || selected.getName().equals(displayed)) return;
        load(selected, previous, changed == 0);
    }

    /** The picture whose turn it is after {@code shown}: every one has its own before any comes back. */
    private File next(List<File> playable, String shown) {
        Context context = root.getContext();
        return WallpaperTurns.next(playable, WallpaperTurns.seen(context), shown, order,
                light.isEmpty() ? Collections.emptyList() : WallpaperTurns.suited(light, WallpaperMood.now(context)), random);
    }

    /** Whether there is another picture to go to. */
    boolean canStep() {
        return !closed && files.size() > 1;
    }

    /** Another picture at once: the next one (1), or the one before (-1). Its turn starts again from here. */
    void step(int way) {
        if (!canStep() || !active || loading) return;
        File to = null;
        if (way > 0) to = next(playable(), displayed);
        else while (to == null && !before.isEmpty()) to = WallpaperRotation.find(files, before.pop());
        if (to == null || to.getName().equals(displayed)) return;
        goingBack = way < 0;
        kept = true;
        load(to, displayed, true);
    }

    /** Decodes a picture in the background and shows it. {@code turn} starts its time from now even if it is the one saved. */
    private void load(File next, String previous, boolean turn) {
        loading = true;
        decoder.execute(() -> {
            Bitmap bitmap = decode(next, true);
            root.post(() -> {
                loading = false;
                if (closed || !active) {
                    goingBack = false;
                    if (bitmap != null) bitmap.recycle();
                    return;
                }
                if (bitmap == null) {
                    goingBack = false;
                    files.remove(next);
                    Log.w("TvHome.Wallpaper", "Skipping unreadable image: " + next.getName());
                    update();
                    return;
                }
                show(bitmap, !displayed.isEmpty());
                shown(next.getName(), true);
                if (!displayed.equals(previous) || turn) {
                    preferences.edit().putString("image", displayed)
                            .putLong("changed", System.currentTimeMillis()).apply();
                }
                if (alone != null) showClear(alone);
            });
        });
    }

    /** {@code name} is the picture on Home now: its caption, its tone, and its place among those to go back to. */
    private void shown(String name, boolean fade) {
        if (!goingBack && !displayed.isEmpty() && !displayed.equals(name)) {
            before.push(displayed);
            if (before.size() > REMEMBERED) before.removeLast();
        }
        goingBack = false;
        displayed = name;
        WallpaperTurns.mark(root.getContext(), playable(), name);
        showCaption(fade);
        if (!tint) return;
        Tone.use(tones.get(name));
        if (onTone != null) onTone.run();
    }

    // ---- the picture by itself -----------------------------------------------------------------------

    /** Brings the picture up over Home, clear of the shade that Home's text needs, until {@link #endAlone}. */
    void showAlone() {
        if (alone != null || !active || closed || current == null) return;
        alone = new FrameLayout(root.getContext());
        alone.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        if (stage != null) {
            // Exactly over the one behind Home, wherever that has drifted.
            alone.setTranslationX(stage.getTranslationX());
            alone.setTranslationY(stage.getTranslationY());
        }
        root.addView(alone, new FrameLayout.LayoutParams(width, height, Gravity.CENTER));
        showClear(alone);
    }

    private void showClear(FrameLayout over) {
        File file = WallpaperRotation.find(files, displayed);
        if (file == null) return;
        decoder.execute(() -> {
            Bitmap clear = decode(file, false);
            root.post(() -> {
                if (clear == null) return;
                if (closed || alone != over || !file.getName().equals(displayed)) {
                    clear.recycle();
                    return;
                }
                ImageView picture = new ImageView(root.getContext());
                picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
                picture.setImageBitmap(clear);
                picture.setAlpha(0f);
                over.addView(picture, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                Fluid.of(picture, 1400, new android.view.animation.AccelerateDecelerateInterpolator()).alpha(1f).withEndAction(() -> {
                    while (over.getChildCount() > 0 && over.getChildAt(0) != picture) release(over, 0);
                }).start();
            });
        });
    }

    /** Takes a picture off {@code over} and frees it once no frame can still be drawing it. */
    private void release(FrameLayout over, int index) {
        ImageView gone = (ImageView) over.getChildAt(index);
        gone.animate().withEndAction(null).cancel();
        over.removeViewAt(index);
        android.graphics.drawable.Drawable drawn = gone.getDrawable();
        gone.setImageDrawable(null);
        if (drawn instanceof android.graphics.drawable.BitmapDrawable) {
            root.postDelayed(((android.graphics.drawable.BitmapDrawable) drawn).getBitmap()::recycle, 500);
        }
    }

    boolean alone() {
        return alone != null;
    }

    /** Whether the picture alone already hides more of Home than it shows. */
    boolean covers() {
        for (int i = 0; alone != null && i < alone.getChildCount(); i++) if (alone.getChildAt(i).getAlpha() > 0.5f) return true;
        return false;
    }

    /** Gives Home back, through a short fade or at once. */
    void endAlone(boolean fade) {
        FrameLayout over = alone;
        if (over == null) return;
        alone = null;
        Runnable gone = () -> {
            while (over.getChildCount() > 0) release(over, 0);
            root.removeView(over);
        };
        if (fade) Fluid.of(over, 380, Fluid.ARRIVE).alpha(0f).withEndAction(gone).start();
        else gone.run();
    }

    /**
     * Small light text under the top-right buttons, above everything else and never focusable. It sits a gap
     * below the buttons' row rather than flush against it; the offset is fixed, so a taller top bar (font scale,
     * an extra date line) eats into that gap — and it has to stay clear of the clock block and of the tiles.
     */
    private static TextView makeCaption(Context context, FrameLayout root) {
        float dp = context.getResources().getDisplayMetrics().density;
        TextView text = new TextView(context);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.setTextColor(0xD9FFFFFF);
        text.setShadowLayer(6 * dp, 0, dp, 0xCC000000);
        // Room for the shadow (6 dp of blur, 1 dp down) inside the view: Home's root, and the layer a fade draws
        // through, cut everything at the view's edges, which left a hard-edged dark box around the text. The
        // margins below take the padding back, so the text stays where it was.
        int pad = Math.round(8 * dp);
        text.setPadding(pad, pad, pad, pad);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setMaxWidth(Math.round(520 * dp) + 2 * pad);
        text.setFocusable(false);
        text.setAlpha(0f);
        try {
            text.setTypeface(UiFont.get(context, R.string.font_regular));
        } catch (Exception ignored) {
            // the system font is fine
        }
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        params.topMargin = Math.round(137 * dp) - pad;
        params.setMarginEnd(Math.round(62 * dp) - pad);
        // In a holder of its own, so scrolling can fade it (scrolledAway) without fighting the picture-change fade.
        FrameLayout holder = new FrameLayout(context);
        holder.addView(text, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(holder, params);
        return text;
    }

    /**
     * Home scrolled away from the dock (true) or back to it (false). The caption sits on the screen, not in the
     * grid, so rows scrolled up under it would put the text over the tiles: it fades out while the grid is scrolled.
     */
    void scrolledAway(boolean away) {
        if (caption == null || away == captionAway) return;
        captionAway = away;
        View holder = (View) caption.getParent();
        holder.animate().cancel();
        holder.animate().alpha(away ? 0f : 1f).setDuration(away ? 150 : 300).start();
    }

    /** The displayed picture's name, faded across a change; a picture without a name hides the caption. */
    private void showCaption(boolean fade) {
        if (caption == null) return;
        String name = names.get(displayed);
        caption.animate().cancel();
        if (name == null) {
            caption.setAlpha(0f);
            return;
        }
        caption.setContentDescription(name);
        if (!fade || caption.getAlpha() == 0f) {
            caption.setText(name);
            caption.setAlpha(1f);
            return;
        }
        caption.animate().alpha(0f).setDuration(250).withEndAction(() -> {
            caption.setText(name);
            caption.animate().alpha(1f).setDuration(350).start();
        }).start();
    }

    /** Launcher settings: the rotation of {@code collection} goes on from {@code picture}, for a whole interval. */
    static void continueFrom(Context context, List<File> collection, File picture) {
        context.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE).edit()
                .putString("collection", collectionKey(collection)).putString("image", picture.getName())
                .putLong("changed", System.currentTimeMillis()).apply();
    }

    /** Names plus sizes: enough to notice a different collection without hashing every image. */
    private static String collectionKey(List<File> images) {
        StringBuilder key = new StringBuilder();
        for (File file : images) key.append(file.getName()).append(':').append(file.length()).append(';');
        return key.toString();
    }

    /** Puts a picture on screen and releases the previous one after a frame has drawn the new one. */
    private void show(Bitmap bitmap, boolean fade) {
        endFade();
        Bitmap old = current;
        current = bitmap;
        // The wallpaper covers the whole root; avoid drawing the fallback colour under it.
        root.setBackground(null);
        if (fade && stage != null && old != null && old != bitmap) {
            outgoing = old;
            android.view.ViewPropertyAnimator in = Fluid.of(incoming, 1500, new android.view.animation.AccelerateDecelerateInterpolator());
            incoming.setImageBitmap(bitmap);
            incoming.setAlpha(0f);
            incoming.setVisibility(View.VISIBLE);
            in.alpha(1f).withEndAction(this::endFade).start();
            return;
        }
        image.setImageBitmap(bitmap);
        if (old != null && old != bitmap) image.postDelayed(old::recycle, 500);
    }

    /** The new picture takes the old one's place, whether its fade is over or cut short. */
    private void endFade() {
        if (outgoing == null) return;
        Bitmap old = outgoing;
        outgoing = null;
        incoming.animate().cancel();
        image.setImageBitmap(current);
        incoming.setVisibility(View.GONE);
        incoming.setImageDrawable(null);
        image.postDelayed(old::recycle, 500);
    }

    /** @param dressed for Home: darkened and with the shade; or the picture just as it is */
    private Bitmap decode(File file, boolean dressed) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), options);
            int width = options.outWidth, height = options.outHeight;
            if (width <= 0 || height <= 0) return null;
            int sample = WallpaperSize.sampleSize(width, height, this.width, this.height);
            if (!WallpaperSize.accepted(width / sample, height / sample)) return null;
            options.inJustDecodeBounds = false;
            options.inSampleSize = sample;
            int[] scale = WallpaperSize.coverScale(width / sample, height / sample, this.width, this.height);
            if (scale != null) {
                options.inScaled = true;
                options.inDensity = scale[0];
                options.inTargetDensity = scale[1];
            }
            options.inPreferredConfig = bitmapConfig;
            // Into sRGB once, here. A photo with an Adobe RGB or Display P3 profile otherwise keeps that colour space
            // and the GPU converts the full-screen picture on every frame: ~90% late frames on a MiTV-MOOQ1 (Mali,
            // Android 10) against 0% for the same picture without the profile.
            options.inPreferredColorSpace = android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB);
            options.inMutable = dressed && (dimColor != 0 || shade != null);
            Bitmap decoded = BitmapFactory.decodeFile(file.getPath(), options);
            if (decoded == null) return null;
            if (tint && !tones.containsKey(file.getName())) tones.put(file.getName(), Tone.read(decoded));
            if (dressed && dimColor != 0) new Canvas(decoded).drawColor(dimColor);
            if (dressed && shade != null) {
                shade.setBounds(0, 0, decoded.getWidth(), decoded.getHeight());
                shade.draw(new Canvas(decoded));
            }
            // One copy in GPU memory instead of a software bitmap plus its texture; the decode stays off the UI
            // thread for rotations, and Home's return no longer uploads 4-8 MB to the GPU.
            Bitmap gpu = decoded.copy(Bitmap.Config.HARDWARE, false);
            if (gpu == null) return decoded;
            decoded.recycle();
            return gpu;
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }
}
