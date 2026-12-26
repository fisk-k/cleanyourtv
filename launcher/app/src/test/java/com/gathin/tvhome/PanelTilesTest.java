package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import android.view.KeyEvent;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

/** Plain JVM tests for the order of the quick panel's buttons. */
public class PanelTilesTest {
    private static final Set<String> KNOWN = new HashSet<>(Arrays.asList("saver", "wifi", "inputs", "timer", "access", "bt", "off", "next", "recent"));
    private static final int LEFT = KeyEvent.KEYCODE_DPAD_LEFT, RIGHT = KeyEvent.KEYCODE_DPAD_RIGHT, UP = KeyEvent.KEYCODE_DPAD_UP,
            DOWN = KeyEvent.KEYCODE_DPAD_DOWN;

    @Test
    public void theSavedOrderIsKept() {
        assertEquals(Arrays.asList("off", "wifi", "next"), PanelTiles.parse("off,wifi,next", KNOWN));
        assertEquals(PanelTiles.USUAL, PanelTiles.parse(null, KNOWN));
        assertEquals(PanelTiles.USUAL, PanelTiles.parse("", KNOWN));
    }

    @Test
    public void whatCannotBeThereIsLeftOut() {
        assertEquals("one that is not known, and one twice", Arrays.asList("off", "wifi"), PanelTiles.parse("off,camera,wifi,off", KNOWN));
        assertEquals("too little left to be a panel", PanelTiles.USUAL, PanelTiles.parse("camera,wifi", KNOWN));
        assertEquals(PanelTiles.MOST, PanelTiles.parse("saver,wifi,inputs,timer,access,bt,off,next,recent", KNOWN).size());
    }

    @Test
    public void theArrowsGoRoundTwoToARow() {
        // 0 1
        // 2 3
        // 4
        assertEquals(1, PanelTiles.target(0, RIGHT, 5));
        assertEquals(1, PanelTiles.target(1, RIGHT, 5));
        assertEquals(0, PanelTiles.target(1, LEFT, 5));
        assertEquals(0, PanelTiles.target(0, LEFT, 5));
        assertEquals(2, PanelTiles.target(0, DOWN, 5));
        assertEquals(1, PanelTiles.target(3, UP, 5));
        assertEquals(0, PanelTiles.target(0, UP, 5));
        assertEquals("the lone one of the last row", 4, PanelTiles.target(3, DOWN, 5));
        assertEquals(4, PanelTiles.target(2, DOWN, 5));
        assertEquals("nothing beside it", 4, PanelTiles.target(4, RIGHT, 5));
        assertEquals(4, PanelTiles.target(4, DOWN, 5));
        assertEquals(5, PanelTiles.target(5, DOWN, 6));
        assertEquals("no arrow", 2, PanelTiles.target(2, KeyEvent.KEYCODE_MENU, 5));
    }

    @Test
    public void movingChangesPlacesWithTheOtherOnly() {
        List<String> order = Arrays.asList("a", "b", "c", "d");
        assertEquals(Arrays.asList("c", "b", "a", "d"), PanelTiles.moved(order, 0, 2));
        assertEquals("the order it came from is as it was", Arrays.asList("a", "b", "c", "d"), order);
    }
}
