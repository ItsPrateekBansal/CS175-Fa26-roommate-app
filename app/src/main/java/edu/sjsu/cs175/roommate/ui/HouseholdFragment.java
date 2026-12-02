package edu.sjsu.cs175.roommate.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.data.FirestoreSchema;
import edu.sjsu.cs175.roommate.data.HouseholdRepository;
import edu.sjsu.cs175.roommate.data.model.Household;
import edu.sjsu.cs175.roommate.databinding.FragmentHouseholdBinding;

/** Landing screen: your household, its join code and members, and a way to find roommates. */
public class HouseholdFragment extends Fragment {

    private FragmentHouseholdBinding binding;
    private FirebaseFirestore db;
    private String uid;
    private String householdId;
    private String displayName;
    private ListenerRegistration userListener;
    private ListenerRegistration householdListener;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHouseholdBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        db = FirebaseFirestore.getInstance();
        uid = FirebaseAuth.getInstance().getUid();

        binding.findRoommatesButton.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), MatchesActivity.class)));
        binding.joinButton.setOnClickListener(v -> promptJoin());
        binding.createButton.setOnClickListener(v -> confirmCreate());
        binding.householdCode.setOnClickListener(v -> copyCode());

        if (uid == null) {
            binding.progress.setVisibility(View.GONE);
            return;
        }
        // Watch the profile so joining from Expenses or a new household shows up here too.
        userListener = db.collection(FirestoreSchema.USERS).document(uid)
                .addSnapshotListener((doc, error) -> {
                    if (binding == null) return;
                    if (error != null || doc == null) {
                        binding.progress.setVisibility(View.GONE);
                        toast(R.string.error_household_load);
                        return;
                    }
                    displayName = doc.getString("displayName");
                    String id = doc.getString("householdId");
                    if (TextUtils.equals(id, householdId) && householdListener != null) return;
                    householdId = id;
                    listenToHousehold();
                });
    }

    private void listenToHousehold() {
        if (householdListener != null) householdListener.remove();
        householdListener = null;
        if (TextUtils.isEmpty(householdId)) {
            showNoHousehold();
            return;
        }
        householdListener = db.collection(FirestoreSchema.HOUSEHOLDS).document(householdId)
                .addSnapshotListener((doc, error) -> {
                    if (binding == null) return;
                    if (error != null || doc == null || !doc.exists()) {
                        showNoHousehold();
                        return;
                    }
                    Household household = doc.toObject(Household.class);
                    if (household == null) {
                        showNoHousehold();
                        return;
                    }
                    binding.progress.setVisibility(View.GONE);
                    binding.noHouseholdText.setVisibility(View.GONE);
                    binding.contentGroup.setVisibility(View.VISIBLE);
                    binding.householdName.setText(household.getName());
                    binding.householdCode.setText(getString(R.string.household_code, householdId));
                    loadMembers(household.getMemberIds());
                });
    }

    private void loadMembers(List<String> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            binding.memberList.setText(null);
            return;
        }
        List<String> ids = memberIds.size() > 30 ? memberIds.subList(0, 30) : memberIds;
        db.collection(FirestoreSchema.USERS).whereIn(FieldPath.documentId(), new ArrayList<>(ids))
                .get()
                .addOnSuccessListener(result -> {
                    if (binding == null) return;
                    StringBuilder text = new StringBuilder();
                    for (DocumentSnapshot u : result.getDocuments()) {
                        String name = u.getString("displayName");
                        if (name == null) name = getString(R.string.unnamed_user);
                        if (u.getId().equals(uid)) name = getString(R.string.member_you, name);
                        if (text.length() > 0) text.append('\n');
                        text.append("• ").append(name);
                    }
                    binding.memberList.setText(text);
                });
    }

    private void showNoHousehold() {
        binding.progress.setVisibility(View.GONE);
        binding.contentGroup.setVisibility(View.GONE);
        binding.noHouseholdText.setVisibility(View.VISIBLE);
    }

    private void promptJoin() {
        Context context = requireContext();
        EditText input = new EditText(context);
        input.setHint(R.string.hint_household_code);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        FrameLayout box = new FrameLayout(context);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, 0, pad, 0);
        box.addView(input);

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.join_with_code)
                .setMessage(TextUtils.isEmpty(householdId) ? null : getString(R.string.join_leaves_current))
                .setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.join_household, (d, w) -> {
                    String code = input.getText().toString().trim();
                    if (code.isEmpty()) return;
                    binding.progress.setVisibility(View.VISIBLE);
                    HouseholdRepository.join(uid, code)
                            .addOnSuccessListener(id -> toast(R.string.household_joined))
                            .addOnFailureListener(e -> {
                                if (binding != null) binding.progress.setVisibility(View.GONE);
                                toast(e instanceof IllegalArgumentException
                                        ? R.string.error_bad_code : R.string.error_generic);
                            });
                })
                .show();
    }

    private void confirmCreate() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.create_new_household)
                .setMessage(TextUtils.isEmpty(householdId)
                        ? getString(R.string.create_household_body)
                        : getString(R.string.create_leaves_current))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.create_household, (d, w) -> {
                    String name = TextUtils.isEmpty(displayName)
                            ? getString(R.string.default_household_name)
                            : getString(R.string.household_name_for, displayName);
                    binding.progress.setVisibility(View.VISIBLE);
                    HouseholdRepository.create(uid, name)
                            .addOnFailureListener(e -> {
                                if (binding != null) binding.progress.setVisibility(View.GONE);
                                toast(R.string.error_generic);
                            });
                })
                .show();
    }

    private void copyCode() {
        if (householdId == null) return;
        ClipboardManager clipboard = (ClipboardManager)
                requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("Household code", householdId));
        if (Build.VERSION.SDK_INT < 33) toast(R.string.code_copied);
    }

    private void toast(int message) {
        if (getContext() != null) Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onDestroyView() {
        if (userListener != null) userListener.remove();
        if (householdListener != null) householdListener.remove();
        userListener = null;
        householdListener = null;
        binding = null;
        super.onDestroyView();
    }
}
