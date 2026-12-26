package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.IntSupplier;
import java.util.function.ObjIntConsumer;

/** Remote-friendly settings owned by the launcher; system settings stay one row away. */
public final class LauncherSettingsActivity extends Activity {
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }

    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";
    /**
     * Asks another app for pictures, so this one needs no network: docs/launcher.md, "Adding wallpapers". It gets the
     * size a picture fills on Home as the int extras width and height, and answers with their content addresses.
     */
    static final String ADD_PICTURES = "com.gathin.tvhome.action.ADD_PICTURES";
    private static final int ADD_REQUEST = 1, FEED_REQUEST = 2;
    private static final int[] DOCK_OPACITIES = {100, 70, 50, 30};
    private static final String[] CLOCK_FORMATS = {"system", "12", "24"};
    private static final int[] ROTATION_MINUTES = {0, 5, 15, 30, 60, 180, 1440};
    private static final int[] WALLPAPER_DIMS = {0, 15, 30, 45, 60};
    private static final int[] IDLE_MINUTES = {0, 2, 4, 10, 30};
    private static final int[] IDLE_PICTURE_SECONDS = {0, 10, 20, 40, 60};

    private interface Save {
        void to(SharedPreferences.Editor editor);
    }

    private SharedPreferences choices;
    /** The settings in force, read again after every change. */
    private Config config;
    /** What each row does to show the settings in force. */
    private final List<Runnable> rows = new ArrayList<>();
    private boolean mirrored;
    private WallpaperStrip strip;
    /** The theme's pictures and the added ones, which is what a rotation goes through. */
    private List<File> collection = Collections.emptyList();
    /** The collection, with the theme's single wallpaper.jpg before it. */
    private final List<File> pictures = new ArrayList<>();
    private final List<String> pictureNames = new ArrayList<>();
    private boolean named;
    private TextView wallpaperChoice;
    private TextView addWallpapers;
    private TextView deleteWallpapers;
    private boolean canAdd;
    /** The screen that adds pictures is over this one, or on its way. */
    private boolean aside;
    /** The sections on the left and, in the same order, their pages. */
    private TextView[] sections;
    private View[] pages;
    private int section;
    private ImageView backdrop;
    private String backdropName = "";
    /** The backdrop before this one, fading away over it. */
    private ImageView backdropBefore;
    /** The highlight on the section names: light while one has focus, glass while its page does. */
    private Glider names;
    private float dp;
    private boolean fades;
    private TextView animationsChoice;
    private TextView advancedChoice;
    private TextView followThemeChoice;
    private TextView openOnStartChoice;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_launcher_settings);
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        config = Config.load(this);
        Sounds.turn(this, config.extras.navSounds);
        Sounds.watch(getWindow().getDecorView());
        fades = config.animations && !config.reducedMotion;
        dp = getResources().getDisplayMetrics().density;
        backdrop = findViewById(R.id.settingsBackdrop);
        mirrored = getResources().getBoolean(R.bool.rtl_app_grid);
        // Mirror text alignment without globally opting the launcher into RTL. Numeric rows
        // still need explicit ordering in Android's no-supportsRtl compatibility mode.
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        View reorderChoice = findViewById(R.id.reorderChoice);
        reorderChoice.setVisibility(config.launcherSettingsButton ? View.VISIBLE : View.GONE);
        reorderChoice.setOnClickListener(v -> {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_REORDER, true));
            finish();
        });

        setUpWallpapers();

        group(views(R.id.columns4, R.id.columns5, R.id.columns6, R.id.columns7), () -> config.columns - 4, (e, i) -> e.putInt("columns", i + 4));
        group(views(R.id.rows0, R.id.rows1, R.id.rows2, R.id.rows3), () -> config.rowsBelowDock,
                (e, i) -> e.putInt(Config.ROWS_BELOW_DOCK_KEY, i));
        // The cinematic shelf and the glass dock have a band of their own, which the opacity does not reach.
        if (config.cinematicHome || config.dockGlass) findViewById(R.id.dockGroup).setVisibility(View.GONE);
        group(views(R.id.dock100, R.id.dock70, R.id.dock50, R.id.dock30), () -> indexOf(DOCK_OPACITIES, config.dockOpacity),
                (e, i) -> e.putInt(Config.DOCK_OPACITY_KEY, DOCK_OPACITIES[i]));
        toggle(R.id.greetingChoice, "show_greeting", () -> config.showGreeting);
        toggle(R.id.statsChoice, "show_stats", () -> config.showStats);

        group(views(R.id.clockSystem, R.id.clock12, R.id.clock24),
                () -> Arrays.asList(CLOCK_FORMATS).indexOf(config.clockFormat),
                (e, i) -> e.putString(Config.CLOCK_FORMAT_KEY, CLOCK_FORMATS[i]));
        toggle(R.id.clockBackChoice, "back_opens_clock", () -> config.backOpensClock);
        if (ClockActivity.hasFloatingClock(this)) {
            toggle(R.id.clockFloatingChoice, "floating_clock", () -> config.floatingClock);
        } else {
            findViewById(R.id.clockFloatingChoice).setVisibility(View.GONE);
        }
        toggle(R.id.clockPicturesChoice, "clock_wallpaper", () -> config.clockWallpaper);
        toggle(R.id.clockDepthChoice, Extras.DEPTH_KEY, () -> config.extras.clockDepth);
        if (config.extras.horizons.isEmpty() || findViewById(R.id.clockFloatingChoice).getVisibility() != View.VISIBLE) {
            findViewById(R.id.clockDepthChoice).setVisibility(View.GONE);
        }
        group(chips(R.id.clockIdle, IDLE_MINUTES, n -> n == 0 ? getString(R.string.off) : duration(n)),
                () -> indexOf(IDLE_MINUTES, config.homeIdleClockMinutes),
                (e, i) -> e.putInt(Config.IDLE_CLOCK_KEY, IDLE_MINUTES[i]));

        setUpExtras();

        animationsChoice = findViewById(R.id.animationsChoice);
        animationsChoice.setOnClickListener(v -> {
            boolean on = !config.animations;
            save(e -> e.putBoolean("animations", on).putBoolean("advanced_effects", on && config.advancedEffects));
        });
        advancedChoice = findViewById(R.id.advancedChoice);
        advancedChoice.setOnClickListener(v -> {
            if (config.advancedEffects) {
                save(e -> e.putBoolean("advanced_effects", false));
            } else {
                GlassDialog.dress(this, new AlertDialog.Builder(this)
                        .setTitle(R.string.advanced_effects)
                        .setMessage(R.string.advanced_effects_warning)
                        .setPositiveButton(R.string.enable,
                                (dialog, which) -> save(e -> e.putBoolean("advanced_effects", true)))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show());
            }
        });
        openOnStartChoice = findViewById(R.id.openOnStartChoice);
        if (config.openOnStartChoice) {
            openOnStartChoice.setVisibility(View.VISIBLE);
            openOnStartChoice.setOnClickListener(v -> showOpenOnStartPicker());
        }
        followThemeChoice = findViewById(R.id.followThemeChoice);
        followThemeChoice.setOnClickListener(v -> {
            if (hasOnTvChoices()) save(e -> Config.clearOnTvChoices(e).remove(OpenOnStart.KEY));
        });
        slidingSwitch(animationsChoice);
        slidingSwitch(advancedChoice);
        hint(advancedChoice, R.string.advanced_effects_warning);
        hint(followThemeChoice, R.string.follow_theme_hint);
        hint(findViewById(R.id.defaultHomeChoice), R.string.home_settings_help);
        findViewById(R.id.defaultHomeChoice).setOnClickListener(v ->
                open(new Intent(this, HomeSettingsActivity.class)));
        findViewById(R.id.tvSettingsChoice).setOnClickListener(v ->
                open(SystemSettings.intent(this, Settings.ACTION_SETTINGS)));
        findViewById(R.id.updatesChoice).setVisibility(Updates.there(this) ? View.VISIBLE : View.GONE);
        findViewById(R.id.updatesChoice).setOnClickListener(v -> open(Updates.screen(this)));
        refresh();
        setUpSections(state == null ? 0 : state.getInt(SECTION, 0));
    }

    /** MyGlass's own switches; the launcher's plain look has nothing of what they change. */
    private void setUpExtras() {
        if (!config.coolGlass) {
            for (int id : new int[] {R.id.byLightChoice, R.id.idlePictureGroup, R.id.tintChoice, R.id.statusChoice, R.id.tiltChoice,
                    R.id.soundsChoice, R.id.nowChoice, R.id.recentChoice, R.id.noticesChoice, R.id.continueChoice, R.id.contentChoice,
                    R.id.weatherChoice, R.id.cityChoice, R.id.lookChoice, R.id.phoneRemoteChoice, R.id.volumeBarChoice, R.id.volumeHoldChoice}) findViewById(id).setVisibility(View.GONE);
            return;
        }
        findViewById(R.id.lookChoice).setOnClickListener(v -> {
            startActivity(new Intent(this, MainActivity.class).setAction(MainActivity.ACTION_LOOK)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        });
        toggle(R.id.byLightChoice, Extras.BY_LIGHT_KEY, () -> config.extras.wallpaperByLight);
        group(chips(R.id.idlePicture, IDLE_PICTURE_SECONDS, n -> n == 0 ? getString(R.string.off) : getString(R.string.setting_seconds, n)),
                () -> indexOf(IDLE_PICTURE_SECONDS, config.extras.idlePictureSeconds),
                (e, i) -> e.putInt(Extras.IDLE_PICTURE_KEY, IDLE_PICTURE_SECONDS[i]));
        toggle(R.id.tintChoice, Extras.TINT_KEY, () -> config.extras.wallpaperTint);
        toggle(R.id.statusChoice, Extras.STATUS_KEY, () -> config.extras.statusIcons);
        toggle(R.id.tiltChoice, Extras.TILT_KEY, () -> config.extras.tileTilt);
        toggle(R.id.soundsChoice, Extras.SOUNDS_KEY, () -> config.extras.navSounds);
        rows.add(() -> Sounds.turn(this, config.extras.navSounds));
        toggle(R.id.recentChoice, Extras.RECENT_KEY, () -> config.extras.recentApps);
        // Both need the notification access that only a computer can give on a TV: without it they would do nothing.
        boolean access = NowPlaying.allowed(this);
        toggle(R.id.nowChoice, Extras.NOW_KEY, () -> config.extras.nowPlaying);
        toggle(R.id.noticesChoice, Extras.NOTICES_KEY, () -> config.extras.panelNotifications);
        findViewById(R.id.nowChoice).setVisibility(access ? View.VISIBLE : View.GONE);
        findViewById(R.id.noticesChoice).setVisibility(access ? View.VISIBLE : View.GONE);
        // Drawn by the key helper: without it there is no window that goes over Android's own bar.
        toggle(R.id.volumeBarChoice, Extras.VOLUME_KEY, () -> config.extras.volumeBar);
        rows.add(() -> VolumeBar.prepare(HomeKeyService.running, config));
        findViewById(R.id.volumeBarChoice).setVisibility(HomeKeyService.running != null ? View.VISIBLE : View.GONE);
        // Android repeats a held volume key only while the helper does not filter keys, so it steps aside for a few seconds.
        toggle(R.id.volumeHoldChoice, Extras.HOLD_KEY, () -> config.volumePausesFilter);
        rows.add(() -> {
            if (HomeKeyService.running != null) HomeKeyService.running.pauses(config);
        });
        findViewById(R.id.volumeHoldChoice).setVisibility(HomeKeyService.running != null && config.keyFilter ? View.VISIBLE : View.GONE);
        toggle(R.id.phoneRemoteChoice, Extras.REMOTE_KEY, () -> config.extras.phoneRemote);
        rows.add(() -> PhoneRemote.prepare(HomeKeyService.running, config));
        findViewById(R.id.phoneRemoteChoice).setOnClickListener(v -> {
            boolean on = !config.extras.phoneRemote;
            save(e -> e.putBoolean(Extras.REMOTE_KEY, on));
            if (on) askAddOn(new Intent(PhoneRemote.ACTION));   // the code to scan, at once: its button is still to be put in the panel
        });
        boolean phone = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && HomeKeyService.running != null
                && new Intent(PhoneRemote.ACTION).resolveActivity(getPackageManager()) != null;
        findViewById(R.id.phoneRemoteChoice).setVisibility(phone ? View.VISIBLE : View.GONE);
        setUpFeed();
    }

    /** What the Home feed add-on brings: not here without it. Switched on for the first time, each asks for what it needs. */
    private void setUpFeed() {
        boolean there = HomeFeed.there(this);
        for (int id : new int[] {R.id.continueChoice, R.id.weatherChoice, R.id.cityChoice}) {
            findViewById(id).setVisibility(there ? View.VISIBLE : View.GONE);
        }
        // What was last played in an app needs no add-on, only the access that now_playing has (Played).
        findViewById(R.id.contentChoice).setVisibility(there || NowPlaying.allowed(this) ? View.VISIBLE : View.GONE);
        feedToggle(R.id.contentChoice, Extras.APP_CONTENT_KEY, () -> config.extras.appContent, HomeFeed.ACCESS_ACTION, state -> state.access);
        rows.add(() -> Played.prepare(this));
        if (!there) return;
        feedToggle(R.id.continueChoice, Extras.CONTINUE_KEY, () -> config.extras.continueWatching, HomeFeed.ACCESS_ACTION, state -> state.access);
        feedToggle(R.id.weatherChoice, Extras.WEATHER_KEY, () -> config.extras.homeWeather, HomeFeed.CITY_ACTION, state -> state.city != null);
        findViewById(R.id.cityChoice).setOnClickListener(v -> askFeed(HomeFeed.CITY_ACTION));
    }

    /** @param has whether the add-on needs nothing more for this; if it does, {@code ask} opens where to give it */
    private void feedToggle(int id, String key, BooleanSupplier on, String ask, Predicate<HomeFeed.State> has) {
        toggle(id, key, on);
        findViewById(id).setOnClickListener(v -> {
            boolean now = !on.getAsBoolean();
            save(e -> e.putBoolean(key, now));
            if (now) HomeFeed.of(this).state(state -> {
                if (state != null && !has.test(state) && !isDestroyed()) askFeed(ask);
            });
        });
    }

    /** For a result it does not give: only so does the add-on know who opens its screen, and wear this one's typeface. */
    private void askFeed(String action) {
        askAddOn(new Intent(action).setPackage(HomeFeed.PACKAGE));
    }

    private void askAddOn(Intent screen) {
        try {
            startActivityForResult(screen, FEED_REQUEST);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }

    private void showCity() {
        TextView row = findViewById(R.id.cityChoice);
        if (row.getVisibility() == View.VISIBLE) HomeFeed.of(this).state(state -> row.setText(state == null || state.city == null
                ? getString(R.string.weather_city) : getString(R.string.weather_city_is, state.city)));
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(SECTION, section);
    }

    // ---- sections -----------------------------------------------------------------------------------

    private static final String SECTION = "section";

    private void setUpSections(int open) {
        sections = views(R.id.navWallpaper, R.id.navHome, R.id.navClock, R.id.navGeneral);
        pages = new View[] {findViewById(R.id.pageWallpaper), findViewById(R.id.pageHome), findViewById(R.id.pageClock),
                findViewById(R.id.pageGeneral)};
        if (pictures.isEmpty() && !canAdd) {
            sections[0].setVisibility(View.GONE);
            open = Math.max(1, open);
        }
        lightGroups();
        for (int i = 0; i < sections.length; i++) {
            int index = i;
            sections[i].setOnFocusChangeListener((v, focused) -> {
                if (focused) showSection(index);
                names.setColor(focused ? Glider.ICE : NAME_OPEN);
            });
            sections[i].setOnClickListener(v -> enterSection());
        }
        strip.showSelected();
        section = -1;
        showSection(open);
        sections[open].requestFocus();
    }

    private static final int NAME_OPEN = 0xFF2C4054, VALUE_IN_FORCE = 0xFF34597A;

    /** One highlight for the names and one for each group of rows; the rows of values have theirs already (light). */
    private void lightGroups() {
        LinearLayout list = findViewById(R.id.settingsNav);
        names = Glider.focus(list, Glider.ICE, 14 * dp, fades).stay();
        names.bareRows();
        for (View page : pages) lightGroups((ViewGroup) page);
    }

    private void lightGroups(ViewGroup in) {
        for (int i = 0; i < in.getChildCount(); i++) {
            if (!(in.getChildAt(i) instanceof LinearLayout)) continue;
            LinearLayout group = (LinearLayout) in.getChildAt(i);
            if (group.getBackground() instanceof Glider) continue;
            if (group.getChildCount() > 0 && group.getChildAt(0).isFocusable()) {
                glaze(group);
                Glider.focus(group, Glider.ICE, 14 * dp, fades).bareRows();
            } else {
                lightGroups(group);
            }
        }
    }

    /** The highlight of a row of values, with a second one that slides to the value in force. */
    private Glider light(TextView[] values) {
        glaze((ViewGroup) values[0].getParent());
        Glider light = Glider.choices((ViewGroup) values[0].getParent(), VALUE_IN_FORCE, 14 * dp, fades);
        light.bareRows();
        return light;
    }

    /** The groups' liquid glass, over the same wallpaper as Home's. */
    private final List<LiquidGlass> panes = new ArrayList<>();
    private int[] frost;

    private void glaze(View group) {
        panes.add(LiquidGlass.on(group, 18 * dp).behind(frost, false));
    }

    private void slidingSwitch(TextView row) {
        row.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, new SwitchDrawable(dp, fades), null);
    }

    private void showSection(int index) {
        if (index == section) return;
        stopMarking();
        int way = index > section ? 1 : -1;
        section = index;
        for (int i = 0; i < pages.length; i++) {
            pages[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
            sections[i].setSelected(i == index);
        }
        findViewById(R.id.settingsPages).scrollTo(0, 0);
        if (!fades) return;
        Fluid.cascade((ViewGroup) pages[index], 0f, way * 34 * dp, 0, 34);
    }

    /** From a section's name to its page: the picture on Home, or the page's first row. */
    private void enterSection() {
        if (section == 0) {
            strip.focusSelected();
            return;
        }
        pages[section].requestFocus(View.FOCUS_DOWN);
        View first = inForce(getCurrentFocus());
        if (first != null) first.requestFocus();
    }

    /** The value in force in the row {@code choice} belongs to; null when it is no row of values, or none is. */
    private View inForce(View choice) {
        if (choice == null || !(choice.getParent() instanceof LinearLayout)) return null;
        LinearLayout row = (LinearLayout) choice.getParent();
        if (row.getOrientation() != LinearLayout.HORIZONTAL) return null;
        for (int i = 0; i < row.getChildCount(); i++) if (row.getChildAt(i).isSelected()) return row.getChildAt(i);
        return null;
    }

    /** The arrows between the two columns: into a page from its name, and back to that same name. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        View focus = getCurrentFocus();
        if (event.getAction() != KeyEvent.ACTION_DOWN || focus == null || sections == null) return super.dispatchKeyEvent(event);
        int direction = direction(event.getKeyCode());
        if (direction == 0) return super.dispatchKeyEvent(event);
        View actions = findViewById(R.id.wallpaperActions);
        if (focus.getParent() == actions) {
            moveFromAction(focus, direction);
            return true;
        }
        View next = focus.focusSearch(direction);
        if (focus.getParent() == findViewById(R.id.wallpaperStrip)) {
            // The buttons are over one end of the row: Up reaches them from any picture, and the ends of the row don't.
            if (direction == View.FOCUS_UP) {
                (strip.marking() || addWallpapers.getVisibility() != View.VISIBLE ? deleteWallpapers : addWallpapers).requestFocus();
                return true;
            }
            if (next != null && next.getParent() == actions) return true;
        }
        boolean inNames = focus.getParent() == sections[0].getParent();
        boolean toNames = next != null && next.getParent() == sections[0].getParent();
        if (inNames && !toNames) {
            // Up and Down stop at the ends of the list; only the arrow towards the page goes there.
            if ((direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT) && towardsPage(direction)) enterSection();
            return true;
        }
        if (!inNames && toNames) {
            if (direction == View.FOCUS_LEFT || direction == View.FOCUS_RIGHT) sections[section].requestFocus();
            return true;
        }
        // Up or Down into a row of values starts from the one in force, not from whichever is nearest.
        if (next != null && next.getParent() != focus.getParent()
                && (direction == View.FOCUS_UP || direction == View.FOCUS_DOWN)) {
            if (next.getParent() == findViewById(R.id.wallpaperStrip)) {
                strip.focusSelected();
                return true;
            }
            View current = inForce(next);
            if (current != null) return current.requestFocus(direction);
        }
        return super.dispatchKeyEvent(event);
    }

    /** From a button over the pictures: to the other one, back to the picture focus came from, or to the names. */
    private void moveFromAction(View from, int direction) {
        View other = from == addWallpapers ? deleteWallpapers : addWallpapers;
        if (direction == View.FOCUS_DOWN) strip.focusAgain();
        if (direction != View.FOCUS_LEFT && direction != View.FOCUS_RIGHT) return;
        boolean toOther = (other.getLeft() > from.getLeft()) == (direction == View.FOCUS_RIGHT);
        if (toOther && other.getVisibility() == View.VISIBLE) other.requestFocus();
        else if (!towardsPage(direction)) sections[section].requestFocus();
    }

    /** Whether an arrow points from the names to the page, which a right-to-left language has on their left. */
    private boolean towardsPage(int direction) {
        return (direction == View.FOCUS_RIGHT) == (sections[0].getRight() < ((View) pages[0].getParent().getParent()).getLeft());
    }

    private static int direction(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP: return View.FOCUS_UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return View.FOCUS_DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return View.FOCUS_LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return View.FOCUS_RIGHT;
            default: return 0;
        }
    }

    /** Explains a row under its page while the row has focus. */
    private void hint(View row, int text) {
        TextView hint = findViewById(R.id.generalHint);
        row.setOnFocusChangeListener((v, focused) -> hint.setText(focused ? getString(text) : ""));
    }

    @Override
    protected void onDestroy() {
        if (strip != null) strip.close();
        super.onDestroy();
    }

    // ---- wallpaper ----------------------------------------------------------------------------------

    private void setUpWallpapers() {
        canAdd = new Intent(ADD_PICTURES).resolveActivity(getPackageManager()) != null;
        wallpaperChoice = findViewById(R.id.wallpaperChoice);
        addWallpapers = findViewById(R.id.addWallpapers);
        deleteWallpapers = findViewById(R.id.deleteWallpapers);
        readPictures();
        strip = new WallpaperStrip(findViewById(R.id.wallpaperStrip), pictures, pictureNames, fades, new WallpaperStrip.Listener() {
            @Override
            public void onPick(int position) {
                if (strip.marking()) mark(position);
                else pick(position);
            }

            @Override
            public void onHold(int position) {
                startMarking();
                mark(position);
            }

            @Override
            public void onFocus(int position) {
                namePicture(position);
            }
        });
        rows.add(() -> {
            int shown = shownPicture();
            strip.select(shown);
            showActions();
            showBackdrop(shown >= 0 && shown < pictures.size() ? pictures.get(shown) : null);
        });
        for (TextView button : new TextView[] {addWallpapers, deleteWallpapers}) {
            button.setOnFocusChangeListener((v, focused) -> nameFocused());
        }
        addWallpapers.setOnClickListener(v -> {
            if (strip.marking()) leaveMarking();
            else addPictures();
        });
        deleteWallpapers.setOnClickListener(v -> {
            if (strip.marking()) deleteMarked();
            else startMarking();
        });

        TextView shuffle = findViewById(R.id.shuffleChoice);
        shuffle.setOnClickListener(v -> save(e -> e.putString(Config.WALLPAPER_ORDER_KEY,
                shuffled() ? WallpaperRotation.ORDER_SEQUENTIAL : WallpaperRotation.ORDER_SHUFFLE)));
        slidingSwitch(shuffle);
        rows.add(() -> showState(shuffle, shuffled()));
        toggle(R.id.captionsChoice, "wallpaper_captions", () -> config.wallpaperCaptions);

        TextView[] every = chips(R.id.rotationMinutes, ROTATION_MINUTES, n -> n == 0 ? getString(R.string.off) : duration(n));
        for (int i = 0; i < every.length; i++) {
            int minutes = ROTATION_MINUTES[i];
            every[i].setOnClickListener(v -> {
                if (minutes > 0) rotateEvery(minutes);
                else if (rotating()) save(e -> e.putString(Config.WALLPAPER_CHOICE_KEY, shownFile().getName()));
            });
        }
        if (mirrored) reverseRow(every);
        Glider light = light(every);
        rows.add(() -> {
            int now = indexOf(ROTATION_MINUTES, rotating() ? config.wallpaperRotationMinutes : 0);
            for (int i = 0; i < every.length; i++) every[i].setSelected(i == now);
            light.mark(now < 0 ? null : every[now]);
        });
        group(chips(R.id.wallpaperDim, WALLPAPER_DIMS, n -> getString(R.string.setting_percent, n)),
                () -> indexOf(WALLPAPER_DIMS, config.wallpaperDim),
                (e, i) -> e.putInt(Config.WALLPAPER_DIM_KEY, WALLPAPER_DIMS[i]));
    }

    /** The pictures this TV has now, with what they are called. */
    private void readPictures() {
        File dir = Config.dir(this);
        collection = WallpaperShelf.pictures(dir);
        pictures.clear();
        // A theme with a single wallpaper.jpg offers that picture too (Config maps the choice back to it).
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) pictures.add(single);
        pictures.addAll(collection);
        Map<String, String> captions = WallpaperShelf.names(dir);
        named = !captions.isEmpty();
        pictureNames.clear();
        for (File picture : pictures) pictureNames.add(WallpaperCaptions.title(picture.getName(), captions));
        pictureNames.add(getString(R.string.wallpaper_none));
    }

    /** The buttons over the row and the rows under it, for looking at the pictures or for marking some of them. */
    private void showActions() {
        boolean marking = strip.marking();
        int marked = strip.marked().size();
        addWallpapers.setVisibility(marking || canAdd ? View.VISIBLE : View.GONE);
        addWallpapers.setContentDescription(getString(marking ? android.R.string.cancel : R.string.wallpaper_add));
        addWallpapers.setCompoundDrawablesRelativeWithIntrinsicBounds(marking ? R.drawable.ic_menu_cancel : R.drawable.ic_menu_add, 0, 0, 0);
        deleteWallpapers.setVisibility(pictures.isEmpty() ? View.GONE : View.VISIBLE);
        deleteWallpapers.setContentDescription(marking ? getString(R.string.wallpaper_delete_marked, marked)
                : getString(R.string.wallpaper_delete));
        deleteWallpapers.setText(marked == 0 ? "" : String.valueOf(marked));
        deleteWallpapers.setCompoundDrawablePadding(marked == 0 ? 0 : Math.round(7 * dp));
        findViewById(R.id.captionsChoice).setVisibility(named ? View.VISIBLE : View.GONE);
        findViewById(R.id.rotationGroup).setVisibility(marking || collection.size() < 2 ? View.GONE : View.VISIBLE);
        findViewById(R.id.dimGroup).setVisibility(marking || pictures.isEmpty() ? View.GONE : View.VISIBLE);
        findViewById(R.id.markHint).setVisibility(marking ? View.VISIBLE : View.GONE);
        nameFocused();
    }

    private void nameFocused() {
        View focus = getCurrentFocus();
        if (focus != null && (focus == addWallpapers || focus == deleteWallpapers)) wallpaperChoice.setText(focus.getContentDescription());
        else namePicture(strip.focused());
    }

    /** Above the row: the focused picture's name, or while none is focused the one on Home. */
    private void namePicture(int focused) {
        int position = focused >= 0 ? focused : shownPicture();
        wallpaperChoice.setText(position < 0 ? getString(R.string.wallpaper_theme_default) : pictureNames.get(position));
    }

    // Marking: OK chooses the pictures to delete instead of putting one on Home.

    private void startMarking() {
        if (strip.marking() || pictures.isEmpty()) return;
        strip.mark(true);
        showActions();
        if (fades) Fluid.enter(findViewById(R.id.markHint), 0f, 18 * dp, 0);
        if (strip.focused() < 0) strip.focusAgain();
    }

    private void mark(int position) {
        strip.toggle(position);
        showActions();
    }

    private void stopMarking() {
        if (!strip.marking()) return;
        strip.mark(false);
        showActions();
        if (!fades) return;
        Fluid.enter(findViewById(R.id.rotationGroup), 0f, 18 * dp, 0);
        Fluid.enter(findViewById(R.id.dimGroup), 0f, 18 * dp, 34);
    }

    /** Stops marking with focus on the pictures, whichever button or key asked for it. */
    private void leaveMarking() {
        strip.focusAgain();
        stopMarking();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (strip.marking()) leaveMarking();
        else super.onBackPressed();
    }

    /** Deletes the marked pictures. The nearest one that stays takes the place of the one on Home if that went too. */
    private void deleteMarked() {
        Set<File> going = new HashSet<>(strip.marked());
        if (going.isEmpty()) {
            leaveMarking();
            return;
        }
        int shown = shownPicture();
        boolean onHome = shown >= 0 && shown < pictures.size();
        boolean goes = onHome && going.contains(pictures.get(shown));
        File next = onHome ? WallpaperShelf.nearest(pictures, shown, going) : null;
        int last = pictures.indexOf(strip.lastPicture());
        File focus = last < 0 ? next : WallpaperShelf.nearest(pictures, last, going);
        boolean rotates = rotating();
        List<File> before = new ArrayList<>(pictures);
        for (File picture : going) WallpaperShelf.remove(Config.dir(this), picture);
        readPictures();
        strip.changed(before);
        strip.mark(false);   // after the change, so the ones that go keep their mark while they fade
        if (rotates && collection.contains(next)) WallpaperPlayer.continueFrom(this, collection, next);
        save(e -> {
            if (!goes || rotates) return;
            if (next == null) e.remove(Config.WALLPAPER_CHOICE_KEY);
            else e.putString(Config.WALLPAPER_CHOICE_KEY, next.getName());
        });
        strip.focus(focus == null ? pictures.size() : pictures.indexOf(focus));
    }

    private void addPictures() {
        if (aside) return;   // OK twice in a row
        android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
        Intent ask = new Intent(ADD_PICTURES)
                .putExtra("width", Math.round(screen.widthPixels * WallpaperPlayer.OVERSIZE))
                .putExtra("height", Math.round(screen.heightPixels * WallpaperPlayer.OVERSIZE));
        try {
            startActivityForResult(ask, ADD_REQUEST);
            stepAside(true);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }

    /** Leaves only the wallpaper in sight while the screen that adds pictures is over this one. */
    private void stepAside(boolean aside) {
        this.aside = aside;
        for (View part : new View[] {findViewById(R.id.settingsNav), findViewById(R.id.settingsPages)}) {
            if (fades) Fluid.of(part, aside ? 240 : 480, Fluid.ARRIVE).alpha(aside ? 0f : 1f).start();
            else part.setAlpha(aside ? 0f : 1f);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (aside) stepAside(false);
        showCity();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        ClipData chosen = request == ADD_REQUEST && result == RESULT_OK && data != null ? data.getClipData() : null;
        if (chosen == null) return;
        // Opened here, while this screen may still read them, and copied without holding it up.
        List<InputStream> open = new ArrayList<>();
        List<String> called = new ArrayList<>();
        for (int i = 0; i < chosen.getItemCount(); i++) {
            Uri from = chosen.getItemAt(i).getUri();
            try {
                if (from == null || !"content".equals(from.getScheme())) throw new IOException("Not a content address");
                String name = called(from);
                InputStream in = getContentResolver().openInputStream(from);
                if (in == null) throw new IOException("Nothing there");
                called.add(name);
                open.add(in);
            } catch (IOException | RuntimeException unreadable) {
                android.util.Log.w("TvHome.Wallpaper", "Cannot read a picture to add", unreadable);
            }
        }
        int asked = chosen.getItemCount();
        File dir = Config.dir(this);
        new Thread(() -> {
            List<File> added = new ArrayList<>();
            for (int i = 0; i < open.size(); i++) {
                try (InputStream in = open.get(i)) {
                    added.add(WallpaperShelf.add(dir, in, called.get(i)));
                } catch (IOException | RuntimeException refused) {
                    android.util.Log.w("TvHome.Wallpaper", "Cannot add a picture", refused);
                }
            }
            runOnUiThread(() -> showAdded(added, asked - added.size()));
        }, "add-wallpapers").start();
    }

    /** What the other app calls the picture, without its extension; empty when it does not say. */
    private String called(Uri picture) {
        try (Cursor row = getContentResolver().query(picture, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            String name = row != null && row.moveToFirst() ? row.getString(0) : null;
            return name == null ? "" : WallpaperCaptions.title(name, Collections.emptyMap());
        }
    }

    /** The added pictures slide into the row, and the first of them goes on Home. */
    private void showAdded(List<File> added, int refused) {
        if (refused > 0) Toast.makeText(this, getString(R.string.wallpaper_not_added, refused), Toast.LENGTH_LONG).show();
        if (added.isEmpty()) return;
        List<File> before = new ArrayList<>(pictures);
        readPictures();
        config = Config.load(this);
        strip.changed(before);
        int first = pictures.indexOf(added.get(0));
        pick(first);
        if (first >= 0) strip.focus(first);
    }

    /** Home's picture behind this screen, at half its size: the shade over it leaves no detail to miss. */
    private void showBackdrop(File picture) {
        String name = picture == null ? "" : picture.getName();
        if (name.equals(backdropName)) return;
        backdropName = name;
        if (picture == null) {
            backdrop.setImageDrawable(null);
            return;
        }
        strip.decode(picture, getResources().getDisplayMetrics().widthPixels / 2, bitmap -> {
            if (!name.equals(backdropName)) return;
            if (fades && backdrop.getDrawable() != null) {
                // The old picture leaves over the new one, so the screen never dips to its plain colour.
                if (backdropBefore == null) {
                    backdropBefore = new ImageView(this);
                    backdropBefore.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    backdropBefore.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                    ViewGroup root = (ViewGroup) backdrop.getParent();
                    root.addView(backdropBefore, root.indexOfChild(backdrop) + 1, new android.widget.FrameLayout.LayoutParams(-1, -1));
                }
                android.view.ViewPropertyAnimator out = Fluid.of(backdropBefore, 700, new android.view.animation.AccelerateDecelerateInterpolator());
                backdropBefore.setImageDrawable(backdrop.getDrawable());
                backdropBefore.setAlpha(1f);
                out.alpha(0f).withEndAction(() -> backdropBefore.setImageDrawable(null)).start();
            }
            if (bitmap != null) {
                android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
                Tone before = Tone.inForce();
                Tone.use(config.extras.wallpaperTint && config.coolGlass ? Tone.read(bitmap) : null);
                if (Tone.inForce() != before) Tone.redraw((View) backdrop.getParent());
                frost = Frost.of(bitmap, screen.widthPixels, screen.heightPixels);
                for (LiquidGlass pane : panes) pane.behind(frost, fades);
            }
            boolean first = backdrop.getDrawable() == null;
            backdrop.setImageBitmap(bitmap);
            if (fades && first) {
                android.view.ViewPropertyAnimator in = Fluid.of(backdrop, 900, Fluid.ARRIVE);
                backdrop.setAlpha(0f);
                backdrop.setScaleX(1.08f);
                backdrop.setScaleY(1.08f);
                in.alpha(1f).scaleX(1f).scaleY(1f).start();
            }
        });
    }

    private boolean rotating() {
        return config.wallpaperEnabled && config.wallpapers.size() > 1 && config.wallpaperRotationMinutes > 0;
    }

    private boolean shuffled() {
        return WallpaperRotation.ORDER_SHUFFLE.equals(config.wallpaperOrder);
    }

    /** The tile of the picture Home shows, the last one for no wallpaper, or -1 before a rotation has begun. */
    private int shownPicture() {
        if (!config.wallpaperEnabled || config.wallpapers.isEmpty()) return pictures.size();
        String name = rotating()
                ? getSharedPreferences("wallpaper_rotation", MODE_PRIVATE).getString("image", "")
                : config.wallpapers.get(0).getName();
        for (int i = 0; i < pictures.size(); i++) if (pictures.get(i).getName().equals(name)) return i;
        return -1;
    }

    private File shownFile() {
        int shown = shownPicture();
        return shown >= 0 && shown < pictures.size() ? pictures.get(shown) : collection.get(0);
    }

    /** Puts a picture on Home now. A rotation goes on from it; without one it stays. */
    private void pick(int position) {
        if (position < 0) return;
        if (position == pictures.size()) {
            save(e -> e.putString(Config.WALLPAPER_CHOICE_KEY, WallpaperRotation.CHOICE_NONE));
            return;
        }
        File picture = pictures.get(position);
        if (rotating() && collection.contains(picture)) {
            WallpaperPlayer.continueFrom(this, collection, picture);
            save(e -> { });
        } else {
            save(e -> e.putString(Config.WALLPAPER_CHOICE_KEY, picture.getName()));
        }
    }

    /** Turns the rotation on, or changes how often it moves, from the picture now on Home. */
    private void rotateEvery(int minutes) {
        File from = shownFile();
        WallpaperPlayer.continueFrom(this, collection, collection.contains(from) ? from : collection.get(0));
        save(e -> e.remove(Config.WALLPAPER_CHOICE_KEY).putInt(Config.ROTATION_MINUTES_KEY, minutes));
    }

    // ---- rows ---------------------------------------------------------------------------------------

    private TextView[] views(int... ids) {
        TextView[] views = new TextView[ids.length];
        for (int i = 0; i < ids.length; i++) views[i] = findViewById(ids[i]);
        return views;
    }

    /** One choice per value, added to the empty row {@code id}. */
    private TextView[] chips(int id, int[] values, IntFunction<String> label) {
        LinearLayout row = findViewById(id);
        TextView[] chips = new TextView[values.length];
        float dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < values.length; i++) {
            chips[i] = new TextView(this, null, 0, R.style.SettingsColumnChoice);
            chips[i].setText(label.apply(values[i]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Math.round(42 * dp), 1);
            row.addView(chips[i], lp);
        }
        return chips;
    }

    /** A row of choices of which one is in force. */
    private void group(TextView[] chips, IntSupplier current, ObjIntConsumer<SharedPreferences.Editor> choose) {
        for (int i = 0; i < chips.length; i++) {
            int index = i;
            chips[i].setOnClickListener(v -> {
                if (current.getAsInt() != index) save(e -> choose.accept(e, index));
            });
        }
        if (mirrored) reverseRow(chips);
        Glider light = light(chips);
        rows.add(() -> {
            int now = current.getAsInt();
            for (int i = 0; i < chips.length; i++) chips[i].setSelected(now == i);
            light.mark(now >= 0 && now < chips.length ? chips[now] : null);
        });
    }

    /** An on/off choice saved under {@code key}. */
    private void toggle(int id, String key, BooleanSupplier on) {
        TextView view = findViewById(id);
        slidingSwitch(view);
        view.setOnClickListener(v -> save(e -> e.putBoolean(key, !on.getAsBoolean())));
        rows.add(() -> showState(view, on.getAsBoolean()));
    }

    private void showState(TextView view, boolean on) {
        view.setSelected(on);   // the switch at its end
        view.setContentDescription(view.getText() + ", " + getString(on ? R.string.on : R.string.off));
    }

    private String duration(int minutes) {
        return minutes < 60 ? getString(R.string.quick_timer_minutes, minutes) : getString(R.string.setting_hours, minutes / 60);
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) if (values[i] == value) return i;
        return -1;
    }

    private static void reverseRow(TextView[] views) {
        LinearLayout row = (LinearLayout) views[0].getParent();
        row.removeAllViews();
        for (int i = views.length - 1; i >= 0; i--) row.addView(views[i]);
    }

    /** Off, then every app with a TV entry point by name. Saved at once; it is read on the next boot. */
    private void showOpenOnStartPicker() {
        PackageManager pm = getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        String[] labels = new String[apps.size() + 1];
        labels[0] = getString(R.string.off);
        String current = choices.getString(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            if (apps.get(i)[1].equals(current)) checked = i + 1;
        }
        GlassDialog.dress(this, new AlertDialog.Builder(this)
                .setTitle(R.string.open_on_start_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) choices.edit().remove(OpenOnStart.KEY).apply();
                    else {
                        OpenOnStart.skipThisBoot(this);
                        choices.edit().putString(OpenOnStart.KEY, apps.get(which - 1)[1]).apply();
                    }
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    /** The picked app's name, its package when it is gone, or Off. */
    private String openOnStartLabel() {
        String pkg = choices.getString(OpenOnStart.KEY, "");
        if (pkg.isEmpty()) return getString(R.string.off);
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    /**
     * Saves a choice and shows it. Home rebuilds when it next resumes because the change count moved, whether these
     * settings are left with Back or with the remote's Home button (which cancels the activity result).
     */
    private void save(Save change) {
        SharedPreferences.Editor editor = choices.edit();
        change.to(editor);
        editor.putLong(Config.SETTINGS_REVISION_KEY, choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
        setResult(RESULT_OK);
        config = Config.load(this);
        refresh();
    }

    private void refresh() {
        for (Runnable row : rows) row.run();
        showState(animationsChoice, config.animations);
        showState(advancedChoice, config.animations && config.advancedEffects);
        advancedChoice.setEnabled(config.animations);
        advancedChoice.setAlpha(config.animations ? 1f : 0.5f);
        openOnStartChoice.setText(getString(R.string.open_on_start_state, openOnStartLabel()));
        followThemeChoice.setAlpha(hasOnTvChoices() ? 1f : 0.5f);   // nothing to reset
    }

    private boolean hasOnTvChoices() {
        return Config.hasOnTvChoices(choices) || choices.contains(OpenOnStart.KEY);
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }
}
