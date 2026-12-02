package edu.sjsu.cs175.roommate.chores;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import edu.sjsu.cs175.roommate.data.FirestoreSchema;

/** Background check: notifies the signed-in user about their chores due this week, once each. */
public class ChoreReminderWorker extends Worker {
    private static final String PREFS = "chore_reminders";
    private static final long TIMEOUT_SECONDS = 30;

    public ChoreReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return Result.success();
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        try {
            DocumentSnapshot profile = Tasks.await(db.collection(FirestoreSchema.USERS)
                    .document(user.getUid()).get(), TIMEOUT_SECONDS, TimeUnit.SECONDS);
            String householdId = profile.getString("householdId");
            if (householdId == null || householdId.isEmpty()) return Result.success();

            QuerySnapshot snapshot = Tasks.await(db.collection(FirestoreSchema.CHORES)
                    .whereEqualTo("householdId", householdId).get(), TIMEOUT_SECONDS, TimeUnit.SECONDS);
            List<ReminderPicker.Item> items = new ArrayList<>();
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                Timestamp due = doc.getTimestamp("dueAt");
                String title = doc.getString("title");
                if (due == null || title == null) continue;
                items.add(new ReminderPicker.Item(doc.getId(), title, doc.getString("assignedTo"),
                        due.toDate().getTime(), Boolean.TRUE.equals(doc.getBoolean("completed"))));
            }

            SharedPreferences prefs = getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String key = "notified_" + user.getUid();
            Set<String> notified = new HashSet<>(prefs.getStringSet(key, new HashSet<>()));
            Set<String> stillDue = new HashSet<>();
            long now = System.currentTimeMillis();
            for (ReminderPicker.Item chore : ReminderPicker.dueSoon(items, user.getUid(), now)) {
                // Two reminders per chore: once when its week starts, again on the day it's due.
                String reminderKey = ReminderPicker.isDueToday(chore, now) ? chore.id + "@day" : chore.id;
                stillDue.add(chore.id);
                stillDue.add(chore.id + "@day");
                if (notified.add(reminderKey)) {
                    notified.add(chore.id); // a chore first seen on its due day gets just one
                    ChoreReminders.show(getApplicationContext(), chore);
                }
            }
            // Forget chores that are done or past, so the saved set doesn't grow forever.
            notified.retainAll(stillDue);
            prefs.edit().putStringSet(key, notified).apply();
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }
}
