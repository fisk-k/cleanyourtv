package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** How a menu's rows close up when there is not room for all of it, over a dock tile on a 720p TV. */
public class MenuFitTest {

    @Test
    public void sevenRowsCloseUpJustEnough() {
        int each = CoolHome.rowHeight(56, 7, 34, 43);
        assertEquals(51, each);
        assertTrue(7 * (56 - each) >= 34);
    }

    @Test
    public void aMenuWithRoomStaysAsItIs() {
        assertEquals(56, CoolHome.rowHeight(56, 6, 0, 43));
    }

    @Test
    public void rowsNeverGetTooLowToRead() {
        assertEquals(43, CoolHome.rowHeight(56, 20, 600, 43));
        assertEquals(40, CoolHome.rowHeight(40, 20, 600, 43));   // lower already: left alone
    }
}
