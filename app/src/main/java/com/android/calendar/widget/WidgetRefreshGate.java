package com.android.calendar.widget;

import java.util.HashSet;
import java.util.Set;

/** Process-local one-shot refresh reasons; data changes always invalidate older snapshots. */
final class WidgetRefreshGate {
    private long generation;
    private final Set<Integer> stateRequests = new HashSet<>();

    synchronized long generation() { return generation; }

    synchronized void invalidate() {
        generation++;
        stateRequests.clear();
    }

    synchronized void requestState(int widgetId) { stateRequests.add(widgetId); }

    synchronized boolean consumeState(int widgetId) { return stateRequests.remove(widgetId); }

    synchronized void forget(int widgetId) { stateRequests.remove(widgetId); }
}
