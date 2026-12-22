package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SleepTimerTest {
    @Test
    public void eachPressIsTheNextChoiceAndTheLastGoesBackToOff() {
        int[] expected = {15, 30, 60, 90, 120, 0, 15};
        int minutes = 0;
        for (int choice : expected) {
            minutes = SleepTimer.next(minutes);
            assertEquals(choice, minutes);
        }
    }

    @Test
    public void minutesLeftRoundUpAndNeverReadZeroWhileRunning() {
        long minute = SleepTimer.MINUTE_MS;
        assertEquals(15, SleepTimer.minutesLeft(15 * minute, 0));
        assertEquals(15, SleepTimer.minutesLeft(15 * minute, 1));
        assertEquals(14, SleepTimer.minutesLeft(15 * minute, minute));
        assertEquals(1, SleepTimer.minutesLeft(15 * minute, 15 * minute));
    }
}
