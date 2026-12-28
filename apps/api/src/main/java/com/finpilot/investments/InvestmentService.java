package com.finpilot.investments;

import java.util.List;
import java.util.UUID;

import com.finpilot.investments.InvestmentDtos.Frequency;
import com.finpilot.investments.InvestmentDtos.InvestmentRequest;
import com.finpilot.investments.InvestmentDtos.InvestmentResponse;
import com.finpilot.investments.InvestmentDtos.InvestmentType;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InvestmentService {
    private final JdbcTemplate jdbc;

    public InvestmentService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<InvestmentResponse> list(UUID userId, InvestmentType type) {
        return jdbc.query("""
                SELECT id, investment_type, name, amount, frequency, annual_rate_percent,
                       tenure_months, start_date, created_at, updated_at
                FROM finpilot.tracked_investments
                WHERE user_id = ? AND investment_type = ?
                ORDER BY created_at DESC
                """, (rs, row) -> map(rs), userId, type.name());
    }

    public InvestmentResponse create(UUID userId, InvestmentRequest request) {
        validateTypeFields(request);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO finpilot.tracked_investments
                    (id, user_id, investment_type, name, amount, frequency, annual_rate_percent, tenure_months, start_date)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, userId, request.type().name(), request.name().trim(), request.amount(),
                request.frequency().name(), request.annualRatePercent(), request.tenureMonths(), request.startDate());
        return find(userId, id);
    }

    public InvestmentResponse update(UUID userId, UUID id, InvestmentRequest request) {
        validateTypeFields(request);
        int changed = jdbc.update("""
                UPDATE finpilot.tracked_investments
                SET investment_type = ?, name = ?, amount = ?, frequency = ?, annual_rate_percent = ?,
                    tenure_months = ?, start_date = ?, updated_at = CURRENT_TIMESTAMP
                WHERE id = ? AND user_id = ?
                """, request.type().name(), request.name().trim(), request.amount(), request.frequency().name(),
                request.annualRatePercent(), request.tenureMonths(), request.startDate(), id, userId);
        if (changed == 0) throw notFound();
        return find(userId, id);
    }

    public void delete(UUID userId, UUID id) {
        int deleted = jdbc.update("DELETE FROM finpilot.tracked_investments WHERE id = ? AND user_id = ?", id, userId);
        if (deleted == 0) throw notFound();
    }

    private InvestmentResponse find(UUID userId, UUID id) {
        return jdbc.query("""
                SELECT id, investment_type, name, amount, frequency, annual_rate_percent,
                       tenure_months, start_date, created_at, updated_at
                FROM finpilot.tracked_investments WHERE user_id = ? AND id = ?
                """, rs -> rs.next() ? map(rs) : null, userId, id);
    }

    private InvestmentResponse map(java.sql.ResultSet rs) throws java.sql.SQLException {
        java.sql.Date startDate = rs.getDate("start_date");
        java.sql.Timestamp createdAt = rs.getTimestamp("created_at");
        java.sql.Timestamp updatedAt = rs.getTimestamp("updated_at");
        return new InvestmentResponse(rs.getObject("id", UUID.class),
                InvestmentType.valueOf(rs.getString("investment_type")), rs.getString("name"),
                rs.getBigDecimal("amount"), Frequency.valueOf(rs.getString("frequency")),
                rs.getBigDecimal("annual_rate_percent"), (Integer) rs.getObject("tenure_months"),
                startDate == null ? null : startDate.toLocalDate(), createdAt.toInstant(), updatedAt.toInstant());
    }

    private void validateTypeFields(InvestmentRequest request) {
        boolean fixedDeposit = request.type() == InvestmentType.FIXED_DEPOSIT;
        if (fixedDeposit && (request.frequency() != Frequency.ONE_TIME || request.annualRatePercent() == null || request.tenureMonths() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Fixed deposits need a one-time amount, an annual interest rate, and a tenure.");
        }
        if (!fixedDeposit && (request.annualRatePercent() != null || request.tenureMonths() != null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "SIP entries use a contribution frequency and do not use FD interest or tenure fields.");
        }
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Investment entry not found.");
    }
}
