package com.finpilot.investments;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class InvestmentDtos {
    private InvestmentDtos() {}

    public enum InvestmentType { FIXED_DEPOSIT, SIP }
    public enum Frequency { MONTHLY, YEARLY, ONE_TIME }

    public record InvestmentRequest(
            @NotNull InvestmentType type,
            @NotBlank @Size(max = 160) String name,
            @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
            @NotNull Frequency frequency,
            @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 2) BigDecimal annualRatePercent,
            @Min(1) @Max(600) Integer tenureMonths,
            LocalDate startDate) {}

    public record InvestmentResponse(UUID id, InvestmentType type, String name, BigDecimal amount,
            Frequency frequency, BigDecimal annualRatePercent, Integer tenureMonths,
            LocalDate startDate, Instant createdAt, Instant updatedAt) {}
}
