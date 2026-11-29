package com.android.calendar.tasks;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import androidx.core.app.NotificationCompat;
import ws.xsoh.etar.R;

/** One system alarm for the earliest outstanding local task; no resident service. */
public final class TaskAlarmReceiver extends BroadcastReceiver {
    private static final String FIRE="com.android.calendar.tasks.FIRE";
    private static final String COMPLETE="com.android.calendar.tasks.COMPLETE";
    public static final String CHANNEL="task_notifications";
    // All receiver work runs off the main thread; the idle worker is released.
    private static final ThreadPoolExecutor RESCHEDULE_EXECUTOR = new ThreadPoolExecutor(
            0, 1, 10, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
    // Process-local record only; a fresh process always checks the database.
    private static boolean scheduleKnown;
    private static boolean notificationAllowed;
    private static boolean exactAllowed;
    private static Long scheduledDue;

    public static synchronized void ensureScheduled(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        boolean allowed = canNotify(context);
        boolean exact = manager.canScheduleExactAlarms();
        if (!scheduleKnown || notificationAllowed != allowed || exactAllowed != exact) {
            schedule(context);
        }
    }

    private static boolean canNotify(Context context) {
        return Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private static synchronized void invalidateSchedule() {
        scheduleKnown = false;
    }

    public static void ensureChannel(Context context) {
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                context.getString(R.string.tasks_title), NotificationManager.IMPORTANCE_HIGH));
    }
    private static PendingIntent alarm(Context c) {
        return PendingIntent.getBroadcast(c,0,new Intent(c,TaskAlarmReceiver.class).setAction(FIRE),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }
    public static synchronized void schedule(Context c) {
        AlarmManager manager = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        boolean allowed = canNotify(c);
        boolean exact = manager.canScheduleExactAlarms();
        Long next = allowed ? TaskStore.get(c).nextAlarm() : null;
        if (scheduleKnown && notificationAllowed == allowed && exactAllowed == exact
                && java.util.Objects.equals(scheduledDue, next)) return;

        scheduleKnown = false;
        PendingIntent pi = alarm(c);
        if (next == null) {
            manager.cancel(pi);
        } else {
            long when = Math.max(System.currentTimeMillis() + 1000, next);
            try {
                if (exact) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
                else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
            } catch (SecurityException denied) {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
                exact = false;
            }
        }
        notificationAllowed = allowed;
        exactAllowed = exact;
        scheduledDue = next;
        scheduleKnown = true;
    }
    public static void dismiss(Context c,long id) {
        ((NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel("task:"+id,1);
    }
    @Override public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        PendingResult pending = goAsync();
        RESCHEDULE_EXECUTOR.execute(() -> {
            try {
                handle(app, intent);
            } catch (RuntimeException error) {
                Log.e("TaskAlarmReceiver", "Could not process task alarm", error);
            } finally {
                pending.finish();
            }
        });
    }

    private static void handle(Context context, Intent intent) {
        String action = intent.getAction();
        TaskStore store = TaskStore.get(context);
        if (COMPLETE.equals(action)) {
            store.completeAlarm(intent.getLongExtra("id",0), intent.getLongExtra("due", Long.MIN_VALUE));
            return;
        }
        // A fired alarm is no longer pending; system time/permission changes also invalidate it.
        invalidateSchedule();
        if (!FIRE.equals(action)) {
            if (Intent.ACTION_TIMEZONE_CHANGED.equals(action) || Intent.ACTION_BOOT_COMPLETED.equals(action)
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) store.refreshRelativeDateAlarms();
            schedule(context);
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) return;
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            ensureChannel(context);
            for (TaskStore.Task candidate : store.dueAlarms(System.currentTimeMillis())) {
                Long expected = candidate.alarmTime();
                if (expected == null) continue;
                store.dispatchAlarm(candidate.id, expected, t -> {
                    Intent open = new Intent(context, TaskListActivity.class).setData(Uri.parse("etar-task:" + t.id)).putExtra("task_id", t.id);
                    PendingIntent view = PendingIntent.getActivity(context,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                    Intent done = new Intent(context, TaskAlarmReceiver.class).setAction(COMPLETE)
                            .setData(Uri.parse("etar-task:" + t.id + ":" + expected))
                            .putExtra("id", t.id).putExtra("due", expected.longValue());
                    PendingIntent complete = PendingIntent.getBroadcast(context,0,done,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                    NotificationCompat.Builder notification = new NotificationCompat.Builder(context,CHANNEL)
                            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(t.title).setContentText(t.notes)
                            .setContentIntent(view).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE);
                    if (t.writable) notification.addAction(0,context.getString(R.string.tasks_complete),complete);
                    nm.notify("task:" + t.id,1,notification.build());
                });
            }
        } finally {
            schedule(context);
        }
    }

}
