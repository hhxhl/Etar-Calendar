package com.android.calendar.tasks

import android.content.Context
import android.database.Cursor
import ws.xsoh.etar.R

/** Reads only the requested local list, including hidden and completed tasks. */
internal object TaskListExporter {
    fun export(context: Context, listId: Long): String {
        val store = TaskStore.get(context)
        val list = requireNotNull(store.findList(listId))
        require(list.isLocal())
        val entries = mutableListOf<TaskIcalWriter.Entry>()
        // One query for the task snapshot and its primary reminder, no per-task queries.
        store.queryLocalListForExport(listId).use { cursor ->
            while (cursor.moveToNext()) {
                entries.add(TaskIcalWriter.Entry(
                    uid = cursor.getString(0),
                    title = cursor.getString(1).orEmpty(),
                    notes = cursor.getString(2).orEmpty(),
                    url = cursor.getString(3).orEmpty(),
                    start = cursor.longOrNull(4),
                    due = cursor.longOrNull(5),
                    allDay = cursor.getInt(6) != 0,
                    timezone = cursor.getString(7),
                    status = cursor.getInt(8),
                    completed = cursor.longOrNull(9),
                    percent = cursor.getInt(10),
                    priority = cursor.getInt(11),
                    rule = cursor.getString(12),
                    created = cursor.longOrNull(13),
                    modified = cursor.longOrNull(14),
                    alarmMinutes = cursor.intOrNull(15),
                    alarmRelated = cursor.intOrNull(16),
                    alarmAbsolute = cursor.longOrNull(17),
                    color = cursor.intOrNull(18),
                    countdown = cursor.getInt(19) != 0,
                    anchor = cursor.longOrNull(20),
                    repeatMinute = cursor.intOrNull(21),
                    recurrenceDates = cursor.getString(22),
                    exceptionDates = cursor.getString(23)
                ))
            }
        }
        val name = list.name.ifBlank { context.getString(R.string.tasks_default_list) }
        return TaskIcalWriter.serialize(name, list.color, entries, System.currentTimeMillis())
    }

    private fun Cursor.longOrNull(index: Int): Long? = if (isNull(index)) null else getLong(index)
    private fun Cursor.intOrNull(index: Int): Int? = if (isNull(index)) null else getInt(index)
}
