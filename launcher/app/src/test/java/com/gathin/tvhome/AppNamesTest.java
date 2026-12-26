package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Plain JVM tests for the names given to apps on the TV. */
public class AppNamesTest {
    @Test
    public void aTypedNameIsKeptTidy() {
        assertEquals("Cine", AppNames.tidy("  Cine  "));
        assertEquals("Mi cine", AppNames.tidy("Mi \n  cine"));
        assertEquals("no direction marks", "Cine", AppNames.tidy("\u202ECine"));
        assertEquals(AppNames.LONGEST, AppNames.tidy(new String(new char[60]).replace('\0', 'x')).length());
    }

    @Test
    public void nothingTypedIsNoName() {
        assertEquals("", AppNames.tidy(""));
        assertEquals("", AppNames.tidy("   "));
        assertEquals("", AppNames.tidy(null));
    }
}
