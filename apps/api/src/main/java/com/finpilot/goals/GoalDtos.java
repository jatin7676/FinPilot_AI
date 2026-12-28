package com.finpilot.goals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class GoalDtos {
    private GoalDtos() {}
    public enum Priority { LOW, MEDIUM, HIGH }
    public record GoalRequest(@NotBlank @Size(max = 100) String title,
            @NotNull @DecimalMin(value = "0.01") @Digits(integer = 12, fraction = 2) BigDecimal targetAmount,
            @NotNull @FutureOrPresent LocalDate targetDate, @NotNull Priority priority) {}
    public record GoalResponse(UUID id, String title, BigDecimal targetAmount, LocalDate targetDate,
            Priority priority, Instant createdAt, Instant updatedAt) {}
}
