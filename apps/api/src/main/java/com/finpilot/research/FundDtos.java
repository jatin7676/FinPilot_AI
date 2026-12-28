package com.finpilot.research;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class FundDtos {
    private FundDtos() {}

    public record FundPage(List<FundSummary> items, int page, int size, long totalItems,
            String sourceName, String sourceTermsUrl, String selectionNote) {}

    public record FundSummary(String schemeCode, String schemeName, String fundHouse, String planType,
            String optionType, String isin, String category, String subCategory, String marketCapGroup,
            BigDecimal latestNav, LocalDate latestNavDate, boolean dormant) {}

    public record RiskPeriod(int years, BigDecimal volatilityPercent, BigDecimal maxDrawdownPercent,
            BigDecimal sharpeRatio, BigDecimal sortinoRatio) {}

    public record ProviderMetrics(LocalDate asOfDate, BigDecimal cagr7yPercent, BigDecimal cagr10yPercent,
            BigDecimal cagrInceptionPercent, List<RiskPeriod> riskPeriods) {}

    public record FundDetail(FundSummary scheme, String fundStructure, LocalDate earliestNavDate,
            LocalDate launchDate, BigDecimal averageAumRupees, String aumPeriod, LocalDate aumPeriodEnd,
            List<PerformancePeriod> performance, String sourceName, String sourceUrl,
            List<MethodPoint> methodology, String limitations, ProviderMetrics providerMetrics) {
        public FundDetail(FundSummary scheme, String fundStructure, LocalDate earliestNavDate,
                LocalDate launchDate, BigDecimal averageAumRupees, String aumPeriod, LocalDate aumPeriodEnd,
                List<PerformancePeriod> performance, String sourceName, String sourceUrl,
                List<MethodPoint> methodology, String limitations) {
            this(scheme, fundStructure, earliestNavDate, launchDate, averageAumRupees, aumPeriod, aumPeriodEnd,
                    performance, sourceName, sourceUrl, methodology, limitations, null);
        }
    }

    public record MethodPoint(String title, String detail) {}

    public record PerformancePeriod(int years, LocalDate startDate, LocalDate endDate,
            BigDecimal fundCagrPercent, BigDecimal fundTotalReturnPercent,
            BigDecimal sipXirrPercent, BigDecimal sipInvestedAmount, BigDecimal sipValueAtEnd,
            List<ChartPoint> chart) {}

    public record ChartPoint(LocalDate date, BigDecimal indexedNav, BigDecimal nav) {}
}
