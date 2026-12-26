package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/** The system's dialog in the launcher's own type, with buttons that light up like every other row. */
final class GlassDialog {
    private GlassDialog() {
    }

    static void dress(android.app.Activity activity, AlertDialog dialog) {
        Context context = dialog.getContext();
        dialog.getWindow().setBackgroundDrawable(LiquidGlass.window(dialog.getWindow().getDecorView(),
                20 * context.getResources().getDisplayMetrics().density).behind(activity.getWindow(), true));
        Typeface medium = UiFont.get(context, R.string.font_medium);
        View title = dialog.findViewById(context.getResources().getIdentifier("alertTitle", "id", "android"));
        if (title instanceof TextView) ((TextView) title).setTypeface(medium);
        View message = dialog.findViewById(android.R.id.message);
        if (message instanceof TextView) {
            ((TextView) message).setTypeface(UiFont.get(context, R.string.font_regular));
            ((TextView) message).setLineSpacing(0, 1.15f);
        }
        float dp = context.getResources().getDisplayMetrics().density;
        for (int which : new int[] {DialogInterface.BUTTON_POSITIVE, DialogInterface.BUTTON_NEGATIVE, DialogInterface.BUTTON_NEUTRAL}) {
            Button button = dialog.getButton(which);
            if (button == null) continue;
            button.setTypeface(medium);
            button.setAllCaps(false);
            button.setTextSize(16);
            button.setLetterSpacing(0);
            button.setTextColor(context.getColorStateList(R.color.quick_ink));
            button.setBackgroundResource(R.drawable.settings_nav_bg);
            Tone.wash(button);
            button.setDefaultFocusHighlightEnabled(false);
            button.setStateListAnimator(null);
            button.setPadding(Math.round(18 * dp), 0, Math.round(18 * dp), 0);
        }
    }
}
