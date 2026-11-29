package edu.sjsu.cs175.roommate.chat;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ChatIdsTest {

    @Test
    public void sameIdForEitherOrder() {
        assertEquals(ChatIds.between("alice", "bob"), ChatIds.between("bob", "alice"));
        assertEquals("alice_bob", ChatIds.between("bob", "alice"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsSelfChat() {
        ChatIds.between("alice", "alice");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingId() {
        ChatIds.between("alice", null);
    }
}
