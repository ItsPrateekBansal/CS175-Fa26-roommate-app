package edu.sjsu.cs175.roommate.chores;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.format.DateFormat;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import edu.sjsu.cs175.roommate.MainActivity;
import edu.sjsu.cs175.roommate.R;

/** Schedules the background chore check and shows "your turn" notifications. */
public final class ChoreReminders {
    static final String CHANNEL_ID = "chore_reminders";
    private static final String PERIODIC_WORK = "chore_reminders_daily";
    private static final String NOW_WORK = "chore_reminders_now";

    private ChoreReminders() { }

    /** Call after sign-in. Checks now, then about once a day. */
    public static void schedule(Context context) {
        createChannel(context);
        Constraints online = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED).build();
        WorkManager wm = WorkManager.getInstance(context);
        wm.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(ChoreReminderWorker.class, 1, TimeUnit.DAYS)
                        .setConstraints(online).build());
        wm.enqueueUniqueWork(NOW_WORK, ExistingWorkPolicy.REPLACE,
                new OneTimeWorkRequest.Builder(ChoreReminderWorker.class)
                        .setConstraints(online).build());
    }

    /** Call on log out so the next user doesn't get this user's reminders. */
    public static void cancel(Context context) {
        WorkManager wm = WorkManager.getInstance(context);
        wm.cancelUniqueWork(PERIODIC_WORK);
        wm.cancelUniqueWork(NOW_WORK);
        NotificationManagerCompat.from(context).cancelAll();
    }

    static int notificationId(String choreId) {
        return choreId.hashCode();
    }

    static void show(Context context, ReminderPicker.Item chore) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        int id = notificationId(chore.id);

        Intent open = new Intent(context, MainActivity.class)
                .putExtra(MainActivity.EXTRA_OPEN_CHORES, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openIntent = PendingIntent.getActivity(context, id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent done = new Intent(context, ChoreDoneReceiver.class)
                .putExtra(ChoreDoneReceiver.EXTRA_CHORE_ID, chore.id);
        PendingIntent doneIntent = PendingIntent.getBroadcast(context, id, done,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String due = ReminderPicker.isDueToday(chore, System.currentTimeMillis())
                ? context.getString(R.string.reminder_today)
                : DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEMMMd"),
                        new Date(chore.dueMillis)).toString();
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_calendar)
                .setContentTitle(context.getString(R.string.reminder_title, chore.title))
                .setContentText(context.getString(R.string.reminder_text, due))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .addAction(0, context.getString(R.string.reminder_mark_done), doneIntent);
        NotificationManagerCompat.from(context).notify(id, builder.build());
    }

    private static void createChannel(Context context) {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription(context.getString(R.string.reminder_channel_description));
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }
}
