package io.github.fiskk.addwallpapers;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * A code for the phone's camera, and the pictures the phone sends as they arrive. OK or Back hands them to the launcher
 * that opened this screen; if the remote's Home button closes it, they wait here for the next time. The launcher may ask
 * for one picture for something of its own, such as an app: the extra "for" says what it is.
 */
public final class AddActivity extends Activity implements DropServer.Listener {
    private static final String TAG = "AddWallpapers";
    private static final Handler LATER = new Handler(Looper.getMainLooper());
    private static final PathInterpolator ARRIVE = new PathInterpolator(0.16f, 1f, 0.3f, 1f);

    private final String code = DropServer.newCode();
    private DropServer.Shelf shelf;
    private DropServer server;
    private byte[] page;
    private int count;
    /** One picture is asked for: of several, the last one counts. */
    private boolean single;
    private File folder;
    private float dp;
    private TextView[] steps;
    private LinearLayout row;
    private TextView keep;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_add);
        // The remote lies still while the pictures are chosen on the phone.
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        dp = getResources().getDisplayMetrics().density;
        steps = new TextView[] {findViewById(R.id.step1), findViewById(R.id.step2), findViewById(R.id.step3)};
        row = findViewById(R.id.row);
        keep = findViewById(R.id.keep);
        keep.setOnClickListener(v -> hand());
        wearLaunchersType(this, findViewById(R.id.screen));

        DisplayMetrics screen = getResources().getDisplayMetrics();
        String one = getIntent().getStringExtra("for");
        single = one != null && !one.trim().isEmpty();
        if (single) {
            one = one.trim().substring(0, Math.min(40, one.trim().length()));
            ((TextView) findViewById(R.id.title)).setText(getString(R.string.for_one, one));
            ((TextView) findViewById(R.id.choose)).setText(R.string.step_choose_one);
            ((TextView) findViewById(R.id.use)).setText(R.string.step_use);
            findViewById(R.id.screen).setBackgroundColor(0xF00C1725);   // over Home, whose apps would show through the words
        }
        page = page(size("width", screen.widthPixels), size("height", screen.heightPixels), single ? one : "");
        // What waits from another time was sent as wallpapers: it is not for this.
        File folder = PictureProvider.waiting(this);
        if (single) folder = new File(folder.getParentFile(), "one");
        if (single) clear(folder);
        this.folder = folder;
        shelf = new DropServer.Shelf(folder);
        List<File> waiting = shelf.pictures();
        new Thread(() -> {
            for (File picture : waiting) onPicture(picture);
        }, "waiting-pictures").start();

        ViewGroup about = findViewById(R.id.about);
        for (int i = 0; i < about.getChildCount(); i++) arrive(about.getChildAt(i), 40 * i);
        arrive(findViewById(R.id.code), 120);
    }

    @Override
    protected void onStart() {
        super.onStart();
        InetAddress address = HomeNetwork.address();
        String shown = null;
        if (address != null) {
            server = new DropServer(code, page, shelf, this);
            try {
                shown = address.getHostAddress() + ":" + server.open(address, DropServer.PORT) + "/" + code;
            } catch (IOException e) {
                Log.w(TAG, "Cannot listen", e);
            }
        }
        QrView qr = findViewById(R.id.code);
        qr.setVisibility(shown == null ? View.GONE : View.VISIBLE);
        findViewById(R.id.steps).setVisibility(shown == null ? View.GONE : View.VISIBLE);
        TextView note = findViewById(R.id.note);
        note.setText(shown == null ? getString(R.string.no_network) : getString(R.string.same_network, shown));
        if (shown != null) qr.show("http://" + shown);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (server != null) server.close();
        server = null;
    }

    /** The size the launcher wants a picture in, or the screen's when it does not say or it makes no sense. */
    private int size(String name, int screen) {
        int asked = getIntent().getIntExtra(name, screen);
        return asked >= 320 && asked <= 4096 ? asked : screen;
    }

    private byte[] page(int width, int height, String one) {
        return raw(this, R.raw.page).replace("{{WIDTH}}", String.valueOf(width)).replace("{{HEIGHT}}", String.valueOf(height))
                .replace("{{FOR}}", Door.quoted(one)).getBytes(StandardCharsets.UTF_8);
    }

    /** One of this app's own pages. */
    static String raw(Context context, int page) {
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        try (InputStream in = context.getResources().openRawResource(page)) {
            byte[] block = new byte[8192];
            for (int n; (n = in.read(block)) > 0; ) text.write(block, 0, n);
        } catch (IOException e) {
            throw new IllegalStateException(e);   // it is part of this app
        }
        return new String(text.toByteArray(), StandardCharsets.UTF_8);
    }

    // ---- what the phone does ------------------------------------------------------------------------

    @Override
    public void onOpened() {
        runOnUiThread(() -> done(0));
    }

    @Override
    public void onPicture(File picture) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 4;
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap small = BitmapFactory.decodeFile(picture.getPath(), options);
        runOnUiThread(() -> show(small));
    }

    /** A step's number becomes a tick. */
    private void done(int step) {
        TextView number = steps[step];
        if (number.isSelected()) return;
        number.setSelected(true);
        number.setText("\u2713");
        number.setScaleX(0.4f);
        number.setScaleY(0.4f);
        number.animate().scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(new OvershootInterpolator(2.5f)).start();
    }

    private void show(Bitmap picture) {
        if (isFinishing()) return;
        done(0);
        done(1);
        View received = findViewById(R.id.received);
        if (received.getVisibility() != View.VISIBLE) {
            TransitionManager.beginDelayedTransition(findViewById(R.id.screen),
                    new AutoTransition().setOrdering(AutoTransition.ORDERING_TOGETHER).setDuration(420).setInterpolator(ARRIVE));
            received.setVisibility(View.VISIBLE);
        }
        if (single) row.removeAllViews();
        ImageView tile = new ImageView(this);
        tile.setScaleType(ImageView.ScaleType.CENTER_CROP);
        tile.setBackgroundResource(R.drawable.tile);
        tile.setClipToOutline(true);
        tile.setImageBitmap(picture);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Math.round(121 * dp), Math.round(68 * dp));
        size.setMarginEnd(Math.round(10 * dp));
        row.addView(tile, size);
        tile.setAlpha(0f);
        tile.setScaleX(0.6f);
        tile.setScaleY(0.6f);
        tile.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(460).setInterpolator(new OvershootInterpolator(1.6f)).start();
        HorizontalScrollView scroll = (HorizontalScrollView) row.getParent();
        row.post(() -> scroll.smoothScrollTo(row.getWidth(), 0));
        count++;
        keep.setText(single ? getString(R.string.use) : getString(R.string.keep, count));
        keep.requestFocus();
    }

    // ---- back to the launcher -----------------------------------------------------------------------

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (count > 0) hand();
        else super.onBackPressed();
    }

    /** Ends this screen with the pictures as its result. Opened by nobody who could take them, it leaves them waiting. */
    private void hand() {
        if (server != null) server.close();
        File lent = PictureProvider.lent(this);
        LATER.removeCallbacksAndMessages(null);
        if (getCallingPackage() != null) {
            clear(lent);
            ClipData pictures = folder.renameTo(lent) ? clip(new DropServer.Shelf(lent).pictures()) : null;
            if (pictures != null) {
                Intent answer = new Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                answer.setClipData(pictures);
                setResult(RESULT_OK, answer);
                // The launcher opens them as soon as it has their addresses, and what is open can be deleted.
                LATER.postDelayed(() -> clear(lent), 60_000);
            }
        }
        finish();
    }

    private ClipData clip(List<File> pictures) {
        ClipData clip = null;
        for (File picture : pictures) {
            ClipData.Item item = new ClipData.Item(PictureProvider.address(this, picture));
            if (clip == null) clip = new ClipData("", new String[] {"image/jpeg"}, item);
            else clip.addItem(item);
        }
        return clip;
    }

    private static void clear(File folder) {
        File[] files = folder.listFiles();
        if (files != null) for (File file : files) file.delete();
        folder.delete();
    }

    // ---- looks --------------------------------------------------------------------------------------

    private void arrive(View view, int delay) {
        view.setAlpha(0f);
        view.setTranslationY(26 * dp);
        view.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(620).setInterpolator(ARRIVE).start();
    }

    /** The launcher's own typeface, so this screen looks like one of its own; the system's if it has none to lend. */
    static void wearLaunchersType(Activity screen, ViewGroup texts) {
        String launcher = screen.getCallingPackage();
        if (launcher == null) return;
        try {
            Context context = screen.createPackageContext(launcher, 0);
            wear(texts, context.getResources(), launcher);
        } catch (Exception notLent) {
            Log.i(TAG, "No typeface from " + launcher);
        }
    }

    private static void wear(ViewGroup in, Resources launcher, String name) {
        for (int i = 0; i < in.getChildCount(); i++) {
            View child = in.getChildAt(i);
            if (child instanceof ViewGroup) wear((ViewGroup) child, launcher, name);
            if (!(child instanceof TextView)) continue;
            int font = launcher.getIdentifier("outfit_" + child.getTag(), "font", name);
            if (font != 0) ((TextView) child).setTypeface(launcher.getFont(font));
        }
    }
}
