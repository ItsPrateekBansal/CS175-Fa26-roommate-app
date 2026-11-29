package edu.sjsu.cs175.roommate.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.data.FirestoreSchema;
import edu.sjsu.cs175.roommate.databinding.FragmentChatBinding;
import edu.sjsu.cs175.roommate.matching.MatchEngine;

/** Lists matched roommates. Tapping one opens a one-to-one chat. */
public class ChatFragment extends Fragment {

    private FragmentChatBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentChatBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        loadContacts();
    }

    private void loadContacts() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            showStatus(R.string.error_signed_out);
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection(FirestoreSchema.USERS).document(user.getUid()).get()
                .addOnSuccessListener(profile -> {
                    if (binding == null) return;
                    Map<String, Object> mine = profile.getData();
                    if (mine == null) {
                        showStatus(R.string.chat_need_profile);
                        return;
                    }
                    db.collection(FirestoreSchema.USERS).get().addOnSuccessListener(snapshot -> {
                        if (binding == null) return;
                        List<MatchEngine.Result> matches = new ArrayList<>();
                        for (DocumentSnapshot candidate : snapshot.getDocuments()) {
                            if (candidate.getId().equals(user.getUid())
                                    || candidate.getData() == null) continue;
                            MatchEngine.Result r = MatchEngine.compare(
                                    candidate.getId(), mine, candidate.getData());
                            if (r.compared > 0) matches.add(r);
                        }
                        MatchEngine.sort(matches);
                        showContacts(matches);
                    }).addOnFailureListener(e -> showStatus(R.string.error_chat_load));
                })
                .addOnFailureListener(e -> showStatus(R.string.error_chat_load));
    }

    private void showContacts(List<MatchEngine.Result> matches) {
        binding.progress.setVisibility(View.GONE);
        binding.statusText.setText(matches.isEmpty()
                ? R.string.chat_no_matches : R.string.chat_pick_match);
        List<String> rows = new ArrayList<>();
        for (MatchEngine.Result r : matches) {
            rows.add(getString(R.string.chat_contact_row, r.name, r.percentage()));
        }
        binding.contactList.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_1, rows));
        binding.contactList.setOnItemClickListener((parent, v, position, id) -> {
            MatchEngine.Result r = matches.get(position);
            Intent intent = new Intent(requireContext(), ChatActivity.class);
            intent.putExtra(ChatActivity.EXTRA_OTHER_UID, r.id);
            intent.putExtra(ChatActivity.EXTRA_OTHER_NAME, r.name);
            startActivity(intent);
        });
    }

    private void showStatus(int message) {
        if (binding == null) return;
        binding.progress.setVisibility(View.GONE);
        binding.statusText.setText(message);
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
