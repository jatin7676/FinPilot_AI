package com.finpilot.financial;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.finpilot.financial.FinancialDtos.FixedDepositRequest;
import com.finpilot.financial.FinancialDtos.FixedDepositScenario;
import com.finpilot.financial.FinancialDtos.FinancialSummary;
import com.finpilot.financial.FinancialDtos.GoalProjection;
import com.finpilot.financial.FinancialDtos.GoalProjectionRequest;
import com.finpilot.financial.FinancialDtos.SipHorizonPoint;
import com.finpilot.financial.FinancialDtos.SipProjectionTable;
import com.finpilot.financial.FinancialDtos.SipRequest;
import com.finpilot.financial.FinancialDtos.SipScenario;
import com.finpilot.financial.FinancialDtos.SipTableRequest;
import com.finpilot.financial.FinancialDtos.SipTableRow;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class FinancialService {
    private static final int MONEY_SCALE = 2;
    private static final RoundingMode MONEY_ROUNDING = RoundingMode.HALF_UP;
    private static final MathContext CALCULATION_CONTEXT = new MathContext(24, RoundingMode.HALF_UP);
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private final JdbcTemplate jdbc;

    public FinancialService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public FinancialSummary summary(UUID userId, int emergencyTargetMonths) {
        var profile = jdbc.queryForObject("""
                SELECT monthly_income, monthly_expenses, savings_balance, liabilities_balance, monthly_obligations
                FROM finpilot.user_profiles WHERE user_id = ?
                """, (rs, row) -> new BigDecimal[] { rs.getBigDecimal("monthly_income"),
                        rs.getBigDecimal("monthly_expenses"), rs.getBigDecimal("savings_balance"),
                        rs.getBigDecimal("liabilities_balance"), rs.getBigDecimal("monthly_obligations") }, userId);
        BigDecimal income = profile[0], expenses = profile[1], savings = profile[2];
        BigDecimal liabilities = profile[3], obligations = profile[4];
        BigDecimal surplus = money(income.subtract(expenses).subtract(obligations));
        BigDecimal rate = income.signum() == 0 ? null : percent(surplus.divide(income, CALCULATION_CONTEXT));
        BigDecimal emergencyTarget = money(expenses.multiply(BigDecimal.valueOf(emergencyTargetMonths)));
        BigDecimal emergencyGap = money(emergencyTarget.subtract(savings).max(BigDecimal.ZERO));
        BigDecimal coverage = expenses.signum() == 0 ? null : savings.divide(expenses, 4, MONEY_ROUNDING);
        String status = surplus.signum() < 0 ? "NEGATIVE_SURPLUS"
                : savings.compareTo(expenses.multiply(BigDecimal.valueOf(3))) < 0 ? "BUILDING_RESERVES" : "POSITIVE_SURPLUS";
        return new FinancialSummary(surplus, rate, money(obligations), money(savings.subtract(liabilities)),
                emergencyTargetMonths, emergencyTarget, emergencyGap, coverage, status,
                "Monthly surplus = income - monthly expenses - monthly debt obligations; obligations are treated as additional to expenses. "
                        + "Monthly expenses are used as a proxy for essential expenses. Emergency target = monthly expenses x target months.");
    }

    public GoalProjection goalProjection(GoalProjectionRequest request) {
        BigDecimal target = request.targetAmount();
        BigDecimal starting = request.currentSavings();
        BigDecimal contribution = request.monthlyContribution();
        BigDecimal months = BigDecimal.valueOf(request.months());
        BigDecimal projected = money(starting.add(contribution.multiply(months)));
        BigDecimal gap = money(target.subtract(projected).max(BigDecimal.ZERO));
        BigDecimal required = money(target.subtract(starting).max(BigDecimal.ZERO)
                .divide(months, 2, RoundingMode.CEILING));
        Long monthsToTarget;
        if (starting.compareTo(target) >= 0) monthsToTarget = Long.valueOf(0);
        else if (contribution.signum() == 0) monthsToTarget = null;
        else monthsToTarget = Long.valueOf(target.subtract(starting)
                .divide(contribution, 0, RoundingMode.CEILING).longValueExact());
        return new GoalProjection(money(target), projected, gap, required, monthsToTarget, gap.signum() == 0,
                "No investment return or inflation is assumed. Contributions are added at month-end. Current savings are allocated only to this scenario; do not reuse them across multiple goals.");
    }

    public FixedDepositScenario fixedDeposit(FixedDepositRequest request) {
        if (request.tenureMonths() % 3 != 0) throw new IllegalArgumentException("FD tenure must be a whole number of quarters (a multiple of 3 months).");
        BigDecimal quarterlyRate = request.annualRatePercent().divide(ONE_HUNDRED.multiply(BigDecimal.valueOf(4)), CALCULATION_CONTEXT);
        int quarters = request.tenureMonths() / 3;
        BigDecimal maturity = request.principal().multiply(BigDecimal.ONE.add(quarterlyRate).pow(quarters, CALCULATION_CONTEXT), CALCULATION_CONTEXT);
        BigDecimal roundedMaturity = money(maturity);
        return new FixedDepositScenario(money(request.principal()), request.annualRatePercent(), request.tenureMonths(),
                roundedMaturity, money(roundedMaturity.subtract(request.principal())),
                "Nominal annual rate is divided by 4 and compounded at the end of each whole quarter. No tax, fees, or premature-withdrawal rules are included. Amounts are rounded to paise using HALF_UP.");
    }

    public SipScenario sip(SipRequest request) {
        BigDecimal monthlyRate = request.annualRatePercent().divide(ONE_HUNDRED.multiply(BigDecimal.valueOf(12)), CALCULATION_CONTEXT);
        int months = request.tenureMonths();
        BigDecimal value;
        if (monthlyRate.signum() == 0) {
            value = request.monthlyContribution().multiply(BigDecimal.valueOf(months));
        } else {
            BigDecimal factor = BigDecimal.ONE.add(monthlyRate).pow(months, CALCULATION_CONTEXT)
                    .subtract(BigDecimal.ONE).divide(monthlyRate, CALCULATION_CONTEXT);
            value = request.monthlyContribution().multiply(factor, CALCULATION_CONTEXT);
        }
        BigDecimal invested = money(request.monthlyContribution().multiply(BigDecimal.valueOf(months)));
        BigDecimal estimated = money(value);
        return new SipScenario(money(request.monthlyContribution()), request.annualRatePercent(), months, invested,
                estimated, money(estimated.subtract(invested)),
                "Illustrative nominal annual rate is divided by 12 and compounded monthly. Contributions occur at month-end. Returns are hypothetical, not guaranteed. Amounts are rounded to paise using HALF_UP.");
    }

    public SipProjectionTable sipProjectionTable(SipTableRequest request) {
        if (request == null || request.monthlyAmounts() == null || request.monthlyAmounts().isEmpty()
                || request.monthlyAmounts().size() > 6 || request.horizonYears() == null
                || request.horizonYears().isEmpty() || request.horizonYears().size() > 6) {
            throw new IllegalArgumentException("Provide between 1 and 6 monthly SIP amounts and horizon years.");
        }
        BigDecimal rate = request.annualRatePercent();
        BigDecimal stepUp = request.annualStepUpPercent() == null ? BigDecimal.ZERO : request.annualStepUpPercent();
        if (rate == null || rate.signum() < 0 || rate.compareTo(ONE_HUNDRED) > 0) {
            throw new IllegalArgumentException("Annual return rate must be between 0 and 100 percent.");
        }
        if (stepUp.signum() < 0 || stepUp.compareTo(new BigDecimal("50")) > 0) {
            throw new IllegalArgumentException("Annual SIP step-up must be between 0 and 50 percent.");
        }
        List<Integer> sortedYears = request.horizonYears().stream().distinct().sorted().toList();
        for (Integer year : sortedYears) {
            if (year == null || year < 1 || year > 50) {
                throw new IllegalArgumentException("Each horizon year must be between 1 and 50.");
            }
        }
        int maxYears = sortedYears.getLast();
        BigDecimal monthlyRate = rate.divide(ONE_HUNDRED.multiply(BigDecimal.valueOf(12)), CALCULATION_CONTEXT);
        BigDecimal stepUpFactor = BigDecimal.ONE.add(stepUp.divide(ONE_HUNDRED, CALCULATION_CONTEXT));

        List<SipTableRow> rows = new ArrayList<>();
        for (BigDecimal baseAmount : request.monthlyAmounts()) {
            if (baseAmount == null || baseAmount.signum() <= 0 || baseAmount.precision() > 14) {
                throw new IllegalArgumentException("Each monthly SIP amount must be positive.");
            }
            BigDecimal balance = BigDecimal.ZERO;
            BigDecimal invested = BigDecimal.ZERO;
            BigDecimal currentMonthly = baseAmount;
            List<SipHorizonPoint> points = new ArrayList<>();
            int nextIndex = 0;
            for (int year = 1; year <= maxYears; year++) {
                BigDecimal yearMonthly = money(currentMonthly);
                for (int month = 0; month < 12; month++) {
                    balance = balance.multiply(BigDecimal.ONE.add(monthlyRate), CALCULATION_CONTEXT).add(yearMonthly, CALCULATION_CONTEXT);
                    invested = invested.add(yearMonthly, CALCULATION_CONTEXT);
                }
                if (nextIndex < sortedYears.size() && sortedYears.get(nextIndex) == year) {
                    BigDecimal roundedInvested = money(invested);
                    BigDecimal roundedValue = money(balance);
                    points.add(new SipHorizonPoint(year, roundedInvested, roundedValue, money(roundedValue.subtract(roundedInvested))));
                    nextIndex++;
                }
                currentMonthly = currentMonthly.multiply(stepUpFactor, CALCULATION_CONTEXT);
            }
            rows.add(new SipTableRow(money(baseAmount), rate, stepUp, List.copyOf(points)));
        }
        String stepUpText = stepUp.signum() > 0
                ? "Monthly SIP increases by " + stepUp.stripTrailingZeros().toPlainString() + "% at the start of each subsequent year (rounded to paise)."
                : "Monthly SIP stays constant across the full horizon.";
        return new SipProjectionTable(rate, stepUp, List.copyOf(rows),
                "Illustrative nominal annual rate is divided by 12 and compounded monthly with month-end contributions. "
                        + stepUpText + " Hypothetical projection only; excludes taxes, exit loads, and inflation, and returns are not guaranteed. Rounded to paise using HALF_UP.");
    }

    private BigDecimal percent(BigDecimal ratio) { return ratio.multiply(ONE_HUNDRED).setScale(2, MONEY_ROUNDING); }
    private BigDecimal money(BigDecimal value) { return value.setScale(MONEY_SCALE, MONEY_ROUNDING); }
}
