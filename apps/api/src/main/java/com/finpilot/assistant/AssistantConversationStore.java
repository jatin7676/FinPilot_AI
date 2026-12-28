package com.finpilot.assistant;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finpilot.assistant.AssistantDtos.ChatTurn;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Short-lived conversation context store.
 * Defaults to process-local memory (nothing written to database or logs); set ASSISTANT_STORE=jdbc
 * for multi-replica deployments sharing PostgreSQL with automatic 30-minute TTL cleanup.
 */
@Component
class AssistantConversationStore {
    private static final long IDLE_TTL_SECONDS = 30 * 60;
    private static final int MAX_TURNS = 6;
    private static final int MAX_CONTEXT_CHARS = 24_000;
    private static final int MAX_ACTIVE_CONVERSATIONS = 2_000;
    private static final TypeReference<List<ChatTurn>> TURNS_TYPE = new TypeReference<>() {};

    private final ConcurrentHashMap<UUID, Conversation> conversations = new ConcurrentHashMap<>();
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();
    private final boolean jdbcMode;

    /** In-memory constructor retained for unit tests and single-node defaults. */
    AssistantConversationStore() {
        this(null, "memory");
    }

    @Autowired
    AssistantConversationStore(JdbcTemplate jdbc,
            @Value("${finpilot.assistant.store:memory}") String mode) {
        this.jdbcMode = jdbc != null && "jdbc".equalsIgnoreCase(mode == null ? "" : mode.trim());
        this.jdbc = this.jdbcMode ? jdbc : null;
    }

    Conversation open(UUID userId, UUID conversationId) {
        if (jdbcMode) return openJdbc(userId, conversationId);
        purgeExpired();
        if (conversationId == null) {
            if (conversations.size() >= MAX_ACTIVE_CONVERSATIONS) evictOldest();
            Conversation created = new Conversation(UUID.randomUUID(), userId);
            conversations.put(created.id, created);
            return created;
        }
        Conversation existing = conversations.get(conversationId);
        if (existing == null || !existing.ownerId.equals(userId) || expired(existing)) {
            if (existing != null && expired(existing)) conversations.remove(conversationId, existing);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "This conversation has expired or is unavailable. Start a new conversation.");
        }
        return existing;
    }

    List<ChatTurn> context(Conversation conversation, String currentMessage) {
        List<ChatTurn> selected = new ArrayList<>();
        int size = currentMessage.length();
        for (int i = conversation.turns.size() - 1; i >= 0; i--) {
            ChatTurn turn = conversation.turns.get(i);
            int turnSize = turn.user().length() + turn.assistant().length();
            if (size + turnSize > MAX_CONTEXT_CHARS) break;
            selected.add(0, turn);
            size += turnSize;
        }
        return List.copyOf(selected);
    }

    void append(Conversation conversation, String user, String assistant) {
        conversation.turns.add(new ChatTurn(user, assistant));
        while (conversation.turns.size() > MAX_TURNS || storedChars(conversation) > MAX_CONTEXT_CHARS) {
            conversation.turns.removeFirst();
        }
        conversation.lastAccess = Instant.now();
        if (jdbcMode) persistJdbc(conversation);
    }

    void touch(Conversation conversation) {
        conversation.lastAccess = Instant.now();
        if (jdbcMode) {
            Instant now = conversation.lastAccess;
            jdbc.update("UPDATE finpilot.assistant_conversations SET last_access_at = ?, expires_at = ? WHERE id = ? AND user_id = ?",
                    Timestamp.from(now), Timestamp.from(now.plusSeconds(IDLE_TTL_SECONDS)), conversation.id, conversation.ownerId);
        }
    }

    void delete(UUID userId, UUID conversationId) {
        if (jdbcMode) {
            var owners = jdbc.query("SELECT user_id FROM finpilot.assistant_conversations WHERE id = ?",
                    (rs, row) -> rs.getObject("user_id", UUID.class), conversationId);
            if (owners.isEmpty()) return;
            if (!owners.getFirst().equals(userId)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This conversation is unavailable.");
            }
            jdbc.update("DELETE FROM finpilot.assistant_conversations WHERE id = ? AND user_id = ?", conversationId, userId);
            return;
        }
        Conversation existing = conversations.get(conversationId);
        if (existing == null) return;
        if (!existing.ownerId.equals(userId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "This conversation is unavailable.");
        synchronized (existing) {
            conversations.remove(conversationId, existing);
            existing.turns.clear();
        }
    }

    private Conversation openJdbc(UUID userId, UUID conversationId) {
        Instant now = Instant.now();
        jdbc.update("DELETE FROM finpilot.assistant_conversations WHERE expires_at < ?", Timestamp.from(now));
        if (conversationId == null) {
            Conversation created = new Conversation(UUID.randomUUID(), userId);
            jdbc.update("INSERT INTO finpilot.assistant_conversations (id, user_id, turns_json, last_access_at, expires_at) VALUES (?, ?, ?, ?, ?)",
                    created.id, userId, "[]", Timestamp.from(now), Timestamp.from(now.plusSeconds(IDLE_TTL_SECONDS)));
            return created;
        }
        var rows = jdbc.query(
                "SELECT user_id, turns_json, last_access_at FROM finpilot.assistant_conversations WHERE id = ? AND expires_at >= ?",
                (rs, row) -> new StoredRow(
                        rs.getObject("user_id", UUID.class),
                        rs.getString("turns_json"),
                        rs.getTimestamp("last_access_at").toInstant()),
                conversationId, Timestamp.from(now));
        if (rows.isEmpty() || !rows.getFirst().ownerId.equals(userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "This conversation has expired or is unavailable. Start a new conversation.");
        }
        StoredRow row = rows.getFirst();
        Conversation restored = new Conversation(conversationId, userId);
        restored.lastAccess = row.lastAccess;
        restored.turns.addAll(readTurns(row.turnsJson));
        return restored;
    }

    private void persistJdbc(Conversation conversation) {
        Instant now = conversation.lastAccess;
        String json = writeTurns(conversation.turns);
        int updated = jdbc.update(
                "UPDATE finpilot.assistant_conversations SET turns_json = ?, last_access_at = ?, expires_at = ? WHERE id = ? AND user_id = ?",
                json, Timestamp.from(now), Timestamp.from(now.plusSeconds(IDLE_TTL_SECONDS)), conversation.id, conversation.ownerId);
        if (updated == 0) {
            jdbc.update("INSERT INTO finpilot.assistant_conversations (id, user_id, turns_json, last_access_at, expires_at) VALUES (?, ?, ?, ?, ?)",
                    conversation.id, conversation.ownerId, json, Timestamp.from(now), Timestamp.from(now.plusSeconds(IDLE_TTL_SECONDS)));
        }
    }

    private List<ChatTurn> readTurns(String json) {
        try {
            if (json == null || json.isBlank()) return List.of();
            return mapper.readValue(json, TURNS_TYPE);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String writeTurns(List<ChatTurn> turns) {
        try { return mapper.writeValueAsString(turns); }
        catch (Exception ignored) { return "[]"; }
    }

    private int storedChars(Conversation conversation) {
        return conversation.turns.stream().mapToInt(turn -> turn.user().length() + turn.assistant().length()).sum();
    }

    private boolean expired(Conversation conversation) {
        return conversation.lastAccess.plusSeconds(IDLE_TTL_SECONDS).isBefore(Instant.now());
    }

    private void purgeExpired() { conversations.entrySet().removeIf(entry -> expired(entry.getValue())); }

    private void evictOldest() {
        conversations.entrySet().stream().min(Comparator.comparing(entry -> entry.getValue().lastAccess))
                .ifPresent(entry -> conversations.remove(entry.getKey(), entry.getValue()));
    }

    private record StoredRow(UUID ownerId, String turnsJson, Instant lastAccess) {}

    static final class Conversation {
        final UUID id;
        final UUID ownerId;
        final LinkedList<ChatTurn> turns = new LinkedList<>();
        volatile Instant lastAccess = Instant.now();

        Conversation(UUID id, UUID ownerId) { this.id = id; this.ownerId = ownerId; }
    }
}
