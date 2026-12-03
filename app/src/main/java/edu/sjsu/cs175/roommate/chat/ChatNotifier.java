package edu.sjsu.cs175.roommate.chat;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.TaskStackBuilder;
import androidx.core.content.ContextCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.data.FirestoreSchema;
import edu.sjsu.cs175.roommate.ui.ChatActivity;

/**
 * New-message notifications. Without a server we can't push to a closed app, so:
 * - while the app is open, a live listener notifies right away;
 * - otherwise a background check runs about every 15 minutes.
 * Each chat remembers the newest message already seen, so nothing is notified twice.
 */
public final class ChatNotifier {
    static final String CHANNEL_ID = "chat_messages";
    private static final String WORK = "chat_messages_check";
    private static final String PREFS = "chat_notifier";

    private static ListenerRegistration listener;
    private static int startedScreens;
    /** Chat currently on screen; it doesn't need notifications. */
    @Nullable private static String openChatId;

    private ChatNotifier() { }

    /** Call after sign-in. */
    public static void schedule(Context context) {
        createChannel(context);
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid != null) baseline(context, uid);
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(ChatMessageWorker.class, 15, TimeUnit.MINUTES)
                        .setConstraints(new Constraints.Builder()
                                .setRequiredNetworkType(NetworkType.CONNECTED).build())
                        .build());
    }

    /** Call on log out. */
    public static void cancel(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK);
        stopListening();
        startedScreens = 0;
    }

    /** A screen became visible: keep a live listener while any app screen is showing. */
    public static void onScreenStarted(Context context) {
        startedScreens++;
        if (listener != null) return;
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return;
        Context app = context.getApplicationContext();
        listener = FirebaseFirestore.getInstance().collection(FirestoreSchema.MESSAGES)
                .whereArrayContains("participantIds", uid)
                .addSnapshotListener((snapshot, error) -> {
                    if (snapshot != null && !snapshot.getMetadata().hasPendingWrites()) {
                        process(app, uid, snapshot);
                    }
                });
    }

    public static void onScreenStopped() {
        startedScreens = Math.max(0, startedScreens - 1);
        if (startedScreens == 0) stopListening();
    }

    public static void setOpenChat(@Nullable String chatId) {
        openChatId = chatId;
    }

    /** Marks a chat as read up to {@code newestMillis} and clears its notification. */
    public static void markSeen(Context context, String uid, String chatId, long newestMillis) {
        SharedPreferences prefs = prefs(context);
        String key = seenKey(uid, chatId);
        if (newestMillis > prefs.getLong(key, 0)) prefs.edit().putLong(key, newestMillis).apply();
        NotificationManagerCompat.from(context).cancel(notificationId(chatId));
    }

    /** Finds unseen messages from others, one notification per chat. Used by the worker too. */
    static Task<Void> process(Context context, String uid, QuerySnapshot snapshot) {
        SharedPreferences prefs = prefs(context);
        long baseline = baseline(context, uid);

        // chatId -> newest unseen message from the other person
        Map<String, DocumentSnapshot> newest = new LinkedHashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            String chatId = doc.getString("chatId");
            String sender = doc.getString("senderId");
            Timestamp at = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
            if (chatId == null || sender == null || at == null || sender.equals(uid)) continue;
            if (chatId.equals(openChatId)) continue;
            long seen = Math.max(baseline, prefs.getLong(seenKey(uid, chatId), 0));
            if (at.toDate().getTime() <= seen) continue;
            counts.put(chatId, counts.getOrDefault(chatId, 0) + 1);
            DocumentSnapshot current = newest.get(chatId);
            if (current == null || millis(current) < at.toDate().getTime()) newest.put(chatId, doc);
        }
        if (newest.isEmpty()) return Tasks.forResult(null);

        List<String> senders = new ArrayList<>();
        for (DocumentSnapshot doc : newest.values()) {
            String s = doc.getString("senderId");
            if (!senders.contains(s)) senders.add(s);
        }
        // A household is small; whereIn takes up to 30 IDs.
        if (senders.size() > 30) senders = senders.subList(0, 30);
        return FirebaseFirestore.getInstance().collection(FirestoreSchema.USERS)
                .whereIn(FieldPath.documentId(), senders).get()
                .continueWith(task -> {
                    Map<String, String> names = new HashMap<>();
                    if (task.isSuccessful() && task.getResult() != null) {
                        for (DocumentSnapshot u : task.getResult().getDocuments()) {
                            names.put(u.getId(), u.getString("displayName"));
                        }
                    }
                    for (Map.Entry<String, DocumentSnapshot> e : newest.entrySet()) {
                        DocumentSnapshot msg = e.getValue();
                        String sender = msg.getString("senderId");
                        String name = names.get(sender);
                        show(context, e.getKey(), sender,
                                name == null ? context.getString(R.string.title_chat) : name,
                                msg.getString("text"), counts.get(e.getKey()));
                        // Remember it so the next check doesn't notify again.
                        long at = millis(msg);
                        String key = seenKey(uid, e.getKey());
                        if (at > prefs.getLong(key, 0)) prefs.edit().putLong(key, at).apply();
                    }
                    return null;
                });
    }

    private static void show(Context context, String chatId, String senderUid, String senderName,
                             @Nullable String text, int count) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Intent open = new Intent(context, ChatActivity.class)
                .putExtra(ChatActivity.EXTRA_OTHER_UID, senderUid)
                .putExtra(ChatActivity.EXTRA_OTHER_NAME, senderName);
        PendingIntent openIntent = TaskStackBuilder.create(context)
                .addNextIntentWithParentStack(open)
                .getPendingIntent(notificationId(chatId),
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String body = count > 1
                ? context.getResources().getQuantityString(R.plurals.chat_notification_many,
                        count, count, text == null ? "" : text)
                : (text == null ? "" : text);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_chat)
                .setContentTitle(senderName)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setContentIntent(openIntent)
                .setAutoCancel(true);
        NotificationManagerCompat.from(context).notify(notificationId(chatId), builder.build());
    }

    private static void stopListening() {
        if (listener != null) listener.remove();
        listener = null;
    }

    /** First time on this device: ignore older messages so we don't notify the whole history. */
    private static long baseline(Context context, String uid) {
        SharedPreferences prefs = prefs(context);
        String key = "baseline_" + uid;
        long value = prefs.getLong(key, 0);
        if (value == 0) {
            value = System.currentTimeMillis();
            prefs.edit().putLong(key, value).apply();
        }
        return value;
    }

    private static long millis(DocumentSnapshot doc) {
        Timestamp at = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
        return at == null ? 0 : at.toDate().getTime();
    }

    private static String seenKey(String uid, String chatId) {
        return "seen_" + uid + "_" + chatId;
    }

    private static int notificationId(String chatId) {
        // Kept apart from chore reminder IDs.
        return ("chat:" + chatId).hashCode();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void createChannel(Context context) {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                context.getString(R.string.chat_channel), NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.chat_channel_description));
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }
}
