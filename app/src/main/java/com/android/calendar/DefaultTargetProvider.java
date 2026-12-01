package com.android.calendar;

import android.Manifest;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import java.util.Arrays;
import java.util.Objects;

/** Read-only access to the same defaults used by Etar's editors. */
public final class DefaultTargetProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        Context context = Objects.requireNonNull(getContext());
        if (selection != null || args != null || order != null
                || (projection != null && !Arrays.equals(projection, new String[]{"_id"})))
            throw new IllegalArgumentException("Only _id projection is supported");
        long id;
        if ("/calendar".equals(uri.getPath())) {
            context.enforceCallingOrSelfPermission(Manifest.permission.READ_CALENDAR, "Calendar permission required");
            id = DefaultTargets.calendar(context);
        } else if ("/tasklist".equals(uri.getPath())) {
            context.enforceCallingOrSelfPermission(context.getPackageName() + ".permission.READ_TASKS", "Task permission required");
            id = DefaultTargets.taskList(context);
        } else throw new IllegalArgumentException("Unknown default target");
        MatrixCursor result = new MatrixCursor(new String[]{"_id"});
        if (id > 0) result.addRow(new Object[]{id});
        result.setNotificationUri(context.getContentResolver(), uri);
        return result;
    }
    @Override public String getType(Uri uri) { return "vnd.android.cursor.item/vnd.etar.default-target"; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException("Read only"); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException("Read only"); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException("Read only"); }
}
