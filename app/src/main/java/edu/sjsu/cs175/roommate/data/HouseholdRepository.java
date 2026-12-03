package edu.sjsu.cs175.roommate.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.util.Collections;
import java.util.List;

import edu.sjsu.cs175.roommate.data.model.Household;

/**
 * Household helpers. users/{uid}.householdId links a user to their household,
 * and the household document ID doubles as the join code.
 */
public final class HouseholdRepository {

    private HouseholdRepository() { }

    /** The signed-in user's household ID, or null if they aren't in one. */
    public static Task<String> householdIdOf(@NonNull String uid) {
        return FirebaseFirestore.getInstance().collection(FirestoreSchema.USERS).document(uid).get()
                .onSuccessTask(doc -> {
                    String id = doc.getString("householdId");
                    return Tasks.forResult(id == null || id.trim().isEmpty() ? null : id);
                });
    }

    /**
     * Creates a new household with this user as the only member.
     * If the user was in another household, they are removed from it.
     * Returns the new household ID.
     */
    public static Task<String> create(@NonNull String uid, @NonNull String name) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference householdRef = db.collection(FirestoreSchema.HOUSEHOLDS).document();
        Household household = new Household(name, uid);
        household.setMemberIds(Collections.singletonList(uid));

        return currentHousehold(uid).onSuccessTask(old -> {
            WriteBatch batch = db.batch();
            batch.set(householdRef, household);
            moveUser(db, batch, uid, old, householdRef.getId());
            return batch.commit();
        }).onSuccessTask(unused -> Tasks.forResult(householdRef.getId()));
    }

    /**
     * Joins an existing household by its code. If the user already has a household,
     * they are moved out of it. Fails if the code does not exist.
     */
    public static Task<String> join(@NonNull String uid, @NonNull String code) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference householdRef = db.collection(FirestoreSchema.HOUSEHOLDS).document(code);

        return householdRef.get().onSuccessTask(doc -> {
            if (!doc.exists()) {
                return Tasks.<String>forException(
                        new IllegalArgumentException("No household with that code"));
            }
            return currentHousehold(uid).onSuccessTask(old -> {
                WriteBatch batch = db.batch();
                batch.update(householdRef, "memberIds", FieldValue.arrayUnion(uid));
                moveUser(db, batch, uid, old, code);
                return batch.commit();
            }).onSuccessTask(unused -> Tasks.forResult(code));
        });
    }

    /**
     * Takes the user out of their household without joining another one.
     * If they were its last member, the household is deleted.
     */
    public static Task<Void> leave(@NonNull String uid) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        return currentHousehold(uid).onSuccessTask(old -> {
            WriteBatch batch = db.batch();
            removeFrom(batch, uid, old);
            batch.set(db.collection(FirestoreSchema.USERS).document(uid),
                    Collections.singletonMap("householdId", FieldValue.delete()), SetOptions.merge());
            return batch.commit();
        });
    }

    /** The user's current household, or null if they have none or it no longer exists. */
    private static Task<DocumentSnapshot> currentHousehold(String uid) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        return db.collection(FirestoreSchema.USERS).document(uid).get().onSuccessTask(user -> {
            String oldId = user.getString("householdId");
            if (oldId == null || oldId.isEmpty()) return Tasks.<DocumentSnapshot>forResult(null);
            // Updating a missing household would fail the whole batch, so check it exists.
            return db.collection(FirestoreSchema.HOUSEHOLDS).document(oldId).get()
                    .onSuccessTask(old -> Tasks.forResult(old.exists() ? old : null));
        });
    }

    /**
     * Points the user at the new household and removes them from the old one.
     * If they were its last member, the empty household is deleted.
     */
    private static void moveUser(FirebaseFirestore db, WriteBatch batch,
                                 String uid, @Nullable DocumentSnapshot old, String newId) {
        if (old != null && !old.getId().equals(newId)) removeFrom(batch, uid, old);
        batch.set(db.collection(FirestoreSchema.USERS).document(uid),
                Collections.singletonMap("householdId", newId), SetOptions.merge());
    }

    /** Removes the user from a household, deleting it if they were the last member. */
    private static void removeFrom(WriteBatch batch, String uid, @Nullable DocumentSnapshot household) {
        if (household == null) return;
        if (isLastMember(household, uid)) {
            batch.delete(household.getReference());
        } else {
            batch.update(household.getReference(), "memberIds", FieldValue.arrayRemove(uid));
        }
    }

    /** True if the user is the household's only member (or it has none). */
    public static boolean isLastMember(@NonNull DocumentSnapshot household, @NonNull String uid) {
        Object raw = household.get("memberIds");
        List<?> members = raw instanceof List ? (List<?>) raw : Collections.emptyList();
        return members.isEmpty() || (members.size() == 1 && uid.equals(members.get(0)));
    }
}
