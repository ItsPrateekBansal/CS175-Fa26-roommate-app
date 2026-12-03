package edu.sjsu.cs175.roommate.chat;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

import edu.sjsu.cs175.roommate.data.FirestoreSchema;

/**
 * Chats a user has deleted from their own list. Stored as
 * users/{uid}.hiddenChats.{chatId} = time of the last message they deleted.
 * Messages up to that time stay hidden for them; the other person keeps theirs,
 * and a newer message brings the chat back.
 */
public final class HiddenChats {

    static final String FIELD = "hiddenChats";

    private HiddenChats() {
    }

    /** Chat ID -> hide messages at or before this time (millis). */
    @NonNull
    public static Map<String, Long> read(@NonNull DocumentSnapshot user) {
        Map<String, Long> result = new HashMap<>();
        Object raw = user.get(FIELD);
        if (!(raw instanceof Map)) return result;
        for (Map.Entry<?, ?> e : ((Map<?, ?>) raw).entrySet()) {
            if (e.getKey() instanceof String && e.getValue() instanceof Timestamp) {
                result.put((String) e.getKey(), ((Timestamp) e.getValue()).toDate().getTime());
            }
        }
        return result;
    }

    public static boolean isHidden(@NonNull Map<String, Long> hidden, @Nullable String chatId,
                                   long messageMillis) {
        Long before = chatId == null ? null : hidden.get(chatId);
        return before != null && messageMillis <= before;
    }

    /** Hides the chat's messages up to and including {@code lastMillis}. */
    public static Task<Void> hide(@NonNull String uid, @NonNull String chatId, long lastMillis) {
        // A message still waiting for its server time has no real time yet; use now.
        long upTo = Math.min(lastMillis, System.currentTimeMillis());
        Map<String, Object> chats = Collections.singletonMap(chatId, new Timestamp(new Date(upTo)));
        return FirebaseFirestore.getInstance().collection(FirestoreSchema.USERS).document(uid)
                .set(Collections.singletonMap(FIELD, chats), SetOptions.merge());
    }
}
