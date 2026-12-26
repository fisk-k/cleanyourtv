package io.github.fiskk.updates;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.res.Resources;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Looks for a new version, says what is new in it, brings it down and hands it to Android, one APK after another. */
public final class UpdateActivity extends Activity {
    private static final PathInterpolator ARRIVE = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    /** Where Android answers. Before Android 13 any app may write there, so the address is another each time and nobody else knows it. */
    private final String answerTo = "io.github.fiskk.updates.ANSWER." + UUID.randomUUID();

    /** An APK that has come down whole and may go in. */
    private static final class Ready {
        final Release.Part part;
        final File file;

        Ready(Release.Part part, File file) {
            this.part = part;
            this.file = file;
        }
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private TextView title, text, yes, no;
    private ProgressBar bar;
    private Release release;
    private List<Release.Part> parts = Collections.emptyList();
    private List<Ready> ready = Collections.emptyList();
    private int turn;
    /** Android's screen for allowing this is open: what it was for goes on when it closes. */
    private boolean asking;
    private volatile boolean gone;
    private final BroadcastReceiver answers = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent answer) {
            answered(answer);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_update);
        title = findViewById(R.id.title);
        text = findViewById(R.id.text);
        bar = findViewById(R.id.bar);
        yes = findViewById(R.id.yes);
        no = findViewById(R.id.no);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        IntentFilter filter = new IntentFilter(answerTo);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(answers, filter, RECEIVER_NOT_EXPORTED);
        else registerReceiver(answers, filter);
        wearLaunchersType();
        ViewGroup screen = findViewById(R.id.screen);
        for (int i = 0; i < screen.getChildCount(); i++) {
            View part = screen.getChildAt(i);
            part.setAlpha(0f);
            part.setTranslationY(26 * getResources().getDisplayMetrics().density);
            part.animate().alpha(1f).translationY(0f).setStartDelay(40L * i).setDuration(560).setInterpolator(ARRIVE).start();
        }
        look();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!asking) return;
        asking = false;
        if (allowed()) bring();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        gone = true;
        main.removeCallbacksAndMessages(null);
        io.shutdownNow();
        unregisterReceiver(answers);
    }

    // ---- looking ------------------------------------------------------------------------------------

    private void look() {
        say(getString(R.string.looking), "", 0, null, R.string.close, this::finish);
        io.execute(() -> {
            try {
                Release now = Look.release(this, true);
                List<Release.Part> newer = Look.newer(this, now);
                main.post(() -> show(now, newer));
            } catch (IOException offline) {
                main.post(() -> say(getString(R.string.no_answer), getString(R.string.no_answer_text), R.string.again, this::look, R.string.close, this::finish));
            }
        });
    }

    private void show(Release now, List<Release.Part> newer) {
        if (now != null && !now.signer.equals(Look.signer(this, Look.LAUNCHER))) {
            say(getString(R.string.foreign), getString(R.string.foreign_text), 0, null, R.string.close, this::finish);
        } else if (newer.isEmpty()) {
            say(getString(R.string.none), getString(R.string.none_text, Look.name(this)), 0, null, R.string.close, this::finish);
        } else {
            release = now;
            parts = newer;
            StringBuilder what = new StringBuilder();
            for (String note : now.notes(Locale.getDefault().getLanguage())) what.append(what.length() == 0 ? "" : "\n").append("\u2022  ").append(note);
            say(getString(R.string.ready, now.version), what, R.string.install, this::bring, R.string.later, () -> {
                Look.later(this, now);
                finish();
            });
        }
    }

    // ---- bringing it down ---------------------------------------------------------------------------

    private boolean allowed() {
        return getPackageManager().canRequestPackageInstalls();
    }

    private void bring() {
        if (!allowed()) {
            say(getString(R.string.ready, release.version), getString(R.string.allow_text), R.string.allow, () -> {
                asking = true;
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                } catch (RuntimeException noSuchScreen) {
                    asking = false;
                    fail(getString(R.string.allow_nowhere));
                }
            }, R.string.close, this::finish);
            return;
        }
        long whole = 0;
        for (Release.Part part : parts) whole += part.size;
        int all = (int) Math.max(1, whole / 1024);
        say(getString(R.string.bringing, release.version), "", 0, null, R.string.stop, this::finish);
        bar.setMax(all);
        bar.setProgress(0);
        bar.setVisibility(View.VISIBLE);
        io.execute(() -> {
            List<Ready> down = new ArrayList<>();
            int[] had = {0};
            try {
                for (Release.Part part : parts) {
                    byte[] apk = Look.get(part.file, part.size, bytes -> {
                        had[0] += bytes;
                        main.post(() -> bar.setProgress(had[0] / 1024));
                        return !gone;
                    });
                    if (apk.length != part.size || !Look.hex(Look.digest().digest(apk)).equals(part.hash)) throw new SecurityException(part.file);
                    File file = new File(getCacheDir(), part.app + ".apk");
                    try (FileOutputStream out = new FileOutputStream(file)) {
                        out.write(apk);
                    }
                    check(part, file);
                    down.add(new Ready(part, file));
                }
                main.post(() -> {
                    if (gone) return;
                    ready = down;
                    turn = 0;
                    hand();
                });
            } catch (SecurityException other) {
                main.post(() -> fail(getString(R.string.wrong)));
            } catch (IOException offline) {
                main.post(() -> fail(getString(R.string.no_answer_text)));
            }
        });
    }

    /** The app it says it is, newer, and signed as the one that is here. Android would refuse it otherwise, but further on. */
    private void check(Release.Part part, File file) {
        PackageInfo apk = getPackageManager().getPackageArchiveInfo(file.getPath(), Look.signingFlag());
        if (apk == null || !part.app.equals(apk.packageName) || Look.code(apk) != part.code || !release.signer.equals(Look.signer(apk))) {
            throw new SecurityException(part.app);
        }
    }

    // ---- handing it to Android ----------------------------------------------------------------------

    private void hand() {
        bar.setVisibility(View.GONE);
        if (turn >= ready.size()) {
            for (Ready one : ready) one.file.delete();
            say(getString(R.string.done, release.version), "", 0, null, R.string.close, this::finish);
            return;
        }
        Ready one = ready.get(turn);
        say(getString(R.string.bringing, release.version), getString(R.string.asks, turn + 1, ready.size()), 0, null, R.string.stop, this::finish);
        io.execute(() -> {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            try {
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(one.part.app);
                params.setSize(one.part.size);
                int id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    try (OutputStream out = session.openWrite("base", 0, one.file.length())) {
                        java.nio.file.Files.copy(one.file.toPath(), out);
                        session.fsync(out);
                    }
                    int mutable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0;   // Android writes its answer in it
                    session.commit(PendingIntent.getBroadcast(this, id, new Intent(answerTo).setPackage(getPackageName()),
                            PendingIntent.FLAG_UPDATE_CURRENT | mutable).getIntentSender());
                }
            } catch (IOException | RuntimeException refused) {
                main.post(() -> fail(getString(R.string.refused, String.valueOf(refused.getMessage()))));
            }
        });
    }

    private void answered(Intent answer) {
        int status = answer.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent question = answer.getParcelableExtra(Intent.EXTRA_INTENT);
            if (question != null) startActivity(question);
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            turn++;
            hand();
        } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            show(release, Look.newer(this, release));   // "Cancel", on Android's own question
        } else {
            fail(getString(R.string.refused, String.valueOf(answer.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))));
        }
    }

    private void fail(String why) {
        bar.setVisibility(View.GONE);
        say(getString(R.string.failed), why, R.string.again, this::look, R.string.close, this::finish);
    }

    // ---- the screen ---------------------------------------------------------------------------------

    /** @param first the button on the left, 0 for none; focus goes to it, or else to the other */
    private void say(CharSequence what, CharSequence more, int first, Runnable then, int second, Runnable otherwise) {
        if (gone) return;
        title.setText(what);
        text.setText(more);
        text.setVisibility(more.length() == 0 ? View.GONE : View.VISIBLE);
        yes.setVisibility(first == 0 ? View.GONE : View.VISIBLE);
        if (first != 0) yes.setText(first);
        yes.setOnClickListener(v -> then.run());
        no.setText(second);
        no.setOnClickListener(v -> otherwise.run());
        (first == 0 ? no : yes).requestFocus();
    }

    /** The launcher's own typeface, so this screen looks like one of its own; the system's if it has none to lend. */
    private void wearLaunchersType() {
        try {
            wear(findViewById(R.id.screen), createPackageContext(Look.LAUNCHER, 0).getResources(), Look.LAUNCHER);
        } catch (Exception notLent) {
            android.util.Log.i("MyGlassUpdates", "No typeface from the launcher");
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
