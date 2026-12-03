package edu.sjsu.cs175.roommate.expenses;

import android.content.Context;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import edu.sjsu.cs175.roommate.R;
import edu.sjsu.cs175.roommate.data.model.Expense;
import edu.sjsu.cs175.roommate.databinding.ItemExpenseBinding;
import edu.sjsu.cs175.roommate.ui.ListUpdates;

public class ExpenseAdapter extends RecyclerView.Adapter<ExpenseAdapter.Holder> {

    /** An expense plus its Firestore document ID. */
    public static final class Row {
        public final String id;
        public final Expense expense;

        public Row(String id, Expense expense) {
            this.id = id;
            this.expense = expense;
        }
    }

    public interface OnLongPress {
        void onLongPress(Row row);
    }

    public static final String SPLIT_SETTLEMENT = "settlement";

    private static final NumberFormat MONEY = NumberFormat.getCurrencyInstance(Locale.US);

    private final List<Row> rows = new ArrayList<>();
    private final OnLongPress onLongPress;
    private Map<String, String> names;
    private String currentUid;

    public ExpenseAdapter(OnLongPress onLongPress) {
        this.onLongPress = onLongPress;
    }

    public void submit(List<Row> newRows, Map<String, String> names, String currentUid) {
        boolean namesChanged = !Objects.equals(this.names, names)
                || !Objects.equals(this.currentUid, currentUid);
        // Copied, so a later change to the caller's map is noticed next time.
        this.names = names == null ? null : new HashMap<>(names);
        this.currentUid = currentUid;
        ListUpdates.replace(this, rows, newRows, (a, b) -> a.id.equals(b.id),
                (a, b) -> sameContent(a.expense, b.expense));
        // Names appear on every row, so redraw them all when a name arrives.
        if (namesChanged) notifyItemRangeChanged(0, rows.size());
    }

    private static boolean sameContent(Expense a, Expense b) {
        return Objects.equals(a.getTitle(), b.getTitle())
                && Objects.equals(a.getAmount(), b.getAmount())
                && Objects.equals(a.getPaidBy(), b.getPaidBy())
                && Objects.equals(a.getSplitType(), b.getSplitType())
                && Objects.equals(a.getShares(), b.getShares())
                && Objects.equals(a.getCreatedAt(), b.getCreatedAt());
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemExpenseBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Row row = rows.get(position);
        Expense e = row.expense;
        ItemExpenseBinding b = holder.binding;

        b.title.setText(e.getTitle());
        b.amount.setText(MONEY.format(e.getAmount() == null ? 0 : e.getAmount()));

        String payer = e.getPaidBy() != null && e.getPaidBy().equals(currentUid)
                ? b.getRoot().getContext().getString(R.string.you)
                : nameOf(b.getRoot().getContext(), e.getPaidBy());
        String date = e.getCreatedAt() == null ? ""
                : DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMd"), e.getCreatedAt().toDate()).toString();
        String split = "custom".equals(e.getSplitType())
                ? b.getRoot().getContext().getString(R.string.split_custom)
                : b.getRoot().getContext().getString(R.string.split_equal);
        if (SPLIT_SETTLEMENT.equals(e.getSplitType()) && e.getShares() != null
                && !e.getShares().isEmpty()) {
            // A recorded payment: "Aryan paid you · Dec 2".
            String receiverId = e.getShares().keySet().iterator().next();
            String receiver = receiverId.equals(currentUid)
                    ? b.getRoot().getContext().getString(R.string.you_lowercase)
                    : nameOf(b.getRoot().getContext(), receiverId);
            b.subtitle.setText(b.getRoot().getContext()
                    .getString(R.string.settlement_subtitle, payer, receiver, date));
        } else {
            b.subtitle.setText(b.getRoot().getContext()
                    .getString(R.string.expense_subtitle, payer, date, split));
        }

        b.getRoot().setOnLongClickListener(v -> {
            onLongPress.onLongPress(row);
            return true;
        });
    }

    private String nameOf(Context context, String uid) {
        String name = names == null ? null : names.get(uid);
        return name == null ? context.getString(R.string.former_member) : name;
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final ItemExpenseBinding binding;

        Holder(ItemExpenseBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
