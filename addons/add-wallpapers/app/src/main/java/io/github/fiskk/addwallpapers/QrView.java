package io.github.fiskk.addwallpapers;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** A QR code with its four-module margin, on whole pixels so every module is as sharp as the screen. */
public final class QrView extends View {
    private static final int MARGIN = 4;
    private static final int LIGHT = 0xFFF0FAFF;
    private static final int DARK = 0xFF0C1725;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean[][] modules;

    public QrView(Context context, AttributeSet attributes) {
        super(context, attributes);
    }

    void show(String text) {
        modules = Qr.encode(text);
        setContentDescription(text);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float corner = 26 * getResources().getDisplayMetrics().density;
        paint.setColor(LIGHT);
        canvas.drawRoundRect(0, 0, getWidth(), getHeight(), corner, corner, paint);
        if (modules == null) return;
        int across = modules.length + 2 * MARGIN;
        int size = Math.max(1, Math.min(getWidth(), getHeight()) / across);
        int left = (getWidth() - size * modules.length) / 2, top = (getHeight() - size * modules.length) / 2;
        paint.setColor(DARK);
        paint.setAntiAlias(false);
        for (int y = 0; y < modules.length; y++) {
            for (int x = 0; x < modules.length; x++) {
                if (modules[y][x]) canvas.drawRect(left + x * size, top + y * size, left + (x + 1) * size, top + (y + 1) * size, paint);
            }
        }
        paint.setAntiAlias(true);
    }
}
