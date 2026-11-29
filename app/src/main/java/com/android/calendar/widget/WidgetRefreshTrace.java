package com.android.calendar.widget;

import android.util.Log;

/** Opt-in diagnostics; never logs event or task contents. */
final class WidgetRefreshTrace {
    private static final String TAG = "EtarWidgetTrace";

    private WidgetRefreshTrace() {}

    static void log(String message) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, message);
    }
}
