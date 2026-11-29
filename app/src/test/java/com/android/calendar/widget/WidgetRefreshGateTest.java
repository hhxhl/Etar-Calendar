package com.android.calendar.widget;

import org.junit.Test;
import static org.junit.Assert.*;

public class WidgetRefreshGateTest {
    @Test public void stateRequestsAreOneShotAndWidgetSpecific() {
        WidgetRefreshGate gate = new WidgetRefreshGate();
        gate.requestState(11);
        gate.requestState(11);
        assertFalse(gate.consumeState(12));
        assertTrue(gate.consumeState(11));
        assertFalse(gate.consumeState(11));
        assertEquals(0L, gate.generation());
    }

    @Test public void dataChangesInvalidatePendingStateRequestsAndSnapshots() {
        WidgetRefreshGate gate = new WidgetRefreshGate();
        long old = gate.generation();
        gate.requestState(11);
        gate.requestState(12);
        gate.invalidate();
        assertNotEquals(old, gate.generation());
        assertFalse(gate.consumeState(11));
        assertFalse(gate.consumeState(12));
        gate.requestState(12);
        assertTrue(gate.consumeState(12));
    }

    @Test public void deletingWidgetDiscardsItsPendingRequestOnly() {
        WidgetRefreshGate gate = new WidgetRefreshGate();
        gate.requestState(11);
        gate.requestState(12);
        gate.forget(11);
        assertFalse(gate.consumeState(11));
        assertTrue(gate.consumeState(12));
    }
}
