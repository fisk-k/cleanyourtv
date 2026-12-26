package com.gathin.tvhome;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * One Home tile with cool_glass. A single spring takes it from rest to focus and back, so a quick trip through the grid
 * never cuts a zoom short; a second one lets the artwork inside lag behind the direction focus came from, which gives
 * the tile some depth; and once focus stays, a band of light crosses it.
 */
final class TileMotion {
    static final float ZOOM = 0.12f;
    /** How much larger the artwork gets inside its tile: the room it has to lag in. */
    private static final float ART_ZOOM = 0.06f;
    private static final int SHEEN_DELAY = 260, SHEEN_MS = 950;
    /**
     * tile_tilt: how far the tile would turn if its zoom were there before the lag had begun to fade. The two cross about
     * half way, so what is seen is half of this, in degrees.
     */
    private static final float TILT = 14f;

    private final AppAdapter.Holder tile;
    private final AppAdapter.TileListener turns;
    private final View sheen;
    private final float dp;
    private float focus;
    private float lagX, lagY, lag;
    private final SpringAnimation zoom = spring("focus", 0.002f, new Value() {
        @Override public float get() { return focus; }
        @Override public void set(float value) {
            focus = value;
            apply();
        }
    });
    private final SpringAnimation follow = spring("lag", 0.01f, new Value() {
        @Override public float get() { return lag; }
        @Override public void set(float value) {
            lag = value;
            applyLag();
        }
    });

    private interface Value {
        float get();
        void set(float value);
    }

    private SpringAnimation spring(String name, float smallest, Value value) {
        SpringAnimation spring = new SpringAnimation(this, new FloatPropertyCompat<TileMotion>(name) {
            @Override public float getValue(TileMotion m) { return value.get(); }
            @Override public void setValue(TileMotion m, float to) { value.set(to); }
        });
        spring.setMinimumVisibleChange(smallest);
        spring.setSpring(new SpringForce(0f));
        return spring;
    }

    /** @param turns told of the tile's tilt; null when it does not tilt */
    TileMotion(AppAdapter.Holder tile, AppAdapter.TileListener turns) {
        this.tile = tile;
        this.turns = turns;
        dp = tile.card.getResources().getDisplayMetrics().density;
        sheen = new View(tile.card.getContext());
        sheen.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[] {0x00FFFFFF, 0x12FFFFFF, 0x4DFFFFFF, 0x12FFFFFF, 0x00FFFFFF}));
        sheen.setRotation(20f);
        sheen.setAlpha(0f);
        ViewGroup card = (ViewGroup) tile.card;
        card.addView(sheen, new FrameLayout.LayoutParams(Math.round(76 * dp), Math.round(220 * dp), Gravity.CENTER));
    }

    /** @param dx which way focus moved to get here, -1, 0 or 1, and {@code dy} the same for rows. */
    void focus(boolean on, int dx, int dy) {
        zoom.getSpring().setStiffness(on ? 360f : 300f).setDampingRatio(on && tile.overshoot ? 0.66f : 1f);
        zoom.animateToFinalPosition(on ? 1f : 0f);
        sheen.animate().cancel();
        sheen.setAlpha(0f);
        if (!on) return;
        // The highlight comes from another tile, maybe still turned as that one was.
        if (turns != null) turns.onTileTilt(tile.card, tile.card.getRotationX(), tile.card.getRotationY());
        if (dx != 0 || dy != 0) {
            lagX = -dx;
            lagY = -dy;
            follow.cancel();
            lag = 1f;
            applyLag();
            follow.getSpring().setStiffness(110f).setDampingRatio(0.72f);
            follow.animateToFinalPosition(0f);
        }
        float reach = tile.card.getWidth() / 2f + 80 * dp;
        if (reach <= 80 * dp) return;
        sheen.setTranslationX(-reach);
        sheen.animate().translationX(reach).setStartDelay(SHEEN_DELAY).setDuration(SHEEN_MS)
                .setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
                .withStartAction(() -> sheen.setAlpha(1f)).withEndAction(() -> sheen.setAlpha(0f)).start();
    }

    /** The OK button: a push into the glass that the same spring takes back. */
    void press() {
        zoom.setStartVelocity(-16f);
        zoom.animateToFinalPosition(tile.card.isFocused() ? 1f : 0f);
    }

    /** Straight to rest or to focus, for a tile that has just been given another app. */
    void jump(boolean focused) {
        zoom.cancel();
        follow.cancel();
        sheen.animate().cancel();
        sheen.setAlpha(0f);
        focus = focused ? 1f : 0f;
        lag = 0f;
        apply();
        applyLag();
    }

    private void apply() {
        float seen = Fluid.unit(focus), scale = 1f + ZOOM * focus;
        tile.card.setScaleX(scale);
        tile.card.setScaleY(scale);
        tile.card.setTranslationY(tile.inDock ? 0f : -4f * dp * focus);
        tile.card.setTranslationZ(8f * dp * seen);
        float art = 1f + ART_ZOOM * seen;
        tile.banner.setScaleX(art);
        tile.banner.setScaleY(art);
        tile.name.setAlpha(Fluid.mix(tile.restNameAlpha, 1f, seen));
        tile.name.setTranslationY(Fluid.mix(-6f, 4f, seen) * dp);
        tilt();
    }

    /** The side focus moves towards goes back first, as if the tile had been pushed there, and then settles flat. */
    private void tilt() {
        if (turns == null) return;
        float most = TILT * lag * Fluid.unit(focus), aboutX = lagY * most, aboutY = -lagX * most;
        if (tile.card.getRotationX() == aboutX && tile.card.getRotationY() == aboutY) return;
        tile.card.setRotationX(aboutX);
        tile.card.setRotationY(aboutY);
        turns.onTileTilt(tile.card, aboutX, aboutY);
    }

    /** Within what ART_ZOOM hides past the tile's edges, so no gap opens beside the artwork. */
    private void applyLag() {
        float room = ART_ZOOM / 2 * Fluid.unit(focus);
        float x = lagX * lag * tile.card.getWidth() * room, y = lagY * lag * tile.card.getHeight() * room;
        tile.banner.setTranslationX(x);
        tile.banner.setTranslationY(y);
        tile.icon.setTranslationX(x * 1.6f);
        tile.icon.setTranslationY(y * 1.6f);
        tilt();
    }
}
