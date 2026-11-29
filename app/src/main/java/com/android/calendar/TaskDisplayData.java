package com.android.calendar;

/** Immutable task-specific data attached to a calendar display item, never to CalendarProvider. */
public final class TaskDisplayData {
    public final long id;
    public final boolean completed, inProgress, range, dueAllDay, countdown;
    public final Long due;

    public TaskDisplayData(long id, boolean completed, boolean inProgress, Long due,
            boolean range, boolean dueAllDay, boolean countdown) {
        this.id = id;
        this.completed = completed;
        this.inProgress = inProgress;
        this.due = due;
        this.range = range;
        this.dueAllDay = dueAllDay;
        this.countdown = countdown;
    }
}
