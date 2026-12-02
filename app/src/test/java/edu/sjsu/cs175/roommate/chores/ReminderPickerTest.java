package edu.sjsu.cs175.roommate.chores;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

import org.junit.Test;

public class ReminderPickerTest {

    private static long at(int month, int day, int hour) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, month, day, hour, 0);
        return c.getTimeInMillis();
    }

    private static final long NOW = at(Calendar.NOVEMBER, 29, 15);

    @Test
    public void keepsOnlyMyOpenChoresInTheNextWeek() {
        List<ReminderPicker.Item> items = Arrays.asList(
                new ReminderPicker.Item("later", "Trash", "me", at(Calendar.DECEMBER, 3, 12), false),
                new ReminderPicker.Item("today", "Dishes", "me", at(Calendar.NOVEMBER, 29, 12), false),
                new ReminderPicker.Item("done", "Sweep", "me", at(Calendar.NOVEMBER, 30, 12), true),
                new ReminderPicker.Item("other", "Laundry", "you", at(Calendar.NOVEMBER, 30, 12), false),
                new ReminderPicker.Item("past", "Mop", "me", at(Calendar.NOVEMBER, 28, 12), false),
                new ReminderPicker.Item("far", "Fridge", "me", at(Calendar.DECEMBER, 6, 12), false));

        List<ReminderPicker.Item> due = ReminderPicker.dueSoon(items, "me", NOW);

        assertEquals(2, due.size());
        assertEquals("today", due.get(0).id);
        assertEquals("later", due.get(1).id);
    }

    @Test
    public void lastDayOfWindowIncluded() {
        List<ReminderPicker.Item> items = Arrays.asList(
                new ReminderPicker.Item("edge", "Trash", "me", at(Calendar.DECEMBER, 5, 23), false));
        assertEquals(1, ReminderPicker.dueSoon(items, "me", NOW).size());
    }

    @Test
    public void nobodySignedInGetsNothing() {
        List<ReminderPicker.Item> items = Arrays.asList(
                new ReminderPicker.Item("a", "Trash", "me", at(Calendar.NOVEMBER, 30, 12), false));
        assertEquals(0, ReminderPicker.dueSoon(items, null, NOW).size());
    }

    @Test
    public void dueTodayOnlyOnTheSameDay() {
        ReminderPicker.Item today = new ReminderPicker.Item("t", "Dishes", "me", at(Calendar.NOVEMBER, 29, 12), false);
        ReminderPicker.Item tomorrow = new ReminderPicker.Item("m", "Dishes", "me", at(Calendar.NOVEMBER, 30, 0), false);
        assertEquals(true, ReminderPicker.isDueToday(today, NOW));
        assertEquals(false, ReminderPicker.isDueToday(tomorrow, NOW));
    }
}
