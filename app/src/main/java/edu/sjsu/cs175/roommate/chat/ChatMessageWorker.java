package edu.sjsu.cs175.roommate.chat;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.concurrent.TimeUnit;

import edu.sjsu.cs175.roommate.data.FirestoreSchema;

/** Background check for new chat messages while the app isn't open. */
public class ChatMessageWorker extends Worker {
    private static final long TIMEOUT_SECONDS = 30;

    public ChatMessageWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return Result.success();
        try {
            QuerySnapshot snapshot = Tasks.await(FirebaseFirestore.getInstance()
                    .collection(FirestoreSchema.MESSAGES)
                    .whereArrayContains("participantIds", uid).get(),
                    TIMEOUT_SECONDS, TimeUnit.SECONDS);
            Tasks.await(ChatNotifier.process(getApplicationContext(), uid, snapshot),
                    TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return Result.success();
        } catch (Exception e) {
            return Result.retry();
        }
    }
}
