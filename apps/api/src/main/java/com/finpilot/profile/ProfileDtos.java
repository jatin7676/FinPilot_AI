package com.finpilot.profile;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public final class ProfileDtos {
    private ProfileDtos() {}

    public enum EmploymentType { FULL_TIME, PART_TIME, SELF_EMPLOYED, STUDENT, OTHER }
    public enum AgeRange { AGE_18_24, AGE_25_34, AGE_35_44, AGE_45_54, AGE_55_PLUS }

    public record ProfileRequest(
            @Size(max = 100) String fullName,
            @Size(max = 60) String preferredName,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            AgeRange ageRange,
            @Size(max = 160) String companyName,
            @Size(max = 100) String jobTitle,
            @Size(max = 100) String industry,
            @Min(0) @Max(20) Integer dependentsCount,
            @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal monthlyIncome,
            @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal monthlyExpenses,
            @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal savingsBalance,
            @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal liabilitiesBalance,
            @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal monthlyObligations,
            EmploymentType employmentType) {}

    public record ProfileResponse(UUID userId, String fullName, String preferredName, String city, String state,
            AgeRange ageRange, String companyName, String jobTitle, String industry, Integer dependentsCount,
            BigDecimal monthlyIncome, BigDecimal monthlyExpenses,
            BigDecimal savingsBalance, BigDecimal liabilitiesBalance, BigDecimal monthlyObligations,
            EmploymentType employmentType, Instant updatedAt) {}
}
