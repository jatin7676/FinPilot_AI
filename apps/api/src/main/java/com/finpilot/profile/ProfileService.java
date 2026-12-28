package com.finpilot.profile;

import java.math.BigDecimal;
import java.util.UUID;

import com.finpilot.profile.ProfileDtos.EmploymentType;
import com.finpilot.profile.ProfileDtos.ProfileRequest;
import com.finpilot.profile.ProfileDtos.ProfileResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ProfileService {
    private final JdbcTemplate jdbc;
    public ProfileService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public ProfileResponse get(UUID userId) {
        return jdbc.queryForObject("""
                SELECT user_id, full_name, preferred_name, city, state, age_range, company_name, job_title,
                       industry, dependents_count, monthly_income, monthly_expenses, savings_balance,
                       liabilities_balance, monthly_obligations, employment_type, updated_at
                FROM finpilot.user_profiles WHERE user_id = ?
                """, (rs, row) -> new ProfileResponse(
                rs.getObject("user_id", UUID.class), rs.getString("full_name"), rs.getString("preferred_name"),
                rs.getString("city"), rs.getString("state"),
                rs.getString("age_range") == null ? null : ProfileDtos.AgeRange.valueOf(rs.getString("age_range")),
                rs.getString("company_name"), rs.getString("job_title"), rs.getString("industry"),
                (Integer) rs.getObject("dependents_count"), rs.getBigDecimal("monthly_income"),
                rs.getBigDecimal("monthly_expenses"), rs.getBigDecimal("savings_balance"),
                rs.getBigDecimal("liabilities_balance"), rs.getBigDecimal("monthly_obligations"),
                rs.getString("employment_type") == null ? null : EmploymentType.valueOf(rs.getString("employment_type")),
                rs.getTimestamp("updated_at").toInstant()), userId);
    }

    public ProfileResponse save(UUID userId, ProfileRequest request) {
        jdbc.update("""
                UPDATE finpilot.user_profiles SET full_name = ?, preferred_name = ?, city = ?, state = ?,
                    age_range = ?, company_name = ?, job_title = ?, industry = ?, dependents_count = ?,
                    monthly_income = ?, monthly_expenses = ?, savings_balance = ?, liabilities_balance = ?,
                    monthly_obligations = ?, employment_type = ?, updated_at = CURRENT_TIMESTAMP
                WHERE user_id = ?
                """, request.fullName(), request.preferredName(), request.city(), request.state(),
                request.ageRange() == null ? null : request.ageRange().name(), request.companyName(),
                request.jobTitle(), request.industry(), request.dependentsCount(),
                value(request.monthlyIncome()), value(request.monthlyExpenses()), value(request.savingsBalance()),
                value(request.liabilitiesBalance()), value(request.monthlyObligations()),
                request.employmentType() == null ? null : request.employmentType().name(), userId);
        return get(userId);
    }

    private BigDecimal value(BigDecimal amount) { return amount == null ? BigDecimal.ZERO : amount; }
}
