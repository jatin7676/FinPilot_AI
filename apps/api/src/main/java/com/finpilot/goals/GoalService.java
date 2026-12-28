package com.finpilot.goals;

import java.util.List;
import java.util.UUID;

import com.finpilot.goals.GoalDtos.GoalRequest;
import com.finpilot.goals.GoalDtos.GoalResponse;
import com.finpilot.goals.GoalDtos.Priority;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GoalService {
    private final JdbcTemplate jdbc;
    public GoalService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<GoalResponse> list(UUID userId) {
        return jdbc.query("""
                SELECT id, title, target_amount, target_date, priority, created_at, updated_at
                FROM finpilot.financial_goals WHERE user_id = ? ORDER BY target_date, created_at
                """, (rs, row) -> map(rs.getObject("id", UUID.class), rs.getString("title"),
                rs.getBigDecimal("target_amount"), rs.getDate("target_date").toLocalDate(),
                rs.getString("priority"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant()), userId);
    }

    public GoalResponse create(UUID userId, GoalRequest request) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO finpilot.financial_goals (id, user_id, title, target_amount, target_date, priority)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, userId, request.title().trim(), request.targetAmount(), request.targetDate(), request.priority().name());
        return find(userId, id);
    }

    public GoalResponse update(UUID userId, UUID goalId, GoalRequest request) {
        int updated = jdbc.update("""
                UPDATE finpilot.financial_goals SET title = ?, target_amount = ?, target_date = ?, priority = ?,
                    updated_at = CURRENT_TIMESTAMP WHERE id = ? AND user_id = ?
                """, request.title().trim(), request.targetAmount(), request.targetDate(), request.priority().name(), goalId, userId);
        if (updated == 0) throw notFound();
        return find(userId, goalId);
    }

    public void delete(UUID userId, UUID goalId) {
        int deleted = jdbc.update("DELETE FROM finpilot.financial_goals WHERE id = ? AND user_id = ?", goalId, userId);
        if (deleted == 0) throw notFound();
    }

    private GoalResponse find(UUID userId, UUID goalId) {
        return jdbc.query("""
                SELECT id, title, target_amount, target_date, priority, created_at, updated_at
                FROM finpilot.financial_goals WHERE user_id = ? AND id = ?
                """, rs -> rs.next() ? map(rs.getObject("id", UUID.class), rs.getString("title"),
                rs.getBigDecimal("target_amount"), rs.getDate("target_date").toLocalDate(),
                rs.getString("priority"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant()) : null, userId, goalId);
    }

    private GoalResponse map(UUID id, String title, java.math.BigDecimal amount, java.time.LocalDate date,
            String priority, java.time.Instant created, java.time.Instant updated) {
        return new GoalResponse(id, title, amount, date, Priority.valueOf(priority), created, updated);
    }
    private ResponseStatusException notFound() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "Goal not found."); }
}
