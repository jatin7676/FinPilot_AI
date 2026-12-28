package com.finpilot.catalogue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class CatalogueDtos {
    private CatalogueDtos() {}

    public enum ProductType { FIXED_DEPOSIT, SAVINGS_ACCOUNT, MUTUAL_FUND }
    public enum DataStatus { SAMPLE, CURRENT, STALE, MISSING }

    public record ProductImportRecord(
            @NotBlank @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*") @Size(max = 100) String slug,
            @NotBlank @Size(max = 160) String name,
            @NotNull ProductType type,
            @NotBlank @Size(max = 120) String provider,
            @NotBlank @Size(max = 80) String category,
            @NotBlank @Size(max = 1000) String description,
            @NotNull @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal minimumInvestment,
            @Size(max = 160) String fundHouse,
            @Size(max = 60) String schemeType,
            @Size(max = 20) String plan,
            @Size(max = 20) String option,
            @NotBlank @Size(max = 160) String sourceName,
            @Size(max = 500) String sourceUrl,
            LocalDate publishedDate,
            Instant observedAt,
            boolean synthetic) {}

    public record ProductResponse(UUID id, String slug, String name, ProductType type, String provider,
            String category, String description, BigDecimal minimumInvestment, String fundHouse,
            String schemeType, String plan, String option, String sourceName, String sourceUrl,
            LocalDate publishedDate, Instant observedAt, Instant ingestedAt, DataStatus dataStatus,
            boolean synthetic) {}

    public record ProductPage(List<ProductResponse> items, int page, int size, long totalItems) {}

    public record ComparisonRequest(@NotNull @Size(min = 2, max = 4) List<@NotBlank String> slugs) {}
    public record ProductComparison(List<ProductResponse> products, List<String> comparedFields, String limitations) {}

    public record ImportResult(int inserted, int updated) {}
}
