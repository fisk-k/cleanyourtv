package com.gathin.tvhome;

import android.app.Activity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * "Look": how Home is drawn, changed in a panel over Home itself, so that each choice is seen at once. What is chosen stays
 * on the TV, over the theme, like everything in Launcher settings.
 */
final class LookPanel {
    /** One thing that can look in several ways. */
    static final class Choice {
        private final int title;
        private final int[] names;
        private final IntConsumer use;
        private int at;

        /** @param use puts one of them on Home and keeps it */
        Choice(int title, int[] names, int at, IntConsumer use) {
            this.title = title;
            this.names = names;
            this.at = Math.max(0, at);
            this.use = use;
        }

        /** @param on whether it is on now; the first of its two ways */
        static Choice onOff(int title, boolean on, java.util.function.Consumer<Boolean> use) {
            return new Choice(title, new int[] {R.string.on, R.string.off}, on ? 0 : 1, at -> use.accept(at == 0));
        }
    }

    private LookPanel() {
    }

    /** The one {@code way} steps from {@code at}, round and round. */
    static int step(int at, int way, int count) {
        return Math.floorMod(at + way, count);
    }

    /** OK and Right go on to the next way, Left goes back. */
    static void fill(Activity home, LinearLayout rows, List<Choice> choices) {
        for (Choice choice : choices) {
            View row = home.getLayoutInflater().inflate(R.layout.item_input, rows, false);
            row.findViewById(R.id.icon).setVisibility(View.GONE);
            row.findViewById(R.id.dot).setVisibility(View.GONE);
            TextView title = row.findViewById(R.id.title);
            title.setText(choice.title);
            TextView value = row.findViewById(R.id.status);
            value.setTextSize(14);
            value.setTextColor(title.getTextColors());   // not the faint one of a status
            value.setAlpha(0.85f);
            IntConsumer go = way -> {
                if (way != 0) choice.use.accept(choice.at = step(choice.at, way, choice.names.length));
                String name = home.getString(choice.names[choice.at]);
                value.setText("\u2039  " + name + "  \u203A");
                row.setContentDescription(home.getString(choice.title) + ", " + name);
            };
            go.accept(0);
            row.setOnClickListener(v -> go.accept(1));
            row.setOnKeyListener((v, code, event) -> {
                if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
                if (event.getAction() == KeyEvent.ACTION_DOWN) go.accept(code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                return true;
            });
            rows.addView(row);
        }
    }
}
