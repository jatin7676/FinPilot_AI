package com.finpilot.assistant;

import com.finpilot.financial.FinancialDtos;
import com.finpilot.financial.FinancialService;
import com.finpilot.goals.GoalDtos;
import com.finpilot.goals.GoalService;
import com.finpilot.investments.InvestmentDtos;
import com.finpilot.investments.InvestmentService;
import com.finpilot.profile.ProfileDtos;
import com.finpilot.profile.ProfileService;
import com.finpilot.research.FundDtos;
import com.finpilot.research.FundResearchService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

/** Per-request, read-only allowlisted tools. User identity is bound by the server, never supplied by the model. */
public final class AssistantTools {
    private static final Pattern SCHEME_CODE = Pattern.compile("(?:[0-9]{4,8}|[A-Za-z0-9]{12})");
    private final UUID userId;
    private final FinancialService financial;
    private final ProfileService profiles;
    private final GoalService goals;
    private final InvestmentService investments;
    private final FundResearchService research;
    private final boolean generalNewUserMode;
    private final List<String> names = new CopyOnWriteArrayList<>();
    private final List<String> sources = new CopyOnWriteArrayList<>();
    private final List<String> assumptions = new CopyOnWriteArrayList<>();
    private final List<FundDtos.FundDetail> fundDetails = new CopyOnWriteArrayList<>();

    public AssistantTools(UUID userId, FinancialService financial, FundResearchService research) {
        this(userId, financial, null, null, null, research, false);
    }

    public AssistantTools(UUID userId, FinancialService financial, ProfileService profiles, GoalService goals,
            InvestmentService investments, FundResearchService research, boolean generalNewUserMode) {
        this.userId = userId;
        this.financial = financial;
        this.profiles = profiles;
        this.goals = goals;
        this.investments = investments;
        this.research = research;
        this.generalNewUserMode = generalNewUserMode;
    }

    /** Safe non-PII subset of the user profile exposed to the assistant (no email, password, userId, or exact DOB). */
    public record SafeProfileSnapshot(String city, String state, ProfileDtos.AgeRange ageRange,
            ProfileDtos.EmploymentType employmentType, Integer dependentsCount,
            BigDecimal monthlyIncome, BigDecimal monthlyExpenses, BigDecimal savingsBalance,
            BigDecimal liabilitiesBalance, BigDecimal monthlyObligations) {}

    public record ProfileAndGoalsSnapshot(SafeProfileSnapshot profile, List<GoalDtos.GoalResponse> goals) {}

    public record TrackedPortfolioSnapshot(List<InvestmentDtos.InvestmentResponse> sips,
            List<InvestmentDtos.InvestmentResponse> fixedDeposits) {}

    public Object[] toolBeans() {
        return generalNewUserMode ? new Object[] { this } : new Object[] { this, new PersonalTools() };
    }

    /** Non-personal calculator & research tools always available. */
    @Tool(description = "Calculate a deterministic savings goal projection with no investment returns or inflation.")
    public FinancialDtos.GoalProjection projectSavingsGoal(
            @ToolParam(description = "Goal target in rupees") BigDecimal targetAmount,
            @ToolParam(description = "Savings allocated to this goal in rupees") BigDecimal currentSavings,
            @ToolParam(description = "Monthly contribution in rupees") BigDecimal monthlyContribution,
            @ToolParam(description = "Projection duration in months, from 1 to 1200") int months) {
        money(targetAmount, "targetAmount", true); money(currentSavings, "currentSavings", true);
        money(monthlyContribution, "monthlyContribution", true); range(months, 1, 1200, "months");
        var request = new FinancialDtos.GoalProjectionRequest(targetAmount, currentSavings, monthlyContribution, months);
        var result = financial.goalProjection(request);
        record("projectSavingsGoal", "FinPilot deterministic goal calculator", result.assumptions());
        return result;
    }

    @Tool(description = "Calculate a fixed deposit scenario using a user-provided annual rate and tenure. This is an estimate, not a bank offer.")
    public FinancialDtos.FixedDepositScenario calculateFixedDeposit(
            @ToolParam(description = "Principal in rupees") BigDecimal principal,
            @ToolParam(description = "Annual nominal rate percent") BigDecimal annualRatePercent,
            @ToolParam(description = "Tenure in months; must be a multiple of 3") int tenureMonths) {
        money(principal, "principal", false); rate(annualRatePercent); range(tenureMonths, 3, 600, "tenureMonths");
        if (tenureMonths % 3 != 0) throw new IllegalArgumentException("tenureMonths must be a multiple of 3.");
        var request = new FinancialDtos.FixedDepositRequest(principal, annualRatePercent, tenureMonths);
        var result = financial.fixedDeposit(request);
        record("calculateFixedDeposit", "FinPilot deterministic fixed-deposit scenario calculator", result.assumptions());
        return result;
    }

    @Tool(description = "Calculate a hypothetical SIP scenario. The annual rate is an assumption, never a forecast or guaranteed return.")
    public FinancialDtos.SipScenario calculateSip(
            @ToolParam(description = "Monthly contribution in rupees") BigDecimal monthlyContribution,
            @ToolParam(description = "Hypothetical annual return percent") BigDecimal annualRatePercent,
            @ToolParam(description = "Duration in months, from 1 to 1200") int tenureMonths) {
        money(monthlyContribution, "monthlyContribution", false); rate(annualRatePercent); range(tenureMonths, 1, 1200, "tenureMonths");
        var request = new FinancialDtos.SipRequest(monthlyContribution, annualRatePercent, tenureMonths);
        var result = financial.sip(request);
        record("calculateSip", "FinPilot deterministic SIP scenario calculator", result.assumptions());
        return result;
    }

    @Tool(description = "Calculate a deterministic multi-horizon hypothetical SIP projection table with optional annual step-up percentage. Always use this instead of mental math for wealth projections.")
    public FinancialDtos.SipProjectionTable calculateSipProjectionTable(
            @ToolParam(description = "1 to 6 starting monthly SIP amounts in rupees, e.g. [5000, 10000, 20000]") List<BigDecimal> monthlyAmounts,
            @ToolParam(description = "1 to 6 horizon years, e.g. [5, 10, 15, 20, 25]") List<Integer> horizonYears,
            @ToolParam(description = "Hypothetical nominal annual return percent, e.g. 12") BigDecimal annualRatePercent,
            @ToolParam(description = "Annual SIP step-up percent from 0 to 50, e.g. 0 for fixed or 10 for 10% yearly increase") BigDecimal annualStepUpPercent) {
        var result = financial.sipProjectionTable(new FinancialDtos.SipTableRequest(
                monthlyAmounts, horizonYears, annualRatePercent, annualStepUpPercent));
        record("calculateSipProjectionTable", "FinPilot deterministic SIP projection table calculator", result.assumptions());
        return result;
    }

    @Tool(description = "Search current mutual-fund scheme records. Results are unranked examples, not rankings or recommendations. Supported category filters include large-cap, mid-cap, small-cap, flexi-cap, index, elss, liquid, short-term-debt, gold, hybrid.")
    public FundDtos.FundPage searchMutualFunds(
            @ToolParam(description = "Optional scheme or fund-house text; use empty string if omitted") String query,
            @ToolParam(description = "Optional category such as Large Cap Fund, Mid Cap Fund, Small Cap Fund, Flexi Cap Fund, index, liquid, short-term-debt, gold, elss, hybrid; use empty string if omitted") String category,
            @ToolParam(description = "Optional Direct or Regular plan; use empty string if omitted") String plan,
            @ToolParam(description = "Optional Growth or IDCW option; use empty string if omitted") String option) {
        if (query == null || category == null || plan == null || option == null || query.length() > 120
                || category.length() > 40 || !(plan.isBlank() || plan.matches("(?i)Direct|Regular"))
                || !(option.isBlank() || option.matches("(?i)Growth|IDCW")))
            throw new IllegalArgumentException("Invalid mutual-fund search filters.");
        var result = research.list(query, category, plan, option, 0,
                query.isBlank() && category.isBlank() ? 30 : 10);
        record("searchMutualFunds", result.sourceName() + " (terms: " + result.sourceTermsUrl() + ")", result.selectionNote());
        return result;
    }

    @Tool(description = "Read sourced scheme metadata, NAV history metrics, methodology, and limitations for a scheme code from search results.")
    public FundDtos.FundDetail getMutualFundDetails(
            @ToolParam(description = "Scheme code returned by searchMutualFunds") String schemeCode) {
        if (schemeCode == null || !SCHEME_CODE.matcher(schemeCode).matches())
            throw new IllegalArgumentException("Invalid scheme code.");
        var result = research.detail(schemeCode);
        if (result != null) recordFundResearch(result);
        return result;
    }

    // Kept as a direct Java method so existing unit tests and server-side preloaders can bind userId safely.
    public FinancialDtos.FinancialSummary getFinancialSummary(int emergencyTargetMonths) {
        if (generalNewUserMode) throw new IllegalStateException("Personal financial summary is disabled in general new-investor mode.");
        var result = financial.summary(userId, emergencyTargetMonths);
        record("getFinancialSummary", "FinPilot profile and deterministic financial summary", result.assumptions());
        return result;
    }

    public ProfileAndGoalsSnapshot getUserProfileAndGoals() {
        if (generalNewUserMode || profiles == null || goals == null) {
            throw new IllegalStateException("Personal profile and goals are unavailable.");
        }
        var saved = profiles.get(userId);
        var safe = new SafeProfileSnapshot(saved.city(), saved.state(), saved.ageRange(), saved.employmentType(),
                saved.dependentsCount(), saved.monthlyIncome(), saved.monthlyExpenses(), saved.savingsBalance(),
                saved.liabilitiesBalance(), saved.monthlyObligations());
        var goalList = goals.list(userId);
        record("getUserProfileAndGoals", "FinPilot saved user profile and goals",
                "Uses only figures saved in the signed-in user's profile and goals; excludes email, credentials, and identity numbers.");
        return new ProfileAndGoalsSnapshot(safe, goalList);
    }

    public TrackedPortfolioSnapshot getTrackedInvestments() {
        if (generalNewUserMode || investments == null) {
            throw new IllegalStateException("Tracked investments are unavailable.");
        }
        List<InvestmentDtos.InvestmentResponse> sips = investments.list(userId, InvestmentDtos.InvestmentType.SIP);
        List<InvestmentDtos.InvestmentResponse> fds = investments.list(userId, InvestmentDtos.InvestmentType.FIXED_DEPOSIT);
        record("getTrackedInvestments", "FinPilot user-entered tracked SIPs and fixed deposits",
                "User-entered tracking records only; not live linked brokerage, AMC, or bank balances.");
        return new TrackedPortfolioSnapshot(sips, fds);
    }

    /** Personal account tools attached ONLY when generalNewUserMode is false. */
    public final class PersonalTools {
        @Tool(description = "Read the signed-in user's financial summary, including surplus and emergency-fund coverage. Never use for another person.")
        public FinancialDtos.FinancialSummary getFinancialSummary(
                @ToolParam(description = "Emergency fund target in months, from 1 to 24") int emergencyTargetMonths) {
            return AssistantTools.this.getFinancialSummary(emergencyTargetMonths);
        }

        @Tool(description = "Read the signed-in user's saved income, expenses, savings, liabilities, EMI obligations, age range, dependents, and financial goals. Never use for another person.")
        public ProfileAndGoalsSnapshot getUserProfileAndGoals() {
            return AssistantTools.this.getUserProfileAndGoals();
        }

        @Tool(description = "Read the signed-in user's existing tracked SIP/lump-sum mutual funds and fixed deposits. User-entered records, not live linked accounts. Never use for another person.")
        public TrackedPortfolioSnapshot getTrackedInvestments() {
            return AssistantTools.this.getTrackedInvestments();
        }
    }

    void record(String name, String source, String assumption) {
        names.add(name);
        if (source != null && !source.isBlank()) sources.add(source);
        if (assumption != null && !assumption.isBlank()) assumptions.add(assumption);
    }

    void recordFundResearch(FundDtos.FundDetail result) {
        if (fundDetails.stream().noneMatch(detail -> detail.scheme().schemeCode().equals(result.scheme().schemeCode()))) {
            fundDetails.add(result);
            record("getMutualFundDetails", result.sourceName() + " (scheme code " + result.scheme().schemeCode()
                    + ": " + result.sourceUrl() + "); verify on AMFI: https://www.amfiindia.com/net-asset-value",
                    result.limitations());
        }
    }

    void recordSearch(FundDtos.FundPage page) {
        record("searchMutualFunds", page.sourceName() + " (terms: " + page.sourceTermsUrl() + ")", page.selectionNote());
    }

    private static void money(BigDecimal value, String name, boolean zeroAllowed) {
        if (value == null || value.signum() < (zeroAllowed ? 0 : 1) || value.precision() > 14
                || Math.max(0, value.scale()) > 2) throw new IllegalArgumentException("Invalid " + name + ".");
    }
    private static void rate(BigDecimal value) {
        if (value == null || value.signum() < 0 || value.compareTo(new BigDecimal("100")) > 0 || value.scale() > 4)
            throw new IllegalArgumentException("Annual rate must be between 0 and 100 percent.");
    }
    private static void range(int value, int min, int max, String name) {
        if (value < min || value > max) throw new IllegalArgumentException(name + " is outside the supported range.");
    }

    List<String> names() { return List.copyOf(new ArrayList<>(names)); }
    List<String> sources() { return List.copyOf(new ArrayList<>(sources)); }
    List<String> assumptions() { return List.copyOf(new ArrayList<>(assumptions)); }
    List<FundDtos.FundDetail> fundDetails() { return List.copyOf(fundDetails); }
}
