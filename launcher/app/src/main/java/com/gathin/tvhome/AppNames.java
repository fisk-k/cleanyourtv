package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;

import java.util.function.Consumer;

/**
 * The names given to apps on the TV itself, from the menu of an app on Home or in the library. They win over a theme's
 * app_labels and over the app's own, and stay when another theme is pushed.
 */
final class AppNames {
    private static final String PREFS = "app_names";
    /** As long as Cards.cleanLabel lets a name be. */
    static final int LONGEST = 40;

    private AppNames() {
    }

    private static SharedPreferences names(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** What to call an app: the name given to it here, or {@code own}. */
    static String of(Context context, String pkg, String own) {
        String given = names(context).getString(pkg, null);
        return given == null ? own : Cards.cleanLabel(given, own);
    }

    /** A name as it was typed, without stray spaces and marks; empty when nothing is left of it. */
    static String tidy(String typed) {
        return Cards.cleanLabel(typed, "");
    }

    private static void set(Context context, String pkg, String name) {
        SharedPreferences.Editor editor = names(context).edit();
        if (name == null) editor.remove(pkg);
        else editor.putString(pkg, name);
        editor.apply();
    }

    /**
     * Asks for an app's name with the TV's keyboard.
     *
     * @param shown   the name it has now, which stays when nothing is typed, and {@code own} the app's own
     * @param renamed runs once it has another one
     */
    static void ask(Activity activity, String pkg, String shown, String own, Runnable renamed) {
        ask(activity, R.string.app_rename, shown, name -> {
            set(activity, pkg, name.equals(own) ? null : name);
            renamed.run();
        }, !names(activity).contains(pkg) ? null : () -> {
            set(activity, pkg, null);
            renamed.run();
        }, false);
    }

    /**
     * Asks for a name with the TV's keyboard.
     *
     * @param shown what it is called now, which stays when nothing is typed
     * @param given gets the name
     * @param own   puts the first name back; null when it has that one
     * @param fresh for something new: with nothing typed it is called {@code shown}
     */
    static void ask(Activity activity, int title, String shown, Consumer<String> given, Runnable own, boolean fresh) {
        float dp = activity.getResources().getDisplayMetrics().density;
        EditText field = new EditText(activity);
        // Not the name itself: with a TV's keyboard it would have to be deleted letter by letter first.
        field.setHint(shown);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(LONGEST)});
        field.setTextSize(20);
        field.setTextColor(Color.WHITE);
        field.setHintTextColor(0x80E3EEF7);
        field.setTypeface(UiFont.get(activity, R.string.font_medium));
        GradientDrawable glass = new GradientDrawable();
        glass.setCornerRadius(14 * dp);
        glass.setColor(Tone.of(0x24CFE6F7));
        glass.setStroke(Math.round(1.5f * dp), Tone.of(0xFFCFE6F7));
        field.setBackground(glass);
        int side = Math.round(16 * dp), high = Math.round(12 * dp);
        field.setPadding(side, high, side, high);
        FrameLayout around = new FrameLayout(activity);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Math.round(22 * dp), Math.round(14 * dp), Math.round(22 * dp), Math.round(6 * dp));
        around.addView(field, lp);

        Runnable keep = () -> {
            String name = tidy(field.getText().toString());
            if (!name.isEmpty()) given.accept(name);
            else if (fresh) given.accept(shown);
        };
        AlertDialog.Builder builder = new AlertDialog.Builder(activity).setTitle(title).setView(around)
                .setPositiveButton(R.string.app_rename_save, (d, which) -> keep.run())
                .setNegativeButton(android.R.string.cancel, null);
        if (own != null) builder.setNeutralButton(R.string.app_rename_own, (d, which) -> own.run());
        AlertDialog dialog = builder.create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        GlassDialog.dress(activity, dialog);
        field.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            dialog.dismiss();
            keep.run();
            return true;
        });
        field.requestFocus();
        // A TV does not open its keyboard by itself.
        InputMethodManager keyboard = activity.getSystemService(InputMethodManager.class);
        if (keyboard != null) field.postDelayed(() -> {
            if (dialog.isShowing()) keyboard.showSoftInput(field, 0);
        }, 300);
    }
}
