package com.finpilot.assistant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
class AssistantConversationStoreJdbcTest {
    @Autowired JdbcTemplate jdbc;

    @Test
    void sharesConversationsAcrossInstancesAndIsolatesUsersInJdbcMode() {
        UUID owner = UUID.randomUUID();
        UUID attacker = UUID.randomUUID();
        jdbc.update("INSERT INTO finpilot.app_users (id, email, password_hash) VALUES (?, ?, ?)",
                owner, "jdbc-owner-" + owner + "@example.com", "hash");
        jdbc.update("INSERT INTO finpilot.app_users (id, email, password_hash) VALUES (?, ?, ?)",
                attacker, "jdbc-attacker-" + attacker + "@example.com", "hash");

        AssistantConversationStore replicaA = new AssistantConversationStore(jdbc, "jdbc");
        AssistantConversationStore replicaB = new AssistantConversationStore(jdbc, "jdbc");

        AssistantConversationStore.Conversation created = replicaA.open(owner, null);
        replicaA.append(created, "Plan 10k SIP", "Illustrative projection only.");

        // Second instance (simulating another API replica) reads the persisted turns.
        AssistantConversationStore.Conversation loaded = replicaB.open(owner, created.id);
        assertEquals(1, replicaB.context(loaded, "follow-up").size());
        assertEquals("Plan 10k SIP", replicaB.context(loaded, "follow-up").getFirst().user());

        // Cross-user hijack and deletion are denied.
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> replicaB.open(attacker, created.id)).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> replicaB.delete(attacker, created.id)).getStatusCode().value());

        // Owner deletion clears row across replicas.
        replicaB.delete(owner, created.id);
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> replicaA.open(owner, created.id)).getStatusCode().value());
    }
}
