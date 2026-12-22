package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * fade_rows: the rows fade out as they scroll up under the clock, instead of being cut off at the grid's top
 * edge. It erases the top of the grid's own picture, so whatever is behind Home (a wallpaper, the sky) shows
 * through; the grid draws into a hardware layer for that ({@link #attach}), or the erasing would punch through
 * the whole window. Android's own requiresFadingEdge draws its fade in the wrong place with this grid's
 * clipChildren=false, so it is not used. The fade grows in over the first pixels of scrolling, so the dock at
 * rest is untouched.
 */
final class TopFade extends RecyclerView.ItemDecoration {

    private final float length;
    private final Paint paint = new Paint();
    private float shaderHeight = -1f;

    /** The same at the bottom, over a row that peeks in: with the dock at rest, and once scrolled. 0 leaves it out. */
    private final float restBottom, bottom;
    private final Paint bottomPaint = new Paint();
    private float bottomShader = -1f, bottomEdge = -1f;

    private TopFade(float length, float restBottom, float bottom) {
        this.length = length;
        this.restBottom = restBottom;
        this.bottom = bottom;
        bottomPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }

    static void attach(RecyclerView grid, float length, float restBottom, float bottom) {
        grid.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        grid.addItemDecoration(new TopFade(length, restBottom, bottom));
    }

    /** How tall the fade is after scrolling {@code scrolled} pixels: nothing at rest, then up to {@code length}. */
    static float height(int scrolled, float length) {
        return Math.max(0f, Math.min(length, scrolled));
    }

    @Override
    public void onDrawOver(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        int scrolled = parent.computeVerticalScrollOffset();
        if (bottom > 0f) {
            float shown = restBottom + (bottom - restBottom) * height(scrolled, bottom) / bottom;
            fadeBottom(c, parent, Math.min(shown, below(parent)));
        }
        float fade = height(scrolled, length);
        if (fade <= 0f) return;
        if (fade != shaderHeight) {
            paint.setShader(new LinearGradient(0f, 0f, 0f, fade, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP));
            shaderHeight = fade;
        }
        c.drawRect(0f, 0f, parent.getWidth(), fade, paint);
    }

    /** How far the rows still go on below the edge: the fade shrinks to nothing as the last one comes in. */
    private static float below(RecyclerView parent) {
        View last = parent.getChildAt(parent.getChildCount() - 1);
        if (last == null || parent.getAdapter() == null) return 0f;
        if (parent.getChildAdapterPosition(last) < parent.getAdapter().getItemCount() - 1) return Float.MAX_VALUE;
        return last.getBottom() - parent.getHeight();
    }

    private void fadeBottom(Canvas c, RecyclerView parent, float fade) {
        if (fade <= 0f) return;
        float edge = parent.getHeight();
        if (fade != bottomShader || edge != bottomEdge) {
            bottomPaint.setShader(new LinearGradient(0f, edge - fade, 0f, edge, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
            bottomShader = fade;
            bottomEdge = edge;
        }
        c.drawRect(0f, edge - fade, parent.getWidth(), edge, bottomPaint);
    }
}
