package com.android.calendar;

import android.content.Context;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Typed presentation states, independent of stored titles and synchronization status. */
public enum ItemState {
    EVENT_FUTURE, EVENT_ACTIVE, EVENT_PAST,
    TASK_PENDING, TASK_ACTIVE, TASK_DONE, TASK_OVERDUE,
    UNDATED_TASK_PENDING, UNDATED_TASK_DONE;

    /** Decode the value of the internal widget snapshot column. */
    public static ItemState fromSnapshot(String value) {
        if (value == null) return null;
        try {
            return valueOf(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static long localBoundary(long utc, boolean allDay, ZoneId zone) {
        return allDay ? Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
                .atStartOfDay(zone).toInstant().toEpochMilli() : utc;
    }

    public static ItemState event(long start, long end, boolean allDay, ZoneId zone, long now) {
        long first = localBoundary(start, allDay, zone);
        long last = localBoundary(end, allDay, zone);
        return now < first ? EVENT_FUTURE : now < last ? EVENT_ACTIVE : EVENT_PAST;
    }

    public static ItemState task(boolean done, long due, boolean allDay, ZoneId zone, long now) {
        return task(done, false, due, allDay, zone, now);
    }

    /** Undated tasks have only two presentation states, regardless of synchronized IN-PROCESS. */
    public static ItemState undatedTask(boolean done) {
        return done ? UNDATED_TASK_DONE : UNDATED_TASK_PENDING;
    }

    /** A synchronized IN-PROCESS dated task remains active until completed or overdue. */
    public static ItemState task(boolean done, boolean inProgress, Long due, boolean allDay, ZoneId zone, long now) {
        if (done) return TASK_DONE;
        if (due != null && isTaskOverdue(false, due, allDay, zone, now)) return TASK_OVERDUE;
        return inProgress ? TASK_ACTIVE : TASK_PENDING;
    }

    /** All-day due values are UTC calendar dates, not local instants. */
    public static boolean isTaskOverdue(boolean done, long due, boolean allDay, ZoneId zone, long now) {
        if (done) return false;
        return allDay ? EventCountdown.targetDate(due, true, zone)
                .isBefore(EventCountdown.targetDate(now, false, zone)) : due < now;
    }

    /** Next transition for a timed item; all-day changes are handled at midnight. */
    public static long nextTimedTransition(long start, long end, boolean task, boolean done, long now) {
        if (task) return !done && start >= now && start < Long.MAX_VALUE
                ? start + 1 : Long.MAX_VALUE;
        if (start > now) return start;
        return end > now ? end : Long.MAX_VALUE;
    }

    /** Date labels and all-day states change at calendar-local midnight, including DST days. */
    public static long nextMidnight(ZoneId zone, long now) {
        return Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
                .atStartOfDay(zone).toInstant().toEpochMilli();
    }

    /** Undated, completed and date-only tasks require no timed transition. */
    public static long nextTaskTransition(Long due, boolean allDay, boolean done, long now) {
        return due == null || allDay ? Long.MAX_VALUE
                : nextTimedTransition(due, due, true, done, now);
    }

    public static ItemState forEvent(Context context, Event event, long now) {
        ZoneId zone = ZoneId.of(Utils.getTimeZone(context, null));
        TaskDisplayData data = event.getTaskData();
        return data != null
                ? task(data.completed, data.inProgress, data.due, data.dueAllDay, zone, now)
                : event(event.startMillis, event.endMillis, event.allDay, zone, now);
    }
}
