package com.android.calendar;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.Test;
import static org.junit.Assert.*;

public class ItemStateTest {
    private static long millis(String value) {
        return Instant.parse(value).toEpochMilli();
    }

    @Test public void timedTaskChangesStateAfterDueInstant() {
        long due = millis("2027-01-01T00:00:00Z");
        ZoneId zone = ZoneId.of("Asia/Tokyo");
        assertFalse(ItemState.isTaskOverdue(false, due, false, zone, due));
        assertTrue(ItemState.isTaskOverdue(false, due, false, zone, due + 1));
        assertFalse(ItemState.isTaskOverdue(true, due, false, zone, due + 1));
        assertEquals(ItemState.TASK_OVERDUE,
                ItemState.task(false, due, false, zone, due + 1));
    }

    @Test public void taskProgressIsDistinctFromOverdue() {
        long due = millis("2027-01-01T00:00:00Z");
        ZoneId zone = ZoneId.of("Asia/Tokyo");
        assertEquals(ItemState.TASK_PENDING, ItemState.task(false, false, null, false, zone, due));
        assertEquals(ItemState.TASK_ACTIVE, ItemState.task(false, true, null, false, zone, due));
        assertEquals(ItemState.TASK_ACTIVE, ItemState.task(false, true, due, false, zone, due));
        assertEquals(ItemState.TASK_OVERDUE, ItemState.task(false, true, due, false, zone, due + 1));
        assertEquals(ItemState.TASK_DONE, ItemState.task(true, true, due, false, zone, due + 1));
    }

    @Test public void undatedTodoHasOnlyCompletionStates() {
        assertEquals(ItemState.UNDATED_TASK_PENDING, ItemState.undatedTask(false));
        assertEquals(ItemState.UNDATED_TASK_DONE, ItemState.undatedTask(true));
        assertNotEquals(ItemState.TASK_PENDING, ItemState.undatedTask(false));
        assertNotEquals(ItemState.TASK_DONE, ItemState.undatedTask(true));
    }

    @Test public void allDayTaskUsesCalendarDateAcrossTimeZones() {
        long due = millis("2027-01-01T00:00:00Z");
        ZoneId tokyo = ZoneId.of("Asia/Tokyo");
        ZoneId phoenix = ZoneId.of("America/Phoenix");
        long now = millis("2027-01-01T15:00:00Z");
        assertTrue(ItemState.isTaskOverdue(false, due, true, tokyo, now));
        assertFalse(ItemState.isTaskOverdue(false, due, true, phoenix, now));
        assertFalse(ItemState.isTaskOverdue(true, due, true, tokyo, now));
    }
    @Test public void widgetSnapshotRoundTrips() {
        for (ItemState state : ItemState.values()) {
            assertEquals(state, ItemState.fromSnapshot(state.name()));
        }
        assertNull(ItemState.fromSnapshot(null));
        assertNull(ItemState.fromSnapshot("unknown"));
    }

    @org.junit.Test public void listTaskTransitionsSkipStaticItems() {
        org.junit.Assert.assertEquals(Long.MAX_VALUE, ItemState.nextTaskTransition(null, false, false, 100));
        org.junit.Assert.assertEquals(Long.MAX_VALUE, ItemState.nextTaskTransition(200L, true, false, 100));
        org.junit.Assert.assertEquals(Long.MAX_VALUE, ItemState.nextTaskTransition(200L, false, true, 100));
        org.junit.Assert.assertEquals(Long.MAX_VALUE, ItemState.nextTaskTransition(99L, false, false, 100));
        org.junit.Assert.assertEquals(101L, ItemState.nextTaskTransition(100L, false, false, 100));
        org.junit.Assert.assertEquals(201L, ItemState.nextTaskTransition(200L, false, false, 100));
    }

    @org.junit.Test public void midnightFollowsCalendarZoneAcrossDst() {
        long now = java.time.Instant.parse("2026-03-08T05:00:00Z").toEpochMilli();
        long expected = java.time.Instant.parse("2026-03-09T04:00:00Z").toEpochMilli();
        org.junit.Assert.assertEquals(expected, ItemState.nextMidnight(java.time.ZoneId.of("America/New_York"), now));
    }

}
