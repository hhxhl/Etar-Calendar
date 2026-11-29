package com.android.calendar.tasks;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/** Owns the task database schema, including the OpenTasks synchronization contract. */
final class TaskDatabase extends SQLiteOpenHelper {
    TaskDatabase(Context context) {
        super(context, "tasks.db", null, 1);
    }

    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }
    @Override public void onCreate(SQLiteDatabase db) {
        createTables(db);
        createIndexes(db);
        db.execSQL("INSERT INTO tasklists(_id,list_name) VALUES(1,'')");
    }

    private static void createTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasklists (_id INTEGER PRIMARY KEY AUTOINCREMENT, account_name TEXT NOT NULL DEFAULT 'Local', account_type TEXT NOT NULL DEFAULT 'org.dmfs.account.LOCAL', list_name TEXT NOT NULL, list_color INTEGER NOT NULL DEFAULT 0, visible INTEGER NOT NULL DEFAULT 1, sync_enabled INTEGER NOT NULL DEFAULT 0, _sync_id TEXT, sync_version TEXT, sync1 TEXT, list_owner TEXT, list_access_level INTEGER NOT NULL DEFAULT 700)");
        db.execSQL("CREATE TABLE tasks (_id INTEGER PRIMARY KEY AUTOINCREMENT, list_id INTEGER NOT NULL REFERENCES tasklists(_id) ON DELETE CASCADE, _uid TEXT NOT NULL, _sync_id TEXT, sync_version INTEGER, sync1 TEXT, sync2 INTEGER NOT NULL DEFAULT 0, original_instance_id INTEGER, original_instance_sync_id TEXT, original_instance_time INTEGER, original_instance_allday INTEGER, _dirty INTEGER NOT NULL DEFAULT 1, _deleted INTEGER NOT NULL DEFAULT 0, title TEXT, description TEXT, location TEXT, geo TEXT, organizer TEXT, class INTEGER, duration TEXT, rdate TEXT, exdate TEXT, parent_id INTEGER, completed_is_allday INTEGER NOT NULL DEFAULT 0, due INTEGER, dtstart INTEGER, is_allday INTEGER NOT NULL DEFAULT 0, tz TEXT, status INTEGER NOT NULL DEFAULT 0, completed INTEGER, percent_complete INTEGER DEFAULT 0, priority INTEGER NOT NULL DEFAULT 0, rrule TEXT, created INTEGER, last_modified INTEGER, alarm_fired INTEGER, repeat_minute INTEGER, task_color INTEGER, url TEXT, show_countdown INTEGER NOT NULL DEFAULT 0, recurrence_anchor INTEGER, alarm_at INTEGER, UNIQUE(list_id,_uid))");
        db.execSQL("CREATE TABLE properties (property_id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL REFERENCES tasks(_id) ON DELETE CASCADE, mimetype TEXT NOT NULL, data0, data1, data2, data3, data4, data5, data6, data7, data8, data9, data10, data11, data12, data13, data14, data15)");
    }

    private static void createIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX task_due ON tasks(status, _deleted, due)");
        db.execSQL("CREATE INDEX task_list ON tasks(list_id)");
        db.execSQL("CREATE UNIQUE INDEX task_remote_id ON tasks(list_id,_sync_id) WHERE _sync_id IS NOT NULL");
        db.execSQL("CREATE INDEX task_alarm ON tasks(status, _deleted, alarm_at)");
        db.execSQL("CREATE INDEX property_task ON properties(task_id)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Unsupported task database version: " + oldVersion);
    }
}
