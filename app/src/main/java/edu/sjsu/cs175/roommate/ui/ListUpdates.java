package edu.sjsu.cs175.roommate.ui;

import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** Replaces a list's rows and tells the adapter only about the rows that changed. */
public final class ListUpdates {

    private ListUpdates() {
    }

    /**
     * @param sameItem    true when two rows are the same item (usually the same ID)
     * @param sameContent true when that item looks the same on screen
     */
    public static <T> void replace(RecyclerView.Adapter<?> adapter, List<T> rows, List<T> newRows,
                                   BiPredicate<T, T> sameItem, BiPredicate<T, T> sameContent) {
        List<T> oldRows = new ArrayList<>(rows);
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return oldRows.size();
            }

            @Override
            public int getNewListSize() {
                return newRows.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return sameItem.test(oldRows.get(oldPosition), newRows.get(newPosition));
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return sameContent.test(oldRows.get(oldPosition), newRows.get(newPosition));
            }
        });
        rows.clear();
        rows.addAll(newRows);
        diff.dispatchUpdatesTo(adapter);
    }
}
