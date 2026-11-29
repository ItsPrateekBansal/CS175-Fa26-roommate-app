package edu.sjsu.cs175.roommate.chores;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

import androidx.core.app.NotificationManagerCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.data.FirestoreSchema;

/** Handles the "Mark done" button on a chore reminder. */
public class ChoreDoneReceiver extends BroadcastReceiver {
    static final String EXTRA_CHORE_ID = "chore_id";

    @Override
    public void onReceive(Context context, Intent intent) {
        String choreId = intent.getStringExtra(EXTRA_CHORE_ID);
        if (choreId == null || FirebaseAuth.getInstance().getCurrentUser() == null) return;
        Context app = context.getApplicationContext();
        NotificationManagerCompat.from(app).cancel(ChoreReminders.notificationId(choreId));

        PendingResult pending = goAsync();
        FirebaseFirestore.getInstance().collection(FirestoreSchema.CHORES).document(choreId)
                .update("completed", true)
                .addOnSuccessListener(unused ->
                        Toast.makeText(app, R.string.reminder_marked_done, Toast.LENGTH_SHORT).show())
                .addOnFailureListener(e ->
                        Toast.makeText(app, R.string.reminder_mark_failed, Toast.LENGTH_SHORT).show())
                .addOnCompleteListener(task -> pending.finish());
    }
}
