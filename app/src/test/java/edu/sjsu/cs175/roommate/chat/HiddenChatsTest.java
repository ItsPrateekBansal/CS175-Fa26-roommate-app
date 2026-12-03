package edu.sjsu.cs175.roommate.chat;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.Map;

public class HiddenChatsTest {

    private final Map<String, Long> hidden = Collections.singletonMap("a_b", 1000L);

    @Test
    public void messagesUpToTheDeleteTimeAreHidden() {
        assertTrue(HiddenChats.isHidden(hidden, "a_b", 999L));
        assertTrue(HiddenChats.isHidden(hidden, "a_b", 1000L));
    }

    @Test
    public void newerMessagesBringTheChatBack() {
        assertFalse(HiddenChats.isHidden(hidden, "a_b", 1001L));
    }

    @Test
    public void otherChatsAreNotAffected() {
        assertFalse(HiddenChats.isHidden(hidden, "a_c", 500L));
        assertFalse(HiddenChats.isHidden(hidden, null, 500L));
    }
}
