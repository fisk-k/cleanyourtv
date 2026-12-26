package com.gathin.tvhome;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Outline;
import android.os.Build;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.Toast;

import androidx.dynamicanimation.animation.DynamicAnimation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The panel the remote's Settings button opens when {@code settings_key_panel} is on (HomeKeyService):
 * a two-column dashboard, over Home or whatever app is playing. Translucent and in a
 * task of its own, so the app behind keeps running and Back returns to it. Pressing Settings again
 * closes the panel.
 */
public final class QuickSettingsActivity extends Activity {
    private static final int REQUEST_ACCESSORIES = 1;
    private static final String WAITING_FOR_ACCESSORIES = "waitingForAccessories";
    private boolean waitingForAccessories;
    private WifiTileStatus wifiStatus;
    private boolean fades;
    /** The buttons in the owner's order. The sleep timer's may have no place among them, so its parts are kept here. */
    private PanelTiles tiles;
    private View timer;
    private TextView timerStatus;
    private NowPlaying nowPlaying;
    private boolean showsNotices;
    /** What a button does as focus comes and goes; null without animations. */
    private View.OnFocusChangeListener growing;

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }


    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        waitingForAccessories = state != null && state.getBoolean(WAITING_FOR_ACCESSORIES);
        setContentView(R.layout.activity_quick_settings);
        View panel = findViewById(R.id.panel);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) panel.getLayoutParams();
        lp.width = Math.min(lp.width, getResources().getDisplayMetrics().widthPixels - lp.leftMargin - lp.rightMargin);
        if (getResources().getBoolean(R.bool.rtl_menu_bar)) lp.gravity = Gravity.LEFT;
        panel.setLayoutParams(lp);
        // Home is behind when it was on screen; over another app there is nothing to read, and the glass keeps its tint.
        LiquidGlass.on(panel, 25 * getResources().getDisplayMetrics().density).behind(Frost.home(), true);
        findViewById(R.id.scrim).setOnClickListener(v -> leave());
        Config cfg = Config.current(this);
        TextClock date = findViewById(R.id.quickDate);
        String pattern = DateFormat.getBestDateTimePattern(getResources().getConfiguration().getLocales().get(0), "EEE MMM d");
        date.setFormat12Hour(pattern);
        date.setFormat24Hour(pattern);
        ClockFormat.apply(findViewById(R.id.quickTime), cfg.clockFormat);
        if (Tone.inForce() != null) Tone.washAll((ViewGroup) panel, findViewById(R.id.quickSaver));
        Sounds.turn(this, cfg.extras.navSounds);
        Sounds.watch(getWindow().getDecorView());

        wifiStatus = new WifiTileStatus(this, findViewById(R.id.quickWifi), cfg.wifiStatusColor);
        bind(R.id.quickGear, () -> SystemSettings.intent(this, Settings.ACTION_SETTINGS));
        bind(R.id.quickWifi, () -> SystemSettings.intent(this, Settings.ACTION_WIFI_SETTINGS));
        InputMenu inputs = new InputMenu(this, cfg);
        View inputsTile = findViewById(R.id.quickInputs);
        inputsTile.setOnClickListener(v -> showInputs(inputs, inputsTile));
        findViewById(R.id.quickInputsBack).setOnClickListener(v -> closePage());
        // Both are things only the key helper can ask Android for.
        View power = findViewById(R.id.quickPower);
        if (cfg.extras.panelPower && HomeKeyService.canSleep()) {
            power.setVisibility(View.VISIBLE);
            power.setOnClickListener(v -> showPower());
        }
        timer = findViewById(R.id.quickTimer);
        timerStatus = findViewById(R.id.quickTimerStatus);
        timer.setOnClickListener(v -> {
            if (HomeKeyService.canSleep()) {
                HomeKeyService.cycleSleepTimer();
                showSleepTimer();
            } else {
                Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
            }
        });
        showSleepTimer();
        bind(R.id.quickAccess, () -> SystemSettings.intent(this, Settings.ACTION_ACCESSIBILITY_SETTINGS));
        findViewById(R.id.quickBt).setOnClickListener(v -> openBluetooth());
        if (Updates.ready() != null) {
            TextView update = findViewById(R.id.quickUpdate);
            update.setText(getString(R.string.quick_update, Updates.ready()));
            update.setVisibility(View.VISIBLE);
            findViewById(R.id.quickUpdateLine).setVisibility(View.VISIBLE);
            bind(R.id.quickUpdate, () -> Updates.screen(this));
        }
        bind(R.id.quickDisplay, () -> SystemSettings.displayIntent(this));
        bind(R.id.quickApps, () -> SystemSettings.intent(this, Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
        bind(R.id.quickHome, () -> new Intent(this, MainActivity.class).setAction(MainActivity.ACTION_LAUNCHER_SETTINGS));
        View saver = findViewById(R.id.quickSaver);
        float corner = 18f * getResources().getDisplayMetrics().density;
        // The landscape is stretched to the tile, so the tile rounds it and not the picture itself.
        saver.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), corner);
            }
        });
        saver.setClipToOutline(true);
        saver.setOnClickListener(v -> {
            ClockActivity.open(this, cfg.floatingClock);
            finish();
        });
        fades = cfg.animations && !cfg.reducedMotion && android.animation.ValueAnimator.areAnimatorsEnabled();
        if (cfg.animations && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            growing = (button, focused) -> animateFocus(button, focused, cfg.reducedMotion);
            // The rows keep their size: grown, they would run over the corners of the group around them.
            for (int id : new int[] {R.id.quickPower, R.id.quickGear, R.id.quickSaver, R.id.quickWifi, R.id.quickInputs,
                    R.id.quickTimer, R.id.quickAccess, R.id.quickBt, R.id.quickNowBack, R.id.quickNowPlay, R.id.quickNowNext}) {
                light(findViewById(id));
            }
        }
        if (cfg.extras.nowPlaying) {
            NowLine.round(findViewById(R.id.quickNowArt), 12 * getResources().getDisplayMetrics().density);
            nowPlaying = new NowPlaying(this, this::showNow);
            nowPlaying.start();   // before the panel comes in, so that its card comes with it
        }
        showsNotices = cfg.extras.panelNotifications;
        findViewById(R.id.quickNotices).setOnClickListener(v -> openNotices(v));
        countNotices();
        if (cfg.coolGlass) setUpTiles(cfg);
        if (cfg.animations && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            if (state == null && !cfg.reducedMotion) open(panel, lp.gravity == Gravity.LEFT ? -1 : 1);
        }
        float round = 14f * getResources().getDisplayMetrics().density;
        // Lists have one highlight that flows from row to row; the tiles light up themselves.
        if (fades) {
            Glider.focus((ViewGroup) findViewById(R.id.quickHome).getParent(), Glider.ICE, round, true).bareRows();
            Glider.focus(findViewById(R.id.quickNoticesBox), Glider.ICE, round, true).bareRows();
            inputsLight = Glider.focus(findViewById(R.id.quickInputsList), Glider.ICE, round, true);
        }
        findViewById(R.id.quickGear).requestFocus();
    }

    private Glider inputsLight;
    private boolean leaving;

    /** The panel comes in from its edge with its tiles close behind, row after row. */
    private void open(View panel, int side) {
        float dp = getResources().getDisplayMetrics().density;
        android.view.ViewPropertyAnimator in = Fluid.of(panel, 560, Fluid.ARRIVE);
        // All the way from outside the screen, with no fade: a see-through panel this size is what the GPU minds most.
        panel.setTranslationX(side * 372 * dp);
        in.translationX(0f).start();
        List<View> parts = parts(findViewById(R.id.quickMain));
        for (int i = 0; i < parts.size(); i++) Fluid.enter(parts.get(i), side * 52 * dp, 0f, 60 + 36 * i);
    }

    /** What comes in one after another on a page: its children, and each row of the buttons by itself. */
    private static List<View> parts(ViewGroup page) {
        List<View> parts = new ArrayList<>();
        for (int i = 0; i < page.getChildCount(); i++) {
            View child = page.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            if (child.getId() == R.id.quickTiles) parts.addAll(parts((ViewGroup) child));
            else parts.add(child);
        }
        return parts;
    }

    // ---- what PanelTiles needs of the panel ----------------------------------------------------------

    private void setUpTiles(Config cfg) {
        tiles = new PanelTiles(this);
        tiles.laid("saver", R.string.quick_saver, R.drawable.ic_picture, findViewById(R.id.quickSaver));
        tiles.laid("wifi", R.string.wifi, R.drawable.ic_wifi, findViewById(R.id.quickWifi));
        tiles.laid("inputs", R.string.inputs, R.drawable.ic_input, findViewById(R.id.quickInputs));
        tiles.laid("timer", R.string.quick_timer, R.drawable.ic_quick_timer, timer);
        tiles.laid("access", R.string.quick_access, R.drawable.ic_quick_access, findViewById(R.id.quickAccess));
        tiles.laid("bt", R.string.quick_bt, R.drawable.ic_quick_bt, findViewById(R.id.quickBt));
        if (HomeKeyService.canSleep()) {
            tiles.more("off", R.string.quick_power_off, R.drawable.ic_menu_power, () -> after(HomeKeyService::sleepNow));
            tiles.more("restart", R.string.power_menu, R.drawable.ic_menu_restart, () -> after(HomeKeyService::openPowerMenu));
        }
        if (cfg.extras.recentApps) tiles.more("recent", R.string.recent_apps, R.drawable.ic_menu_clock, () -> atHome(MainActivity.ACTION_RECENT_APPS));
        if (cfg.appLibrary) tiles.more("library", R.string.app_library, R.drawable.ic_apps, () -> atHome(MainActivity.ACTION_APP_LIBRARY));
        if (cfg.wallpapers.size() > 1) tiles.more("next", R.string.wallpaper_next, R.drawable.ic_picture, () -> atHome(MainActivity.ACTION_NEXT_WALLPAPER));
        Intent phone = new Intent(PhoneRemote.ACTION);
        if (PhoneRemote.works(this) && phone.resolveActivity(getPackageManager()) != null) {
            tiles.more("phone", R.string.phone_remote_tile, R.drawable.ic_menu_phone, () -> startActivityForResult(phone, 1));
        }
        tiles.start();
    }

    private void atHome(String action) {
        launch(new Intent(this, MainActivity.class).setAction(action));
    }

    /** Closes the panel, or it would still be there when the TV comes back, and then does it. */
    private void after(Runnable action) {
        finish();
        action.run();
    }

    /** Makes a button grow with focus, as the others do. */
    void light(View button) {
        if (growing != null) button.setOnFocusChangeListener(growing);
    }

    boolean moves() {
        return fades;
    }

    /** Says what to do in the place of the panel's name; 0 gives it back. */
    void hint(int text) {
        ((TextView) findViewById(R.id.quickMine)).setText(text == 0 ? R.string.quick_myglass : text);
    }

    /** The list of the page that takes the buttons' place, empty. */
    LinearLayout page() {
        LinearLayout list = findViewById(R.id.quickInputsList);
        list.removeAllViews();
        showingNotices = false;
        return list;
    }

    // ---- what plays, and notifications ---------------------------------------------------------------

    private void showNow(NowPlaying.Track track) {
        View card = findViewById(R.id.quickNow);
        // Down from the buttons over it goes to Pause, which is what one comes for.
        for (int over : new int[] {R.id.quickPower, R.id.quickGear}) findViewById(over).setNextFocusDownId(track == null ? View.NO_ID : R.id.quickNowPlay);
        if (track == null) {
            boolean here = card.hasFocus();
            card.setVisibility(View.GONE);
            if (here) findViewById(R.id.quickGear).requestFocus();
            return;
        }
        card.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.quickNowTitle)).setText(track.title);
        TextView by = findViewById(R.id.quickNowBy);
        by.setText(track.by);
        by.setVisibility(track.by == null ? View.GONE : View.VISIBLE);
        NowLine.cover(this, findViewById(R.id.quickNowArt), track, 13 * getResources().getDisplayMetrics().density);
        android.widget.ImageButton play = findViewById(R.id.quickNowPlay);
        play.setImageResource(track.playing ? R.drawable.ic_now_pause : R.drawable.ic_now_play);
        play.setContentDescription(getString(track.playing ? R.string.now_pause : R.string.now_play));
        play.setOnClickListener(v -> track.playOrPause());
        View back = findViewById(R.id.quickNowBack), next = findViewById(R.id.quickNowNext);
        if (back.isFocused() && !track.previous || next.isFocused() && !track.next) play.requestFocus();
        back.setVisibility(track.previous ? View.VISIBLE : View.GONE);
        next.setVisibility(track.next ? View.VISIBLE : View.GONE);
        // The ends of the row are ends: beyond them the arrows would find the power button.
        View first = track.previous ? back : play, last = track.next ? next : play;
        for (View button : new View[] {back, play, next}) {
            button.setNextFocusLeftId(button == first ? button.getId() : View.NO_ID);
            button.setNextFocusRightId(button == last ? button.getId() : View.NO_ID);
        }
        back.setOnClickListener(v -> track.skip(-1));
        next.setOnClickListener(v -> track.skip(1));
    }

    private boolean showingNotices;

    /** The row that says how many there are, and the page with them while it is open. */
    private void countNotices() {
        View box = findViewById(R.id.quickNoticesBox);
        List<android.service.notification.StatusBarNotification> notices = showsNotices ? GuardRevival.notices() : new ArrayList<>();
        int count = notices.size();
        if (count == 0 && box.hasFocus()) findViewById(R.id.quickGear).requestFocus();
        box.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        if (count > 0) ((TextView) findViewById(R.id.quickNotices)).setText(getResources().getQuantityString(R.plurals.quick_notices, count, count));
        if (!showingNotices) return;
        if (count == 0) closePage();
        else fillNotices(notices, null);
    }

    private void openNotices(View from) {
        List<android.service.notification.StatusBarNotification> notices = GuardRevival.notices();
        if (!notices.isEmpty()) fillNotices(notices, from);
    }

    /** @param from the button the page is of; null when the page is open already and only its rows have changed */
    private void fillNotices(List<android.service.notification.StatusBarNotification> notices, View from) {
        LinearLayout list = findViewById(R.id.quickInputsList);
        int at = from != null || list.getFocusedChild() == null ? 0 : list.indexOfChild(list.getFocusedChild());
        list = page();
        PanelNotices.fill(list, notices, this::finish);
        addLine(list);
        View all = InputMenu.row(list, R.drawable.ic_menu_delete, getString(R.string.quick_notices_clear), -1);
        all.setOnClickListener(v -> {
            for (android.service.notification.StatusBarNotification one : notices) GuardRevival.dismiss(one.getKey());
        });
        list.addView(all);
        if (from != null) {
            openPage(list, getString(R.string.quick_notices_title), from);
        } else {
            bareRows(list);
            View next = list.getChildAt(Math.min(at, notices.size() - 1));
            if (next != null) next.requestFocus();
        }
        showingNotices = true;
    }

    /** Out the way it came, when it is closed on purpose; whatever takes the screen instead finds it gone at once. */
    private void leave() {
        if (leaving) return;
        if (!fades) {
            finish();
            return;
        }
        leaving = true;
        View panel = findViewById(R.id.panel);
        int side = ((FrameLayout.LayoutParams) panel.getLayoutParams()).gravity == Gravity.LEFT ? -1 : 1;
        findViewById(R.id.scrim).getBackground().mutate();
        Fluid.of(panel, 210, Fluid.LEAVE).translationX(side * 372 * getResources().getDisplayMetrics().density)
                .setUpdateListener(a -> findViewById(R.id.scrim).getBackground().setAlpha(Math.round(255 * (1f - a.getAnimatedFraction()))))
                .withEndAction(this::finish).start();
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        return leaving || tiles != null && tiles.key(event) || super.dispatchKeyEvent(event);
    }

    /** The button whose page is in place of the tiles, which gets focus back. */
    private View pageOf;

    /** Turn off now, or restart, in place of the tiles. */
    private void showPower() {
        LinearLayout list = page();
        addPower(list, R.drawable.ic_menu_power, R.string.quick_power_off, HomeKeyService::sleepNow);
        addPower(list, R.drawable.ic_menu_restart, R.string.power_menu, HomeKeyService::openPowerMenu);
        openPage(list, getString(R.string.quick_power), findViewById(R.id.quickPower));
    }

    private void addPower(LinearLayout list, int icon, int title, Runnable action) {
        View row = InputMenu.row(list, icon, getString(title), -1);
        row.setOnClickListener(v -> after(action));
        list.addView(row);
    }

    /** The TV's inputs, in this panel in place of the tiles. */
    private void showInputs(InputMenu inputs, View from) {
        if (inputs.onlySourcePanel()) {
            inputs.openSourcePanel();
            finish();
            return;
        }
        LinearLayout list = page();
        inputs.fill(list, this::finish, () -> addLine(list));
        if (list.getChildCount() == 0) {
            Toast.makeText(this, R.string.no_inputs, Toast.LENGTH_SHORT).show();
            return;
        }
        openPage(list, getString(R.string.inputs), from);
    }

    /** Puts {@code list}, from {@link #page}, in place of the buttons; {@code from} is the one that gets focus back. */
    void openPage(LinearLayout list, CharSequence title, View from) {
        pageOf = from;
        ((TextView) findViewById(R.id.quickInputsBack)).setText(title);
        List<View> rows = bareRows(list);
        View page = findViewById(R.id.quickInputsPage);
        if (page.getVisibility() != View.VISIBLE) swap(R.id.quickMain, R.id.quickInputsPage, 1);
        InputMenu.focusFirst(rows);
    }

    private List<View> bareRows(LinearLayout list) {
        List<View> rows = new ArrayList<>();
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            if (row.isFocusable()) {
                if (inputsLight != null) Glider.bare(row);
                else row.setBackgroundResource(R.drawable.quick_row);
            }
            rows.add(row);
        }
        return rows;
    }

    void closePage() {
        showingNotices = false;
        swap(R.id.quickInputsPage, R.id.quickMain, -1);
        if (pageOf == null || !pageOf.requestFocus()) findViewById(R.id.quickGear).requestFocus();
    }

    /** @param side 1 going into a page, -1 coming back out of it. */
    private void swap(int from, int to, int side) {
        View next = findViewById(to);
        next.setVisibility(View.VISIBLE);
        findViewById(from).setVisibility(View.GONE);
        if (!fades) return;
        List<View> parts = parts((ViewGroup) next);
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < parts.size(); i++) Fluid.enter(parts.get(i), side * 40 * dp, 0f, 24 * i);
    }

    private View addLine(LinearLayout list) {
        float dp = getResources().getDisplayMetrics().density;
        View line = new View(this);
        line.setBackgroundColor(0x254E6078);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(dp));
        lp.setMargins(Math.round(12 * dp), Math.round(4 * dp), Math.round(12 * dp), Math.round(4 * dp));
        list.addView(line, lp);
        return line;
    }

    /** Back leaves a page for the tiles before it leaves the panel. */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (findViewById(R.id.quickInputsPage).getVisibility() == View.VISIBLE) closePage();
        else leave();
    }

    private void showSleepTimer() {
        int left = HomeKeyService.sleepMinutesLeft();
        String text = left == 0 ? getString(R.string.quick_timer_off) : getString(R.string.quick_timer_minutes, left);
        timerStatus.setText(text);
        timer.setContentDescription(getString(R.string.quick_timer) + ", " + text);
    }

    private static final android.view.animation.DecelerateInterpolator EASE_OUT =
            new android.view.animation.DecelerateInterpolator(1.5f);

    private static void animateFocus(View button, boolean focused, boolean reducedMotion) {
        float scale = !focused ? 1f : reducedMotion ? 1.01f : 1.045f;
        if (!reducedMotion) {
            float damping = focused ? 0.6f : 1f;
            Fluid.spring(button, R.id.spring_scale_x, DynamicAnimation.SCALE_X, 520f, damping).animateToFinalPosition(scale);
            Fluid.spring(button, R.id.spring_scale_y, DynamicAnimation.SCALE_Y, 520f, damping).animateToFinalPosition(scale);
            return;
        }
        button.animate().cancel();
        button.animate().scaleX(scale).scaleY(scale).setInterpolator(EASE_OUT)
                .setDuration(reducedMotion ? Motion.REDUCED_MS : focused ? 145 : 105).start();
    }

    @Override
    protected void onStart() {
        super.onStart();
        wifiStatus.start();
        if (nowPlaying != null) nowPlaying.start();
        if (showsNotices) GuardRevival.watch(this::countNotices);
    }

    @Override
    protected void onStop() {
        wifiStatus.stop();
        if (nowPlaying != null) nowPlaying.stop();
        GuardRevival.watch(null);
        super.onStop();
    }

    private Intent bluetoothTarget() {
        String bluetooth = Settings.ACTION_BLUETOOTH_SETTINGS;
        if (new Intent(bluetooth).resolveActivity(getPackageManager()) == null) {
            bluetooth = "com.google.android.intent.action.CONNECT_INPUT";
        }
        return SystemSettings.intent(this, bluetooth);
    }

    private void openBluetooth() {
        Intent target = bluetoothTarget();
        ResolveInfo handler = getPackageManager().resolveActivity(target, PackageManager.MATCH_DEFAULT_ONLY);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && handler != null
                && Manifest.permission.BLUETOOTH_CONNECT.equals(handler.activityInfo.permission)
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            // Some TVs guard their native accessory screen with Nearby devices.
            waitingForAccessories = true;
            requestPermissions(new String[] {Manifest.permission.BLUETOOTH_CONNECT}, REQUEST_ACCESSORIES);
            return;
        }
        launch(target);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(WAITING_FOR_ACCESSORIES, waitingForAccessories);
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != REQUEST_ACCESSORIES) return;
        waitingForAccessories = false;
        launch(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED
                ? bluetoothTarget() : SystemSettings.intent(this, Settings.ACTION_SETTINGS));
    }

    /** Settings pressed again while the panel is up. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        leave();
    }

    /** Anything else taking the screen (Home, an app, a screensaver) closes the panel. */
    @Override
    @SuppressWarnings("deprecation")
    protected void onPause() {
        super.onPause();
        if (waitingForAccessories) return;
        finish();
        overridePendingTransition(0, 0);
    }

    /** The screen is looked up when its button is pressed: asking the system for all of them would hold up the panel. */
    private void bind(int id, Supplier<Intent> target) {
        findViewById(id).setOnClickListener(v -> launch(target.get()));
    }

    private void launch(Intent target) {
        try {
            startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
