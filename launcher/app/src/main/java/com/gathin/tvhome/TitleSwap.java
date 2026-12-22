package com.gathin.tvhome;

import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** cool_glass: the big name over the dock. The old one leaves ahead of the move while the new one follows it in. */
final class TitleSwap {
    private final TextView title;
    /** The name that is leaving, drawn over the title's group, which it takes no room in. */
    private final TextView ghost;

    TitleSwap(TextView title) {
        this.title = title;
        ghost = new TextView(title.getContext());
        ghost.setTextSize(TypedValue.COMPLEX_UNIT_PX, title.getTextSize());
        ghost.setTypeface(title.getTypeface());
        ghost.setLetterSpacing(title.getLetterSpacing());
        ghost.setTextColor(title.getTextColors());
        ghost.setIncludeFontPadding(false);
        ghost.setSingleLine(true);
        ghost.setAlpha(0f);
        ((ViewGroup) title.getParent()).getOverlay().add(ghost);
    }

    /** @param side 1 when focus moved right, -1 when it moved left. */
    void to(CharSequence next, int side) {
        float dp = title.getResources().getDisplayMetrics().density;
        if (title.getWidth() > 0 && title.getAlpha() > 0.3f) {
            ghost.setText(title.getText());
            int any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
            ghost.measure(any, any);
            ghost.layout(title.getLeft(), title.getTop(), title.getLeft() + ghost.getMeasuredWidth(), title.getBottom());
            float at = title.getTranslationX();
            android.view.ViewPropertyAnimator out = Fluid.of(ghost, 170, Fluid.LEAVE);
            ghost.setAlpha(title.getAlpha());
            ghost.setTranslationX(at);
            out.alpha(0f).translationX(at - side * 34 * dp).start();
        }
        android.view.ViewPropertyAnimator in = Fluid.of(title, 520, Fluid.ARRIVE);
        title.setText(next);
        title.setAlpha(0f);
        title.setTranslationX(side * 56 * dp);
        in.alpha(1f).translationX(0f).setStartDelay(50).start();
    }

    /** The current name, in place. */
    void rest() {
        ghost.animate().cancel();
        ghost.setAlpha(0f);
        Fluid.settle(title);
    }
}
