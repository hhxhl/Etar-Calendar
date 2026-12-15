package com.android.calendar.month;

import android.content.Context;
import android.database.Cursor;
import android.database.CursorWrapper;
import android.database.MatrixCursor;
import android.net.Uri;
import androidx.loader.content.CursorLoader;
import com.android.calendar.Event;
import com.android.calendar.Utils;
import com.android.calendar.tasks.TaskCalendarProjection;
import java.util.ArrayList;

/** Keep CursorLoader's provider observer and cache while building the entire month off the UI thread. */
final class MonthEventLoader extends CursorLoader {
    record Query(Uri uri, int firstDay, int lastDay, String selection) {}

    static final class Result extends CursorWrapper {
        final Query query;
        final ArrayList<Event> events = new ArrayList<>();

        Result(Cursor cursor, Query query) {
            super(cursor);
            this.query = query;
        }
    }

    private volatile Query current;

    MonthEventLoader(Context context, Query query, String sortOrder) {
        super(context, query.uri(), Event.EVENT_PROJECTION, query.selection(), null, sortOrder);
        current = query;
    }

    void setQuery(Query query) {
        if (current.equals(query)) return;
        setUri(query.uri());
        setSelection(query.selection());
        current = query;
        onContentChanged();
    }

    void setFilter(String selection) {
        Query range = current;
        setQuery(new Query(range.uri(), range.firstDay(), range.lastDay(), selection));
    }

    boolean isCurrent(Result result) {
        // A stopped loader can deliver its old cursor immediately on restart.
        return result.query == current;
    }

    @Override public Cursor loadInBackground() {
        Query query = current;
        Cursor cursor = null;
        if (Utils.isCalendarPermissionGranted(getContext(), false)) {
            try {
                cursor = super.loadInBackground();
            } catch (SecurityException denied) {
                if (Utils.isCalendarPermissionGranted(getContext(), false)) throw denied;
            }
        }
        // Local tasks remain available without calendar permission.
        if (cursor == null) cursor = new MatrixCursor(Event.EVENT_PROJECTION, 0);
        Result result = new Result(cursor, query);
        try {
            if (isCurrent(result) && !isLoadInBackgroundCanceled()) {
                Event.buildEventsFromCursor(result.events, cursor, getContext(),
                        query.firstDay(), query.lastDay());
                TaskCalendarProjection.append(getContext(), result.events,
                        query.firstDay(), query.lastDay());
            }
            return result;
        } catch (RuntimeException | Error failure) {
            result.close();
            throw failure;
        }
    }
}
