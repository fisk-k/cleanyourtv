package com.gathin.tvhome;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * How things move with cool_glass. What follows the remote is on springs, which keep their speed when the target changes
 * half way; what comes and goes by itself uses the two curves. Nothing here runs once it has arrived.
 */
final class Fluid {
    /** Fast at once and a long, soft arrival. */
    static final Interpolator ARRIVE = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    /** Picks up speed on its way out. */
    static final Interpolator LEAVE = new PathInterpolator(0.4f, 0f, 1f, 1f);

    private Fluid() {
    }

    /**
     * The view's animator from a clean start: a ViewPropertyAnimator keeps the delay, the curve and the end action of
     * whoever used it last.
     */
    static ViewPropertyAnimator of(View view, int ms, Interpolator curve) {
        view.animate().cancel();
        return view.animate().setStartDelay(0).setDuration(ms).setInterpolator(curve).withEndAction(null);
    }

    /** Comes in from {@code dx}, {@code dy} away, after {@code delay}. */
    static void enter(View view, float dx, float dy, int delay) {
        ViewPropertyAnimator in = of(view, 460, ARRIVE);
        view.forceHasOverlappingRendering(false);   // fade each thing drawn, not a buffer with all of them
        view.setAlpha(0f);
        view.setTranslationX(dx);
        view.setTranslationY(dy);
        in.alpha(1f).translationX(0f).translationY(0f).setStartDelay(delay).start();
    }

    /** The visible children come in one after another; past the eighth they come together. */
    static void cascade(ViewGroup parent, float dx, float dy, int delay, int step) {
        int turn = 0;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) continue;
            enter(child, dx, dy, delay + step * Math.min(turn++, 8));
        }
    }

    /** Ends a cascade where it was going, for a screen that is needed at rest right now. */
    static void settle(View view) {
        view.animate().cancel();
        view.setAlpha(1f);
        view.setTranslationX(0f);
        view.setTranslationY(0f);
    }

    /** A spring on one property, kept in {@code key} on the view so a new target takes over the one still moving. */
    static SpringAnimation spring(View view, int key, DynamicAnimation.ViewProperty property, float stiffness, float damping) {
        SpringAnimation spring = (SpringAnimation) view.getTag(key);
        if (spring == null) {
            spring = new SpringAnimation(view, property);
            view.setTag(key, spring);
        }
        spring.setSpring(new SpringForce(spring.getSpring() == null ? 0 : spring.getSpring().getFinalPosition())
                .setStiffness(stiffness).setDampingRatio(damping));
        return spring;
    }

    static float mix(float from, float to, float t) {
        return from + (to - from) * t;
    }

    static float unit(float t) {
        return Math.max(0f, Math.min(1f, t));
    }
}
