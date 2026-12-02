package edu.sjsu.cs175.roommate.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.chat.ChatIds;
import edu.sjsu.cs175.roommate.chat.ChatNotifier;
import edu.sjsu.cs175.roommate.data.FirestoreSchema;
import edu.sjsu.cs175.roommate.data.model.Message;
import edu.sjsu.cs175.roommate.databinding.ActivityChatBinding;
import edu.sjsu.cs175.roommate.databinding.ItemMessageBinding;

/** One-to-one chat with another user. Messages update live. */
public class ChatActivity extends AppCompatActivity {

    public static final String EXTRA_OTHER_UID = "other_uid";
    public static final String EXTRA_OTHER_NAME = "other_name";
    public static final String EXTRA_DRAFT = "draft";

    private ActivityChatBinding binding;
    private FirebaseFirestore db;
    private FirebaseUser user;
    private String otherUid;
    private String chatId;
    private ListenerRegistration listener;
    private final MessageAdapter adapter = new MessageAdapter();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        user = FirebaseAuth.getInstance().getCurrentUser();
        otherUid = getIntent().getStringExtra(EXTRA_OTHER_UID);
        if (user == null || TextUtils.isEmpty(otherUid) || otherUid.equals(user.getUid())) {
            finish();
            return;
        }
        String otherName = getIntent().getStringExtra(EXTRA_OTHER_NAME);
        setTitle(TextUtils.isEmpty(otherName) ? getString(R.string.title_chat) : otherName);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        db = FirebaseFirestore.getInstance();
        chatId = ChatIds.between(user.getUid(), otherUid);

        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setStackFromEnd(true);
        binding.messageList.setLayoutManager(layoutManager);
        binding.messageList.setAdapter(adapter);
        String draft = getIntent().getStringExtra(EXTRA_DRAFT);
        if (!TextUtils.isEmpty(draft)) {
            binding.messageInput.setText(draft);
            binding.messageInput.setSelection(binding.messageInput.length());
        }
        binding.sendButton.setOnClickListener(v -> send());
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (chatId == null) return;
        listener = db.collection(FirestoreSchema.MESSAGES)
                .whereEqualTo("chatId", chatId)
                .whereArrayContains("participantIds", user.getUid())
                .addSnapshotListener(this::onMessages);
        ChatNotifier.setOpenChat(chatId);
        ChatNotifier.onScreenStarted(this);
    }

    @Override
    protected void onStop() {
        if (listener != null) listener.remove();
        listener = null;
        if (chatId != null) {
            ChatNotifier.setOpenChat(null);
            ChatNotifier.onScreenStopped();
        }
        super.onStop();
    }

    private void onMessages(@Nullable QuerySnapshot snapshot, @Nullable Exception error) {
        if (error != null || snapshot == null) {
            Toast.makeText(this, R.string.error_chat_load, Toast.LENGTH_LONG).show();
            return;
        }
        List<Message> messages = new ArrayList<>();
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            Message m = doc.toObject(Message.class,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE);
            if (m != null && m.getText() != null) messages.add(m);
        }
        // Sorted here so the query needs no composite index.
        messages.sort(Comparator.comparing(Message::getCreatedAt,
                Comparator.nullsLast(Comparator.naturalOrder())));
        adapter.submit(messages);
        binding.emptyText.setVisibility(messages.isEmpty() ? View.VISIBLE : View.GONE);
        if (!messages.isEmpty()) {
            binding.messageList.scrollToPosition(messages.size() - 1);
            Message newest = messages.get(messages.size() - 1);
            if (newest.getCreatedAt() != null) {
                // Everything on screen has been read: no notifications for it.
                ChatNotifier.markSeen(this, user.getUid(), chatId,
                        newest.getCreatedAt().toDate().getTime());
            }
        }
    }

    private void send() {
        CharSequence raw = binding.messageInput.getText();
        String text = raw == null ? "" : raw.toString().trim();
        if (text.isEmpty()) return;

        Map<String, Object> data = new HashMap<>();
        data.put("chatId", chatId);
        data.put("participantIds", Arrays.asList(user.getUid(), otherUid));
        data.put("senderId", user.getUid());
        data.put("text", text);
        data.put("createdAt", FieldValue.serverTimestamp());
        db.collection(FirestoreSchema.MESSAGES).add(data)
                .addOnFailureListener(e ->
                        Toast.makeText(this, R.string.error_send, Toast.LENGTH_SHORT).show());
        binding.messageInput.setText(null);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private final class MessageAdapter extends RecyclerView.Adapter<MessageAdapter.Holder> {
        private final List<Message> messages = new ArrayList<>();

        void submit(List<Message> newMessages) {
            messages.clear();
            messages.addAll(newMessages);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(ItemMessageBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Message m = messages.get(position);
            boolean mine = user.getUid().equals(m.getSenderId());
            ItemMessageBinding b = holder.binding;

            b.messageText.setText(m.getText());
            b.messageText.setBackgroundResource(mine
                    ? R.drawable.bg_bubble_mine : R.drawable.bg_bubble_other);
            b.messageText.setTextColor(ContextCompat.getColor(ChatActivity.this,
                    mine ? R.color.on_primary : R.color.bubble_other_text));
            b.timeText.setText(m.getCreatedAt() == null ? ""
                    : DateFormat.getTimeFormat(ChatActivity.this).format(m.getCreatedAt().toDate()));

            int gravity = mine ? Gravity.END : Gravity.START;
            b.row.setGravity(gravity);
            ((LinearLayout.LayoutParams) b.messageText.getLayoutParams()).gravity = gravity;
            ((LinearLayout.LayoutParams) b.timeText.getLayoutParams()).gravity = gravity;

            // Long-press a message to copy it.
            b.messageText.setOnLongClickListener(v -> {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                clipboard.setPrimaryClip(ClipData.newPlainText("Message", m.getText()));
                // Android 13+ shows its own "Copied" confirmation.
                if (Build.VERSION.SDK_INT < 33) {
                    Toast.makeText(ChatActivity.this, R.string.chat_copied, Toast.LENGTH_SHORT).show();
                }
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return messages.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final ItemMessageBinding binding;

            Holder(ItemMessageBinding binding) {
                super(binding.getRoot());
                this.binding = binding;
            }
        }
    }
}
