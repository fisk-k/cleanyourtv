package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class PhoneRemoteTest {
    @Test
    public void everyButtonIsAnActionOfItsOwn() {
        Set<Integer> actions = new HashSet<>();
        String[] buttons = {"up", "down", "left", "right", "ok", "back", "home", "off"};
        for (String button : buttons) {
            assertNotEquals(button, 0, PhoneRemote.action(button));
            actions.add(PhoneRemote.action(button));
        }
        assertEquals(buttons.length, actions.size());
    }

    @Test
    public void whatIsNoButtonDoesNothing() {
        for (String other : new String[] {"", "UP", "restart", "louder"}) assertEquals(0, PhoneRemote.action(other));
    }
}
