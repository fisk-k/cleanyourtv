package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class RowSnapTest {
    @Test public void theRowAboveTheFocusedOneStaysWhole() {
        RowSnap snap = new RowSnap(6, 146, 12, 84);
        assertEquals(0, snap.firstRow(1, 400));
        assertEquals(1, snap.firstRow(2, 400));
        assertEquals(2, snap.firstRow(3, 400));
    }

    @Test public void theEndStopsWhereTheRestFits() {
        // Dock, two rows and the library: 146 + 146 + 84 fit under each other from the first grid row.
        RowSnap snap = new RowSnap(3, 146, 12, 84);
        assertEquals(1, snap.lastStop(400));
        assertEquals(1, snap.firstRow(2, 400));
        assertEquals(1, snap.firstRow(3, 400));
        assertEquals(400 - (146 + 146 + 84), snap.bottomPadding(400, 8));
    }

    @Test public void fewAppsNeverScrollPastTheDock() {
        RowSnap snap = new RowSnap(1, 146, 12, 84);
        assertEquals(0, snap.firstRow(1, 400));
        assertEquals(400 - (146 + 12 + 84), snap.bottomPadding(400, 8));
    }

    @Test public void paddingKeepsItsMinimum() {
        for (int rows = 1; rows < 12; rows++) {
            assertTrue(new RowSnap(rows, 100, 12, 0).bottomPadding(405, 8) >= 8);
        }
    }
}
