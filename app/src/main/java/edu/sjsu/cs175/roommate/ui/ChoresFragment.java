package edu.sjsu.cs175.roommate.ui;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.CalendarView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;

import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.chores.WeeklyRotation;
import edu.sjsu.cs175.roommate.data.FirestoreSchema;
import edu.sjsu.cs175.roommate.data.model.Chore;
import edu.sjsu.cs175.roommate.data.model.Household;
import edu.sjsu.cs175.roommate.data.model.UserProfile;

public class ChoresFragment extends Fragment {
    private static final int MAX_WEEKS = 52;
    private static final int DEFAULT_WEEKS = 12;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final List<Chore> chores = new ArrayList<>();
    private final List<String> ids = new ArrayList<>();
    private final List<String> members = new ArrayList<>();
    private LinearLayout rows;
    private TextView status;
    private Button add;
    private long selected = System.currentTimeMillis();
    private String householdId;
    private CalendarView calendar;
    private ListenerRegistration listener;
    private ListenerRegistration householdListener;
    /** Member user ID -> display name. */
    private final Map<String, String> names = new HashMap<>();

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        // The whole screen scrolls as one, so on short screens (or in landscape) the
        // calendar scrolls away and the chore list keeps its full size.
        ScrollView scroll = new ScrollView(requireContext());
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(padding, padding, padding, padding);
        scroll.addView(root);
        status = new TextView(requireContext());
        root.addView(status);
        calendar = new CalendarView(requireContext());
        calendar.setEnabled(false);
        root.addView(calendar);
        calendar.setOnDateChangeListener((view, year, month, day) -> {
            Calendar date = Calendar.getInstance();
            date.set(year, month, day, 12, 0, 0);
            selected = date.getTimeInMillis();
            render();
        });
        add = new Button(requireContext());
        add.setText(R.string.chores_add_weekly);
        add.setEnabled(false);
        add.setOnClickListener(v -> promptChore());
        root.addView(add);
        rows = new LinearLayout(requireContext());
        rows.setOrientation(LinearLayout.VERTICAL);
        root.addView(rows);
        return scroll;
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            status.setText(R.string.chores_sign_in);
            return;
        }
        status.setText(R.string.chores_loading);
        db.collection(FirestoreSchema.USERS).document(user.getUid()).get().addOnSuccessListener(snapshot -> {
            if (getView() == null) return;
            UserProfile profile = snapshot.toObject(UserProfile.class);
            if (profile == null || profile.getHouseholdId() == null || profile.getHouseholdId().isEmpty()) {
                status.setText(R.string.chores_need_household); return;
            }
            householdId = profile.getHouseholdId();
            // Live, so roommates who join or leave show up without reopening the tab.
            householdListener = db.collection(FirestoreSchema.HOUSEHOLDS).document(householdId)
                    .addSnapshotListener((doc, e) -> {
                if (getView() == null) return;
                if (e != null || doc == null) { error(); return; }
                Household household = doc.toObject(Household.class);
                if (household == null || household.getMemberIds() == null || household.getMemberIds().isEmpty()) {
                    status.setText(R.string.chores_no_members); return;
                }
                members.clear(); members.addAll(household.getMemberIds());
                loadNames();
                if (listener == null) listen(); else { reassignDeparted(); render(); }
            });
        }).addOnFailureListener(e -> error());
    }

    private void listen() {
        listener = db.collection(FirestoreSchema.CHORES).whereEqualTo("householdId", householdId)
                .addSnapshotListener((snapshot, error) -> {
                    if (getView() == null) return;
                    if (error != null || snapshot == null) { error(); return; }
                    chores.clear(); ids.clear();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        Chore chore = doc.toObject(Chore.class);
                        if (chore != null) { chores.add(chore); ids.add(doc.getId()); }
                    }
                    add.setEnabled(true);
                    calendar.setEnabled(true);
                    reassignDeparted();
                    render();
                });
    }

    private void promptChore() {
        LinearLayout form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        form.setPadding(padding, 0, padding, 0);
        EditText input = new EditText(requireContext());
        input.setHint(R.string.chore_name_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        form.addView(input);
        EditText weeksInput = new EditText(requireContext());
        weeksInput.setHint(getString(R.string.chore_weeks_hint, 1, MAX_WEEKS));
        weeksInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        weeksInput.setText(NumberFormat.getIntegerInstance().format(DEFAULT_WEEKS));
        form.addView(weeksInput);
        TextView label = new TextView(requireContext());
        label.setText(R.string.chore_first_assignee);
        form.addView(label);
        Spinner assignee = new Spinner(requireContext());
        assignee.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, memberNames()));
        form.addView(assignee);
        AlertDialog dialog = new AlertDialog.Builder(requireContext()).setTitle(R.string.chore_dialog_title)
                .setMessage(R.string.chore_dialog_message)
                .setView(form).setNegativeButton(R.string.action_cancel, null).setPositiveButton(R.string.action_add, null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = input.getText().toString().trim();
            if (title.isEmpty()) { input.setError(getString(R.string.chore_name_error)); return; }
            int weeks;
            try { weeks = Integer.parseInt(weeksInput.getText().toString()); }
            catch (NumberFormatException e) { weeksInput.setError(getString(R.string.chore_weeks_error, 1, MAX_WEEKS)); return; }
            if (weeks < 1 || weeks > MAX_WEEKS) { weeksInput.setError(getString(R.string.chore_weeks_error, 1, MAX_WEEKS)); return; }
            createSeries(title, weeks, assignee.getSelectedItemPosition());
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void createSeries(String title, int weeks, int startingMember) {
        WriteBatch batch = db.batch();
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(selected);
        day.set(Calendar.HOUR_OF_DAY, 12); day.set(Calendar.MINUTE, 0); day.set(Calendar.SECOND, 0); day.set(Calendar.MILLISECOND, 0);
        long start = day.getTimeInMillis();
        for (int week = 0; week < weeks; week++) {
            Chore chore = new Chore();
            chore.setHouseholdId(householdId);
            chore.setTitle(title);
            chore.setAssignedTo(WeeklyRotation.assignee(members, start, day.getTimeInMillis(), startingMember));
            chore.setDueAt(new Timestamp(day.getTime()));
            chore.setCompleted(false);
            batch.set(db.collection(FirestoreSchema.CHORES).document(), chore);
            day.add(Calendar.DAY_OF_MONTH, 7);
        }
        add.setEnabled(false);
        batch.commit().addOnSuccessListener(unused -> { if (getView() != null) add.setEnabled(true); })
                .addOnFailureListener(e -> { if (getView() != null) { add.setEnabled(true); error(); } });
    }

    private void render() {
        if (getView() == null) return;
        status.setText(getString(R.string.chores_for_date, DateFormat.getDateInstance(DateFormat.MEDIUM).format(new Date(selected))));
        rows.removeAllViews();
        int count = 0;
        for (int i = 0; i < chores.size(); i++) {
            Chore chore = chores.get(i);
            if (chore.getDueAt() == null || !sameDay(selected, chore.getDueAt().toDate().getTime())) continue;
            count++;
            CheckBox check = new CheckBox(requireContext());
            check.setText(getString(R.string.chore_row, chore.getTitle(), nameOf(chore.getAssignedTo())));
            check.setChecked(Boolean.TRUE.equals(chore.getCompleted()));
            String id = ids.get(i);
            check.setOnClickListener(v -> {
                boolean done = check.isChecked();
                check.setEnabled(false);
                db.collection(FirestoreSchema.CHORES).document(id).update("completed", done)
                        .addOnFailureListener(e -> { if (getView() != null) { check.setChecked(!done); check.setEnabled(true); error(); } });
            });
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(check, new LinearLayout.LayoutParams(0, -2, 1));
            Button reassign = new Button(requireContext());
            reassign.setText(R.string.chore_reassign);
            reassign.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                    .setTitle(R.string.chore_assign_title)
                    .setItems(memberNames().toArray(new String[0]), (dialog, choice) -> {
                        reassign.setEnabled(false);
                        db.collection(FirestoreSchema.CHORES).document(id).update("assignedTo", members.get(choice))
                                .addOnSuccessListener(unused -> reassign.setEnabled(true))
                                .addOnFailureListener(e -> { if (getView() != null) { reassign.setEnabled(true); error(); } });
                    }).setNegativeButton(R.string.action_cancel, null).show());
            row.addView(reassign);
            rows.addView(row);
        }
        if (count == 0) { TextView empty = new TextView(requireContext()); empty.setText(R.string.chores_none_on_date); rows.addView(empty); }
    }

    private boolean sameDay(long a, long b) {
        Calendar x = Calendar.getInstance(), y = Calendar.getInstance();
        x.setTimeInMillis(a); y.setTimeInMillis(b);
        return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.DAY_OF_YEAR) == y.get(Calendar.DAY_OF_YEAR);
    }

    private void loadNames() {
        List<String> missing = new ArrayList<>();
        for (String id : members) if (!names.containsKey(id) && missing.size() < 30) missing.add(id);
        if (missing.isEmpty()) return;
        db.collection(FirestoreSchema.USERS).whereIn(FieldPath.documentId(), missing).get()
                .addOnSuccessListener(result -> {
                    if (getView() == null) return;
                    for (DocumentSnapshot u : result.getDocuments()) {
                        String name = u.getString("displayName");
                        names.put(u.getId(), name == null ? getString(R.string.unnamed_user) : name);
                    }
                    render();
                });
    }

    private String nameOf(String uid) {
        if (uid == null) return getString(R.string.unassigned);
        String name = names.get(uid);
        if (name != null) return name;
        return members.contains(uid) ? "…" : getString(R.string.former_member);
    }

    private List<String> memberNames() {
        List<String> result = new ArrayList<>();
        for (String id : members) result.add(nameOf(id));
        return result;
    }

    /**
     * Upcoming, unfinished chores still assigned to someone who left the household are
     * handed to a current member. The pick depends only on the date and member list,
     * so two phones doing this at once write the same value.
     */
    private void reassignDeparted() {
        if (members.isEmpty()) return;
        Calendar today = Calendar.getInstance();
        today.set(Calendar.HOUR_OF_DAY, 0); today.set(Calendar.MINUTE, 0);
        today.set(Calendar.SECOND, 0); today.set(Calendar.MILLISECOND, 0);
        WriteBatch batch = db.batch();
        int changes = 0;
        for (int i = 0; i < chores.size(); i++) {
            Chore chore = chores.get(i);
            if (Boolean.TRUE.equals(chore.getCompleted()) || chore.getDueAt() == null) continue;
            if (chore.getDueAt().toDate().getTime() < today.getTimeInMillis()) continue;
            if (chore.getAssignedTo() != null && members.contains(chore.getAssignedTo())) continue;
            String next = WeeklyRotation.assignee(members, 0, chore.getDueAt().toDate().getTime(), 0);
            if (next == null) continue;
            batch.update(db.collection(FirestoreSchema.CHORES).document(ids.get(i)), "assignedTo", next);
            changes++;
        }
        if (changes > 0) batch.commit().addOnFailureListener(e -> error());
    }

    private void error() { if (getView() != null) status.setText(R.string.chores_error); }
    @Override public void onDestroyView() {
        if (listener != null) { listener.remove(); listener = null; }
        if (householdListener != null) { householdListener.remove(); householdListener = null; }
        super.onDestroyView();
    }
}
