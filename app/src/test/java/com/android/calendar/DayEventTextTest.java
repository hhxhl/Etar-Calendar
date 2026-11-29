package com.android.calendar;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class DayEventTextTest {
    @Test public void preservesExistingTextNormalization() {
        assertEquals("a,b c", DayEventText.sanitize("a\n,b\nc", 500));
        assertEquals("a,b", DayEventText.sanitize("a\t,b", 500));
        assertEquals("a\tb", DayEventText.sanitize("a\tb", 500));
    }

    @Test public void limitsTitleLengthBeforeRendering() {
        assertEquals("abc", DayEventText.sanitize("abcdef", 3));
        assertEquals("", DayEventText.sanitize("abc", 0));
        assertEquals("", DayEventText.sanitize("abc", -1));
    }
}
