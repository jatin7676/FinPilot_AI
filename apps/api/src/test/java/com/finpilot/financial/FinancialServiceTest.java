package com.finpilot.financial;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FinancialServiceTest {
    private final FinancialService service = new FinancialService(null);

    @Test
    void projectsGoalWithNoReturnAndRoundsRequiredContributionUpToPaise() {
        var result = service.goalProjection(new FinancialDtos.GoalProjectionRequest(
                new BigDecimal("1000.00"), new BigDecimal("0.00"), new BigDecimal("33.33"), 3));
        assertEquals(new BigDecimal("99.99"), result.projectedBalance());
        assertEquals(new BigDecimal("900.01"), result.remainingGap());
        assertEquals(new BigDecimal("333.34"), result.requiredMonthlyContribution());
        assertEquals(31, result.monthsToTarget());
        assertFalse(result.feasible());
    }

    @Test
    void handlesAlreadyFundedAndZeroContributionGoal() {
        var funded = service.goalProjection(new FinancialDtos.GoalProjectionRequest(
                new BigDecimal("100.00"), new BigDecimal("120.00"), BigDecimal.ZERO, 1));
        assertTrue(funded.feasible());
        assertEquals(0, funded.monthsToTarget());
        assertEquals(BigDecimal.ZERO.setScale(2), funded.requiredMonthlyContribution());

        var noContribution = service.goalProjection(new FinancialDtos.GoalProjectionRequest(
                new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, 12));
        assertNull(noContribution.monthsToTarget());
    }

    @Test
    void supportsLargeGoalTimelineWithoutOverflow() {
        var result = service.goalProjection(new FinancialDtos.GoalProjectionRequest(
                new BigDecimal("999999999999.99"), BigDecimal.ZERO, new BigDecimal("0.01"), 1200));
        assertEquals(99_999_999_999_999L, result.monthsToTarget());
    }

    @Test
    void computesQuarterlyFixedDepositAndHandlesZeroRate() {
        var result = service.fixedDeposit(new FinancialDtos.FixedDepositRequest(
                new BigDecimal("100000.00"), new BigDecimal("8.0000"), 12));
        assertEquals(new BigDecimal("108243.22"), result.maturityAmount());
        assertEquals(new BigDecimal("8243.22"), result.interestEarned());

        var zeroRate = service.fixedDeposit(new FinancialDtos.FixedDepositRequest(
                new BigDecimal("100000.00"), BigDecimal.ZERO, 6));
        assertEquals(new BigDecimal("100000.00"), zeroRate.maturityAmount());
        assertEquals(BigDecimal.ZERO.setScale(2), zeroRate.interestEarned());
    }

    @Test
    void computesMonthEndSipAndZeroRate() {
        var result = service.sip(new FinancialDtos.SipRequest(new BigDecimal("5000.00"), new BigDecimal("12.0000"), 12));
        assertEquals(new BigDecimal("60000.00"), result.investedAmount());
        assertEquals(new BigDecimal("63412.52"), result.estimatedValue());
        assertEquals(new BigDecimal("3412.52"), result.estimatedGain());

        var zeroRate = service.sip(new FinancialDtos.SipRequest(new BigDecimal("5000.00"), BigDecimal.ZERO, 12));
        assertEquals(new BigDecimal("60000.00"), zeroRate.estimatedValue());
        assertEquals(BigDecimal.ZERO.setScale(2), zeroRate.estimatedGain());
    }

    @Test
    void computesMultiHorizonFixedAndStepUpSipProjectionTable() {
        var fixed = service.sipProjectionTable(new FinancialDtos.SipTableRequest(
                java.util.List.of(new BigDecimal("10000.00")),
                java.util.List.of(10, 20),
                new BigDecimal("12.00"),
                BigDecimal.ZERO));
        assertEquals(1, fixed.rows().size());
        var row = fixed.rows().getFirst();
        assertEquals(new BigDecimal("1200000.00"), row.horizons().getFirst().totalInvested());
        // Matches sip() month-end compounding formula at 12% nominal p.a. over 120 months:
        var single = service.sip(new FinancialDtos.SipRequest(new BigDecimal("10000.00"), new BigDecimal("12.00"), 120));
        assertEquals(single.estimatedValue(), row.horizons().getFirst().estimatedValue());

        var stepUp = service.sipProjectionTable(new FinancialDtos.SipTableRequest(
                java.util.List.of(new BigDecimal("12000.00")),
                java.util.List.of(5, 10),
                new BigDecimal("12.00"),
                new BigDecimal("10.00")));
        var stepRow = stepUp.rows().getFirst();
        assertTrue(stepRow.horizons().get(1).totalInvested().compareTo(new BigDecimal("1440000.00")) > 0);
        assertTrue(stepRow.horizons().get(1).estimatedValue().compareTo(stepRow.horizons().get(1).totalInvested()) > 0);
        // Year 1: 12*12000=144000; Year 2: 12*13200=158400; 5 years total = 144000*(1.1^5-1)/0.1 = 879134.40
        assertEquals(new BigDecimal("879134.40"), stepRow.horizons().getFirst().totalInvested());
    }
}
