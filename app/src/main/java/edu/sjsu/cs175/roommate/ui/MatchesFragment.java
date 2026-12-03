package edu.sjsu.cs175.roommate.ui;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import android.content.Intent;
import androidx.appcompat.app.AlertDialog;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.matching.MatchEngine;

public class MatchesFragment extends Fragment {
    private TextView status;
    private ListView list;
    private static final String PREFS = "matches";
    private static final String KEY_FIELDS = "enabled_fields";
    private Set<String> enabledFields = new LinkedHashSet<>(MatchEngine.MATCHING_FIELDS);
    /** Rows the user opened, kept open while scrolling. */
    private final Set<String> expandedIds = new HashSet<>();
    private String householdId;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(padding, padding, padding, padding);
        status = new TextView(requireContext());
        Button fieldsButton = new Button(requireContext());
        fieldsButton.setText(R.string.matches_fields_button);
        fieldsButton.setOnClickListener(v -> showMatchingFieldsDialog());
        list = new ListView(requireContext());
        root.addView(status);
        root.addView(fieldsButton, new LinearLayout.LayoutParams(-1, -2));
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        return root;
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        // Remember the chosen fields between visits.
        Set<String> saved = requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_FIELDS, null);
        if (saved != null && !saved.isEmpty()) {
            enabledFields = new LinkedHashSet<>();
            for (String f : MatchEngine.MATCHING_FIELDS) if (saved.contains(f)) enabledFields.add(f);
        }
        loadMatches();
    }

    private void loadMatches() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { status.setText(R.string.matches_sign_in); return; }
        status.setText(R.string.matches_loading);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("users").document(user.getUid()).get().addOnSuccessListener(profile -> {
            if (!isAdded() || getView() == null) return;
            Map<String, Object> mine = profile.getData();
            if (mine == null) { status.setText(R.string.matches_need_profile); return; }
            householdId = value(mine.get("householdId"));
            db.collection("users").get().addOnSuccessListener(snapshot -> {
                if (!isAdded() || getView() == null) return;
                List<MatchEngine.Result> results = new ArrayList<>();
                for (DocumentSnapshot candidate : snapshot.getDocuments()) {
                    if (candidate.getId().equals(user.getUid()) || candidate.getData() == null) continue;
                    MatchEngine.Result result = MatchEngine.compare(
                            candidate.getId(), mine, candidate.getData(), enabledFields);
                    if (result.compared > 0) results.add(result);
                }
                MatchEngine.sort(results);
                status.setText(results.isEmpty() ? R.string.matches_none : R.string.matches_header);
                list.setAdapter(new MatchAdapter(results));
            }).addOnFailureListener(error -> showError());
        }).addOnFailureListener(error -> showError());
    }

    private final class MatchAdapter extends BaseAdapter {
        private final List<MatchEngine.Result> matches;

        MatchAdapter(List<MatchEngine.Result> matches) {
            this.matches = matches;
        }

        @Override public int getCount() { return matches.size(); }
        @Override public Object getItem(int position) { return matches.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            MatchEngine.Result result = matches.get(position);
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.VERTICAL);
            int padding = (int) (12 * getResources().getDisplayMetrics().density);
            row.setPadding(0, padding / 2, 0, padding / 2);

            TextView summary = new TextView(requireContext());
            summary.setText(getResources().getQuantityString(R.plurals.match_summary, result.compared,
                    nameOf(result), result.percentage(), result.matched, result.compared));
            summary.setTextSize(16);
            summary.setPadding(padding, padding, padding, padding);
            row.addView(summary);

            LinearLayout details = new LinearLayout(requireContext());
            details.setOrientation(LinearLayout.VERTICAL);
            details.setPadding(padding * 2, 0, padding, padding);
            details.setVisibility(expandedIds.contains(result.id) ? View.VISIBLE : View.GONE);

            TextView matched = new TextView(requireContext());
            matched.setText(matchedFieldsText(result));
            details.addView(matched);

            Button action = new Button(requireContext());
            boolean hasHousehold = householdId != null && !householdId.isEmpty();
            action.setText(getString(hasHousehold
                    ? R.string.match_invite_household : R.string.match_start_chat));
            action.setOnClickListener(v -> openChat(result));
            details.addView(action);
            row.addView(details);

            summary.setOnClickListener(v -> {
                boolean open = details.getVisibility() != View.VISIBLE;
                details.setVisibility(open ? View.VISIBLE : View.GONE);
                if (open) expandedIds.add(result.id); else expandedIds.remove(result.id);
            });
            return row;
        }
    }

    private String matchedFieldsText(MatchEngine.Result result) {
        if (result.matchedFields.isEmpty()) return getString(R.string.match_no_fields_matched);
        List<String> labels = new ArrayList<>();
        for (String field : result.matchedFields) labels.add(fieldLabel(field));
        return getString(R.string.match_matched_fields, join(labels));
    }

    private String fieldLabel(String field) {
        switch (field) {
            case "budget": return getString(R.string.match_field_budget);
            case "sleepTime": return getString(R.string.match_field_sleep);
            case "cleanliness": return getString(R.string.match_field_cleanliness);
            case "smoking": return getString(R.string.match_field_smoking);
            case "pets": return getString(R.string.match_field_pets);
            case "gender": return getString(R.string.match_field_gender);
            default: return field;
        }
    }

    private String join(List<String> values) {
        StringBuilder result = new StringBuilder();
        for (String value : values) {
            if (result.length() > 0) result.append(", ");
            result.append(value);
        }
        return result.toString();
    }

    private void openChat(MatchEngine.Result result) {
        Intent intent = new Intent(requireContext(), ChatActivity.class);
        intent.putExtra(ChatActivity.EXTRA_OTHER_UID, result.id);
        intent.putExtra(ChatActivity.EXTRA_OTHER_NAME, nameOf(result));
        boolean hasHousehold = householdId != null && !householdId.isEmpty();
        String draft = hasHousehold
                ? getString(R.string.match_invite_draft, nameOf(result), householdId)
                : getString(R.string.match_start_chat_draft, nameOf(result));
        intent.putExtra(ChatActivity.EXTRA_DRAFT, draft);
        startActivity(intent);
    }

    private String nameOf(MatchEngine.Result result) {
        return result.name.isEmpty() ? getString(R.string.unnamed_user) : result.name;
    }

    private static String value(Object value) {
        return value == null ? null : value.toString().trim();
    }

    private void showMatchingFieldsDialog() {
        String[] labels = new String[MatchEngine.MATCHING_FIELDS.size()];
        boolean[] checked = new boolean[labels.length];
        for (int i = 0; i < checked.length; i++) {
            labels[i] = fieldLabel(MatchEngine.MATCHING_FIELDS.get(i));
            checked[i] = enabledFields.contains(MatchEngine.MATCHING_FIELDS.get(i));
        }

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.matches_fields_title)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.action_apply, null)
                .setNegativeButton(R.string.action_cancel, null)
                .create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Set<String> chosen = new LinkedHashSet<>();
            for (int i = 0; i < checked.length; i++) {
                if (checked[i]) chosen.add(MatchEngine.MATCHING_FIELDS.get(i));
            }
            // With no fields there is nothing to compare, so don't allow it.
            if (chosen.isEmpty()) {
                Toast.makeText(requireContext(), R.string.matches_choose_one, Toast.LENGTH_SHORT).show();
                return;
            }
            enabledFields = chosen;
            requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putStringSet(KEY_FIELDS, new HashSet<>(chosen)).apply();
            dialog.dismiss();
            loadMatches();
        }));
        dialog.show();
    }
    private void showError() {
        if (isAdded() && getView() != null) status.setText(R.string.matches_error);
    }
}
