package edu.sjsu.cs175.roommate.chat;

/** Builds the id shared by both people in a one-to-one chat. */
public final class ChatIds {
    private ChatIds() { }

    /** Same result no matter which user is passed first. */
    public static String between(String uidA, String uidB) {
        if (uidA == null || uidB == null || uidA.isEmpty() || uidB.isEmpty()) {
            throw new IllegalArgumentException("Both user ids are required");
        }
        if (uidA.equals(uidB)) {
            throw new IllegalArgumentException("Cannot chat with yourself");
        }
        return uidA.compareTo(uidB) < 0 ? uidA + "_" + uidB : uidB + "_" + uidA;
    }
}
