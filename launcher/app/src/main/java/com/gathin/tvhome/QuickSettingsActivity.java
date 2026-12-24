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

        wifiStatus = new WifiTileStatus(this, findViewById(R.id.quickWifi), cfg.wifiStatusColor);
        bind(R.id.quickGear, () -> SystemSettings.intent(this, Settings.ACTION_SETTINGS));
        bind(R.id.quickWifi, () -> SystemSettings.intent(this, Settings.ACTION_WIFI_SETTINGS));
        InputMenu inputs = new InputMenu(this, cfg);
        findViewById(R.id.quickInputs).setOnClickListener(v -> showInputs(inputs));
        findViewById(R.id.quickInputsBack).setOnClickListener(v -> closeInputs());
        findViewById(R.id.quickTimer).setOnClickListener(v -> {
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
            View.OnFocusChangeListener listener = (button, focused) ->
                    animateFocus(button, focused, cfg.reducedMotion);
            // The rows keep their size: grown, they would run over the corners of the group around them.
            for (int id : new int[] {R.id.quickGear, R.id.quickSaver, R.id.quickWifi, R.id.quickInputs,
                    R.id.quickTimer, R.id.quickAccess, R.id.quickBt}) {
                findViewById(id).setOnFocusChangeListener(listener);
            }
            if (state == null && !cfg.reducedMotion) open(panel, lp.gravity == Gravity.LEFT ? -1 : 1);
        }
        float round = 14f * getResources().getDisplayMetrics().density;
        // Lists have one highlight that flows from row to row; the tiles light up themselves.
        if (fades) {
            Glider.focus((ViewGroup) findViewById(R.id.quickHome).getParent(), Glider.ICE, round, true).bareRows();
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
        ViewGroup main = findViewById(R.id.quickMain);
        for (int i = 0; i < main.getChildCount(); i++) Fluid.enter(main.getChildAt(i), side * 52 * dp, 0f, 60 + 36 * i);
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
        return leaving || super.dispatchKeyEvent(event);
    }

    /** The TV's inputs, in this panel in place of the tiles. */
    private void showInputs(InputMenu inputs) {
        if (inputs.onlySourcePanel()) {
            inputs.openSourcePanel();
            finish();
            return;
        }
        LinearLayout list = findViewById(R.id.quickInputsList);
        list.removeAllViews();
        inputs.fill(list, this::finish, () -> addLine(list));
        if (list.getChildCount() == 0) {
            Toast.makeText(this, R.string.no_inputs, Toast.LENGTH_SHORT).show();
            return;
        }
        List<View> rows = new ArrayList<>();
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            if (row.isFocusable()) {
                if (inputsLight != null) Glider.bare(row);
                else row.setBackgroundResource(R.drawable.quick_row);
            }
            rows.add(row);
        }
        swap(R.id.quickMain, R.id.quickInputsPage, 1);
        InputMenu.focusFirst(rows);
    }

    private void closeInputs() {
        swap(R.id.quickInputsPage, R.id.quickMain, -1);
        findViewById(R.id.quickInputs).requestFocus();
    }

    /** @param side 1 going into a page, -1 coming back out of it. */
    private void swap(int from, int to, int side) {
        View next = findViewById(to);
        next.setVisibility(View.VISIBLE);
        findViewById(from).setVisibility(View.GONE);
        if (!fades) return;
        ViewGroup page = (ViewGroup) next;
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < page.getChildCount(); i++) Fluid.enter(page.getChildAt(i), side * 40 * dp, 0f, 24 * i);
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

    /** Back leaves the inputs for the tiles before it leaves the panel. */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (findViewById(R.id.quickInputsPage).getVisibility() == View.VISIBLE) closeInputs();
        else leave();
    }

    private void showSleepTimer() {
        int left = HomeKeyService.sleepMinutesLeft();
        String text = left == 0 ? getString(R.string.quick_timer_off) : getString(R.string.quick_timer_minutes, left);
        ((TextView) findViewById(R.id.quickTimerStatus)).setText(text);
        findViewById(R.id.quickTimer).setContentDescription(getString(R.string.quick_timer) + ", " + text);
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
    }

    @Override
    protected void onStop() {
        wifiStatus.stop();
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
