package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LookPanelTest {
    @Test
    public void theChoicesGoRoundAndRound() {
        assertEquals(1, LookPanel.step(0, 1, 3));
        assertEquals(0, LookPanel.step(2, 1, 3));
        assertEquals(2, LookPanel.step(0, -1, 3));
        assertEquals(0, LookPanel.step(1, 1, 2));
    }

    @Test
    public void aThemeThatNamesNoKnownCornersKeepsTheDesigns() {
        assertEquals(1f, Extras.roundness("round"), 0f);
        assertEquals(1f, Extras.roundness("wavy"), 0f);
        assertEquals(1f, Extras.roundness(null), 0f);
        assertEquals(0.5f, Extras.roundness("soft"), 0f);
        assertEquals(0.14f, Extras.roundness("square"), 0f);
    }
}
