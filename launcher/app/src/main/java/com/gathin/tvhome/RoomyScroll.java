package com.gathin.tvhome;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.ScrollView;

/**
 * A ScrollView that stops a little beyond the row with focus, so that the edge of the group it belongs to is seen too.
 * That room is a ScrollView's fading edge; the fade itself is left out, as it would end in a line where the padding starts.
 */
public final class RoomyScroll extends ScrollView {
    public RoomyScroll(Context context, AttributeSet attrs) {
        super(context, attrs);
        setVerticalFadingEdgeEnabled(true);
    }

    @Override
    protected float getTopFadingEdgeStrength() {
        return 0f;
    }

    @Override
    protected float getBottomFadingEdgeStrength() {
        return 0f;
    }
}
