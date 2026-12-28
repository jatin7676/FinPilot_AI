package com.finpilot.financial;

import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.AssertTrue;

public final class FinancialDtos {
    private FinancialDtos() {}

    public record FinancialSummary(BigDecimal monthlySurplus, BigDecimal savingsRatePercent,
            BigDecimal monthlyObligations, BigDecimal netWorth, int emergencyTargetMonths,
            BigDecimal emergencyFundTarget, BigDecimal emergencyFundGap, BigDecimal emergencyCoverageMonths,
            String healthStatus, String assumptions) {}

    public record GoalProjectionRequest(
            @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal targetAmount,
            @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal currentSavings,
            @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal monthlyContribution,
            @Min(1) @Max(1200) int months) {}

    public record GoalProjection(BigDecimal targetAmount, BigDecimal projectedBalance, BigDecimal remainingGap,
            BigDecimal requiredMonthlyContribution, Long monthsToTarget, boolean feasible,
            String assumptions) {}

    public record FixedDepositRequest(
            @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal principal,
            @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 4) BigDecimal annualRatePercent,
            @Min(3) @Max(600) int tenureMonths) {
        @AssertTrue(message = "FD tenure must be a multiple of 3 months.")
        public boolean isWholeQuarterTenure() { return tenureMonths % 3 == 0; }
    }

    public record FixedDepositScenario(BigDecimal principal, BigDecimal annualRatePercent, int tenureMonths,
            BigDecimal maturityAmount, BigDecimal interestEarned, String assumptions) {}

    public record SipRequest(
            @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal monthlyContribution,
            @DecimalMin("0.00") @DecimalMax("100.00") @Digits(integer = 3, fraction = 4) BigDecimal annualRatePercent,
            @Min(1) @Max(1200) int tenureMonths) {}

    public record SipScenario(BigDecimal monthlyContribution, BigDecimal annualRatePercent, int tenureMonths,
            BigDecimal investedAmount, BigDecimal estimatedValue, BigDecimal estimatedGain, String assumptions) {}

    public record SipTableRequest(
            List<BigDecimal> monthlyAmounts,
            List<Integer> horizonYears,
            BigDecimal annualRatePercent,
            BigDecimal annualStepUpPercent) {}

    public record SipHorizonPoint(int years, BigDecimal totalInvested, BigDecimal estimatedValue,
            BigDecimal estimatedGain) {}

    public record SipTableRow(BigDecimal initialMonthlySip, BigDecimal annualRatePercent,
            BigDecimal annualStepUpPercent, List<SipHorizonPoint> horizons) {}

    public record SipProjectionTable(BigDecimal annualRatePercent, BigDecimal annualStepUpPercent,
            List<SipTableRow> rows, String assumptions) {}
}
