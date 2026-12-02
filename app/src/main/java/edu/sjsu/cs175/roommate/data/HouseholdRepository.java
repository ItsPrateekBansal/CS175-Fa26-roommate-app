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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import edu.sjsu.cs175.roommate.data.model.Household;

/**
 * Household helpers. users/{uid}.householdId links a user to their household,
 * and the household document ID doubles as the join code.
 */
public final class HouseholdRepository {

    public interface Callback {
        void onHousehold(@NonNull String householdId);
        void onError(@NonNull Exception e);
    }

    private HouseholdRepository() { }

    /** Looks up the signed-in user's household, creating one if they don't have it yet. */
    public static void ensureHousehold(@NonNull String uid, @NonNull Callback callback) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        DocumentReference userRef = db.collection(FirestoreSchema.USERS).document(uid);
        userRef.get().addOnSuccessListener(doc -> {
            String existing = doc.getString("householdId");
            if (existing != null && !existing.trim().isEmpty()) {
                callback.onHousehold(existing);
                return;
            }
            // No household yet: start one with just this user as a member.
            DocumentReference householdRef = db.collection(FirestoreSchema.HOUSEHOLDS).document();
            Household household = new Household("My household", uid);
            household.setMemberIds(Collections.singletonList(uid));

            Map<String, Object> userUpdate = new HashMap<>();
            userUpdate.put("householdId", householdRef.getId());

            WriteBatch batch = db.batch();
            batch.set(householdRef, household);
            batch.set(userRef, userUpdate, SetOptions.merge());
            batch.commit()
                    .addOnSuccessListener(unused -> callback.onHousehold(householdRef.getId()))
                    .addOnFailureListener(callback::onError);
        }).addOnFailureListener(callback::onError);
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
     * Joins an existing household by its code. This works even if the user
     * already has a household (for example the one Grocery creates on first use):
     * they are moved out of the old one. Fails if the code does not exist.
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
        if (old != null && !old.getId().equals(newId)) {
            DocumentReference oldRef = old.getReference();
            Object raw = old.get("memberIds");
            List<?> members = raw instanceof List ? (List<?>) raw : Collections.emptyList();
            boolean lastMember = members.isEmpty()
                    || (members.size() == 1 && uid.equals(members.get(0)));
            if (lastMember) {
                batch.delete(oldRef);
            } else {
                batch.update(oldRef, "memberIds", FieldValue.arrayRemove(uid));
            }
        }
        batch.set(db.collection(FirestoreSchema.USERS).document(uid),
                Collections.singletonMap("householdId", newId), SetOptions.merge());
    }
}
