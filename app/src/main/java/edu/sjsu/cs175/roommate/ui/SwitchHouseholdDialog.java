package edu.sjsu.cs175.roommate.ui;

import android.app.Activity;
import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.data.FirestoreSchema;
import edu.sjsu.cs175.roommate.data.HouseholdRepository;

/**
 * Asks "are you sure?" before joining or creating a household moves the user out of
 * the one they're in, naming that household and its code.
 */
public final class SwitchHouseholdDialog {

    private SwitchHouseholdDialog() {
    }

    /**
     * Runs {@code onConfirm} straight away if the user has no household; otherwise only
     * after they confirm leaving it.
     *
     * @param joining true when joining with a code, false when creating a new household
     */
    public static void confirm(@NonNull Context context, @Nullable String currentId,
                               boolean joining, @NonNull Runnable onConfirm) {
        if (TextUtils.isEmpty(currentId)) {
            onConfirm.run();
            return;
        }
        FirebaseFirestore.getInstance().collection(FirestoreSchema.HOUSEHOLDS).document(currentId)
                .get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        onConfirm.run();
                        return;
                    }
                    show(context, doc, joining, onConfirm);
                })
                // Can't load the details: still ask, with the code only.
                .addOnFailureListener(e -> show(context, null, currentId, joining, onConfirm));
    }

    private static void show(Context context, DocumentSnapshot household, boolean joining,
                             Runnable onConfirm) {
        show(context, household, household.getId(), joining, onConfirm);
    }

    private static void show(Context context, @Nullable DocumentSnapshot household, String id,
                             boolean joining, Runnable onConfirm) {
        // The screen may have closed while the household was loading.
        if (context instanceof Activity
                && (((Activity) context).isFinishing() || ((Activity) context).isDestroyed())) {
            return;
        }
        String name = household == null ? null : household.getString("name");
        if (TextUtils.isEmpty(name)) name = context.getString(R.string.title_household);
        String uid = FirebaseAuth.getInstance().getUid();
        boolean last = household != null && uid != null
                && HouseholdRepository.isLastMember(household, uid);

        StringBuilder message = new StringBuilder(context.getString(joining
                ? R.string.switch_household_join : R.string.switch_household_create, name, id));
        if (last) message.append("\n\n").append(context.getString(R.string.switch_household_last));

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.switch_household_title)
                .setMessage(message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(joining ? R.string.switch_household_join_button
                        : R.string.switch_household_create_button, (d, w) -> onConfirm.run())
                .show();
    }
}
