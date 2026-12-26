package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ShelfTest {
    /** Five frames of 176 with 14 between them, seen through a window of two. */
    private static final int[] STARTS = {0, 190, 380, 570, 760}, WIDTHS = {176, 176, 176, 176, 176};
    private static final int ROOM = 366;

    @Test
    public void theRowMovesOnlyWhenTheCardWithFocusWouldBeCut() {
        assertEquals(0, Shelf.first(STARTS, WIDTHS, ROOM, 0, 0));
        assertEquals(0, Shelf.first(STARTS, WIDTHS, ROOM, 0, 1));
        assertEquals(1, Shelf.first(STARTS, WIDTHS, ROOM, 0, 2));
        assertEquals(3, Shelf.first(STARTS, WIDTHS, ROOM, 2, 4));
    }

    @Test
    public void goingBackItMovesWhenFocusReachesItsBeginning() {
        assertEquals("still in sight", 3, Shelf.first(STARTS, WIDTHS, ROOM, 3, 4));
        assertEquals(3, Shelf.first(STARTS, WIDTHS, ROOM, 3, 3));
        assertEquals(2, Shelf.first(STARTS, WIDTHS, ROOM, 3, 2));
    }

    @Test
    public void postersAndFramesShareARow() {
        int[] starts = {0, 80, 160, 350}, widths = {66, 66, 176, 66};
        assertEquals(0, Shelf.first(starts, widths, 340, 0, 2));
        assertEquals("one poster makes room for the next", 1, Shelf.first(starts, widths, 340, 0, 3));
    }

    @Test
    public void aCardWiderThanTheWindowBeginsIt() {
        assertEquals(1, Shelf.first(new int[] {0, 80}, new int[] {66, 400}, 340, 0, 1));
    }
}
