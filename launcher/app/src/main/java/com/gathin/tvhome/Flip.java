package com.gathin.tvhome;

import android.view.View;
import android.view.ViewTreeObserver;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.recyclerview.widget.RecyclerView;

import java.util.HashMap;
import java.util.Map;

/** Slides a grid's tiles from where they were to where a change of the list puts them. */
final class Flip {
    private Flip() {
    }

    static void around(RecyclerView grid, Runnable change) {
        Map<Long, float[]> before = new HashMap<>();
        for (int i = 0; i < grid.getChildCount(); i++) {
            View item = grid.getChildAt(i);
            before.put(grid.getChildViewHolder(item).getItemId(),
                    new float[] {item.getLeft() + item.getTranslationX(), item.getTop() + item.getTranslationY()});
        }
        change.run();
        grid.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            int frames;

            @Override
            public boolean onPreDraw() {
                if ((grid.hasPendingAdapterUpdates() || grid.isLayoutRequested()) && ++frames < 10) return true;
                grid.getViewTreeObserver().removeOnPreDrawListener(this);
                for (int i = 0; i < grid.getChildCount(); i++) {
                    View item = grid.getChildAt(i);
                    float[] from = before.get(grid.getChildViewHolder(item).getItemId());
                    if (from == null) continue;
                    slide(item, R.id.spring_x, DynamicAnimation.TRANSLATION_X, from[0] - item.getLeft());
                    slide(item, R.id.spring_y, DynamicAnimation.TRANSLATION_Y, from[1] - item.getTop());
                }
                return true;
            }
        });
    }

    /** The glass highlight's own spring, so a tile that is carried and its glass travel as one. */
    private static void slide(View item, int key, DynamicAnimation.ViewProperty property, float from) {
        if (from == 0f && property.getValue(item) == 0f) return;
        androidx.dynamicanimation.animation.SpringAnimation spring = Fluid.spring(item, key, property, 320f, 0.76f);
        property.setValue(item, from);
        spring.animateToFinalPosition(0f);
    }

    /** A tile that leaves the screen half way is reused elsewhere: it must not take the rest of the slide along. */
    static void stop(View item) {
        for (int key : new int[] {R.id.spring_x, R.id.spring_y}) {
            Object spring = item.getTag(key);
            if (spring != null) ((androidx.dynamicanimation.animation.SpringAnimation) spring).cancel();
        }
        item.setTranslationX(0f);
        item.setTranslationY(0f);
    }
}
