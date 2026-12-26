package io.github.fiskk.homefeed;

import android.app.Activity;
import android.content.Context;
import android.content.res.Resources;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The city whose weather Home shows: its first letters, and the ones that begin like that. */
public final class CityActivity extends Activity {
    private static final PathInterpolator ARRIVE = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final int WAIT_MS = 450;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Runnable search = this::search;
    private EditText city;
    private TextView note, units, forget;
    private LinearLayout found;
    private String asked = "";
    /** Done was pressed before the answer came: focus goes to the first city as soon as there is one. */
    private boolean goToFirst;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_city);
        city = findViewById(R.id.city);
        note = findViewById(R.id.note);
        units = findViewById(R.id.units);
        forget = findViewById(R.id.forget);
        found = findViewById(R.id.found);
        String place = Weather.place(this);
        if (place != null) city.setHint(place);
        city.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                main.removeCallbacks(search);
                main.postDelayed(search, WAIT_MS);
            }
        });
        city.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH && (event == null || event.getKeyCode() != KeyEvent.KEYCODE_ENTER)) return false;
            goToFirst = true;
            main.removeCallbacks(search);
            search();
            leaveKeyboard();
            return true;
        });
        units.setOnClickListener(v -> {
            Weather.useFahrenheit(this, !Weather.fahrenheit(this));
            showUnits();
        });
        forget.setVisibility(place == null ? View.GONE : View.VISIBLE);
        forget.setOnClickListener(v -> {
            Weather.forget(this);
            done();
        });
        showUnits();
        wearLaunchersType();
        ViewGroup screen = findViewById(R.id.screen);
        for (int i = 0; i < screen.getChildCount(); i++) {
            View part = screen.getChildAt(i);
            part.setAlpha(0f);
            part.setTranslationY(26 * getResources().getDisplayMetrics().density);
            part.animate().alpha(1f).translationY(0f).setStartDelay(40L * i).setDuration(560).setInterpolator(ARRIVE).start();
        }
        city.requestFocus();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        io.shutdownNow();
    }

    private void showUnits() {
        units.setText(getString(Weather.fahrenheit(this) ? R.string.fahrenheit : R.string.celsius));
    }

    private void search() {
        String name = city.getText().toString().trim();
        if (name.length() < 2) {
            asked = "";
            show(null);
            return;
        }
        if (name.equals(asked)) {
            focusFirst();
            return;
        }
        asked = name;
        io.execute(() -> {
            List<Weather.Place> places;
            try {
                places = Weather.search(name, Locale.getDefault().getLanguage());
            } catch (Exception offline) {
                places = null;
            }
            List<Weather.Place> answer = places;
            main.post(() -> {
                if (isFinishing() || !name.equals(asked)) return;   // more has been typed since
                note.setText(answer == null ? R.string.no_network : answer.isEmpty() ? R.string.nothing : R.string.about);
                if (answer == null) asked = "";
                show(answer);
            });
        });
    }

    private void show(List<Weather.Place> places) {
        found.removeAllViews();
        for (int i = 0; places != null && i < places.size(); i++) {
            Weather.Place place = places.get(i);
            View row = getLayoutInflater().inflate(R.layout.item_city, found, false);
            ((TextView) row.findViewById(R.id.name)).setText(place.name);
            ((TextView) row.findViewById(R.id.where)).setText(place.where());
            row.setOnClickListener(v -> {
                Weather.choose(this, place);
                done();
            });
            found.addView(row);
        }
        wearLaunchersType();
        focusFirst();
    }

    private void focusFirst() {
        if (!goToFirst || found.getChildCount() == 0) return;
        goToFirst = false;
        found.getChildAt(0).requestFocus();
    }

    private void leaveKeyboard() {
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(city.getWindowToken(), 0);
    }

    private void done() {
        setResult(RESULT_OK);
        finish();
    }

    /** The launcher's own typeface, so this screen looks like one of its own; the system's if it has none to lend. */
    private void wearLaunchersType() {
        String launcher = getCallingPackage();
        if (launcher == null) return;
        try {
            Context context = createPackageContext(launcher, 0);
            wear(findViewById(R.id.screen), context.getResources(), launcher);
        } catch (Exception notLent) {
            android.util.Log.i("HomeFeed", "No typeface from " + launcher);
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
