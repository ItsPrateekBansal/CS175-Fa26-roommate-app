package edu.sjsu.cs175.roommate.chores;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.List;

/** Chooses which chores to remind a user about: theirs, not done, due in the next 7 days. */
public final class ReminderPicker {
    public static final int WINDOW_DAYS = 7;

    private ReminderPicker() { }

    public static final class Item {
        public final String id, title, assignedTo;
        public final long dueMillis;
        public final boolean completed;

        public Item(String id, String title, String assignedTo, long dueMillis, boolean completed) {
            this.id = id;
            this.title = title;
            this.assignedTo = assignedTo;
            this.dueMillis = dueMillis;
            this.completed = completed;
        }
    }

    /** True if the item is due on the same calendar day as {@code nowMillis}. */
    public static boolean isDueToday(Item item, long nowMillis) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        a.setTimeInMillis(item.dueMillis);
        b.setTimeInMillis(nowMillis);
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    /** Items for {@code uid} due from the start of today up to {@link #WINDOW_DAYS} days ahead, soonest first. */
    public static List<Item> dueSoon(List<Item> items, String uid, long nowMillis) {
        Calendar day = Calendar.getInstance();
        day.setTimeInMillis(nowMillis);
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        long from = day.getTimeInMillis();
        day.add(Calendar.DAY_OF_MONTH, WINDOW_DAYS);
        long to = day.getTimeInMillis();

        List<Item> result = new ArrayList<>();
        if (uid == null) return result;
        for (Item item : items) {
            if (item == null || item.completed || !uid.equals(item.assignedTo)) continue;
            if (item.dueMillis >= from && item.dueMillis < to) result.add(item);
        }
        result.sort(Comparator.comparingLong(i -> i.dueMillis));
        return result;
    }
}
