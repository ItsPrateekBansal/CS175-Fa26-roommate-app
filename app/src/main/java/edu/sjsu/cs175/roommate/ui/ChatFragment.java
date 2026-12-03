package edu.sjsu.cs175.roommate.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.SimpleAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.chat.ChatIds;
import edu.sjsu.cs175.roommate.chat.HiddenChats;
import edu.sjsu.cs175.roommate.data.FirestoreSchema;
import edu.sjsu.cs175.roommate.databinding.FragmentChatBinding;

/** People you've chatted with, newest conversation first. Updates live. */
public class ChatFragment extends Fragment {

    private FragmentChatBinding binding;
    private ListenerRegistration listener;
    private ListenerRegistration userListener;
    private String uid;
    private QuerySnapshot lastMessages;
    /** Chat ID -> messages at or before this time are hidden for this user. */
    private Map<String, Long> hidden = new HashMap<>();
    /** User ID -> display name. Deleted profiles map to the "Deleted user" label. */
    private final Map<String, String> names = new HashMap<>();
    private final List<Conversation> conversations = new ArrayList<>();

    private static final class Conversation {
        String otherUid;
        String lastText;
        boolean lastFromMe;
        long lastMillis;
    }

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
        binding.findRoommatesButton.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), MatchesActivity.class)));
        binding.contactList.setOnItemClickListener((parent, v, position, id) -> {
            Conversation c = conversations.get(position);
            Intent intent = new Intent(requireContext(), ChatActivity.class);
            intent.putExtra(ChatActivity.EXTRA_OTHER_UID, c.otherUid);
            intent.putExtra(ChatActivity.EXTRA_OTHER_NAME, names.get(c.otherUid));
            startActivity(intent);
        });
        binding.contactList.setOnItemLongClickListener((parent, v, position, id) -> {
            confirmDelete(conversations.get(position));
            return true;
        });

        uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            binding.progress.setVisibility(View.GONE);
            showEmpty(R.string.error_signed_out);
            return;
        }
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        userListener = db.collection(FirestoreSchema.USERS).document(uid)
                .addSnapshotListener((doc, error) -> {
                    if (binding == null || doc == null) return;
                    hidden = HiddenChats.read(doc);
                    if (lastMessages != null) onMessages(lastMessages, null);
                });
        // Only one filter and no orderBy, so Firestore needs no custom index.
        listener = db.collection(FirestoreSchema.MESSAGES)
                .whereArrayContains("participantIds", uid)
                .addSnapshotListener(this::onMessages);
    }

    private void onMessages(@Nullable QuerySnapshot snapshot, @Nullable Exception error) {
        if (binding == null) return;
        binding.progress.setVisibility(View.GONE);
        if (error != null || snapshot == null) {
            showEmpty(R.string.error_chat_load);
            return;
        }
        lastMessages = snapshot;
        Map<String, Conversation> byOther = new LinkedHashMap<>();
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            Object raw = doc.get("participantIds");
            if (!(raw instanceof List)) continue;
            String other = null;
            for (Object p : (List<?>) raw) {
                if (p instanceof String && !p.equals(uid)) other = (String) p;
            }
            if (other == null) continue;
            Timestamp at = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
            long millis = at == null ? Long.MAX_VALUE : at.toDate().getTime();
            if (HiddenChats.isHidden(hidden, doc.getString("chatId"), millis)) continue;
            Conversation c = byOther.get(other);
            if (c == null) {
                c = new Conversation();
                c.otherUid = other;
                c.lastMillis = Long.MIN_VALUE;
                byOther.put(other, c);
            }
            if (millis >= c.lastMillis) {
                c.lastMillis = millis;
                c.lastText = doc.getString("text");
                c.lastFromMe = uid.equals(doc.getString("senderId"));
            }
        }
        conversations.clear();
        conversations.addAll(byOther.values());
        conversations.sort((a, b) -> Long.compare(b.lastMillis, a.lastMillis));

        if (conversations.isEmpty()) {
            showEmpty(R.string.chat_none_yet);
            binding.deleteHint.setVisibility(View.GONE);
            binding.contactList.setAdapter(null);
            return;
        }
        binding.emptyGroup.setVisibility(View.GONE);
        binding.deleteHint.setVisibility(View.VISIBLE);
        render();
        loadMissingNames();
    }

    private void confirmDelete(Conversation c) {
        String name = names.get(c.otherUid);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.chat_delete_title)
                .setMessage(getString(R.string.chat_delete_message,
                        name == null ? getString(R.string.unnamed_user) : name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.delete, (d, w) ->
                        HiddenChats.hide(uid, ChatIds.between(uid, c.otherUid), c.lastMillis)
                                .addOnFailureListener(e -> {
                                    if (getContext() != null) {
                                        Toast.makeText(getContext(), R.string.error_generic,
                                                Toast.LENGTH_SHORT).show();
                                    }
                                }))
                .show();
    }

    private void loadMissingNames() {
        List<String> missing = new ArrayList<>();
        for (Conversation c : conversations) {
            if (!names.containsKey(c.otherUid) && missing.size() < 30) missing.add(c.otherUid);
        }
        if (missing.isEmpty()) return;
        // Ask the server first: only it can say a profile is really gone.
        FirebaseFirestore.getInstance().collection(FirestoreSchema.USERS)
                .whereIn(FieldPath.documentId(), missing).get(Source.SERVER)
                .addOnSuccessListener(result -> onNames(result, missing, true))
                .addOnFailureListener(e -> FirebaseFirestore.getInstance()
                        .collection(FirestoreSchema.USERS)
                        .whereIn(FieldPath.documentId(), missing).get(Source.CACHE)
                        .addOnSuccessListener(result -> onNames(result, missing, false)));
    }

    private void onNames(QuerySnapshot result, List<String> requested, boolean fromServer) {
        if (binding == null) return;
        for (DocumentSnapshot u : result.getDocuments()) {
            String name = u.getString("displayName");
            names.put(u.getId(), name == null ? getString(R.string.unnamed_user) : name);
        }
        if (fromServer) {
            for (String id : requested) {
                if (!names.containsKey(id)) names.put(id, getString(R.string.deleted_user));
            }
        }
        render();
    }

    private void render() {
        List<Map<String, String>> rows = new ArrayList<>();
        for (Conversation c : conversations) {
            Map<String, String> row = new HashMap<>();
            String name = names.get(c.otherUid);
            row.put("name", name == null ? "…" : name);
            String text = c.lastText == null ? "" : c.lastText;
            row.put("last", c.lastFromMe ? getString(R.string.chat_you_prefix, text) : text);
            rows.add(row);
        }
        binding.contactList.setAdapter(new SimpleAdapter(requireContext(), rows,
                android.R.layout.simple_list_item_2, new String[]{"name", "last"},
                new int[]{android.R.id.text1, android.R.id.text2}));
    }

    private void showEmpty(int message) {
        binding.statusText.setText(message);
        binding.emptyGroup.setVisibility(View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        if (listener != null) listener.remove();
        if (userListener != null) userListener.remove();
        listener = null;
        userListener = null;
        binding = null;
        super.onDestroyView();
    }
}
