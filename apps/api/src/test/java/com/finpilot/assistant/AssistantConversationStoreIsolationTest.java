package com.finpilot.assistant;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AssistantConversationStoreIsolationTest {

    @Test
    void isolatesUsersAgainstHijackAndCrossUserDeletion() {
        AssistantConversationStore store = new AssistantConversationStore();
        UUID owner = UUID.randomUUID();
        UUID attacker = UUID.randomUUID();

        AssistantConversationStore.Conversation conversation = store.open(owner, null);
        store.append(conversation, "my income is 80000", "synthetic response");

        ResponseStatusException openErr = assertThrows(
                ResponseStatusException.class,
                () -> store.open(attacker, conversation.id));
        assertEquals(404, openErr.getStatusCode().value());

        ResponseStatusException deleteErr = assertThrows(
                ResponseStatusException.class,
                () -> store.delete(attacker, conversation.id));
        assertEquals(404, deleteErr.getStatusCode().value());

        // Owner still retains access after rejected cross-user attempts.
        assertEquals(1, store.context(store.open(owner, conversation.id), "next").size());

        // Owner deletion clears the conversation cleanly.
        store.delete(owner, conversation.id);
        ResponseStatusException afterDelete = assertThrows(
                ResponseStatusException.class,
                () -> store.open(owner, conversation.id));
        assertEquals(404, afterDelete.getStatusCode().value());
    }
}
