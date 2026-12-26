package com.gathin.tvhome;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** When the launcher asks the updates add-on whether there is a new version. */
public class UpdatesTest {
    private static final long HOUR = 60 * 60_000L, NOW = 1_800_000_000_000L;

    @Test
    public void asksWhenTheAddOnIsToLookAgain() {
        assertTrue(Updates.due(NOW, 0, false));
        assertFalse(Updates.due(NOW, NOW + 22 * HOUR, false));
        assertTrue(Updates.due(NOW, NOW, false));
    }

    @Test
    public void aVersionThatWaitsIsAskedAboutEachTime() {
        assertTrue(Updates.due(NOW, NOW + 22 * HOUR, true));   // it may have been put in meanwhile
    }

    @Test
    public void aClockSetRightDoesNotSilenceItForYears() {
        assertTrue(Updates.due(NOW, NOW + 9000 * HOUR, false));
    }
}
