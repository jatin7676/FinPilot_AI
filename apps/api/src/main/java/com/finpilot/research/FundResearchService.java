package com.finpilot.research;

import static java.math.RoundingMode.HALF_UP;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.DayOfWeek;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;
import java.util.stream.StreamSupport;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.finpilot.research.FundDtos.ChartPoint;
import com.finpilot.research.FundDtos.FundDetail;
import com.finpilot.research.FundDtos.FundPage;
import com.finpilot.research.FundDtos.FundSummary;
import com.finpilot.research.FundDtos.MethodPoint;
import com.finpilot.research.FundDtos.PerformancePeriod;
import com.finpilot.research.FundDtos.ProviderMetrics;
import com.finpilot.research.FundDtos.RiskPeriod;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;

@Service
public class FundResearchService {
    private static final String SOURCE = "mfnav.in · NAV data from AMFI";
    private static final String SOURCE_TERMS = "https://mfnav.in/terms";
    private static final String SOURCE_ABOUT = "https://mfnav.in/about";
    private static final List<Category> REPRESENTATIVE_GROUPS = List.of(
            new Category("large-cap", "Large Cap Fund", "equity-scheme-large-cap-fund"),
            new Category("mid-cap", "Mid Cap Fund", "equity-scheme-mid-cap-fund"),
            new Category("small-cap", "Small Cap Fund", "equity-scheme-small-cap-fund"));
    private static final List<Category> ALL_CATEGORIES = List.of(
            new Category("large-cap", "Large Cap Fund", "equity-scheme-large-cap-fund"),
            new Category("mid-cap", "Mid Cap Fund", "equity-scheme-mid-cap-fund"),
            new Category("small-cap", "Small Cap Fund", "equity-scheme-small-cap-fund"),
            new Category("flexi-cap", "Flexi Cap Fund", "equity-scheme-flexi-cap-fund"),
            new Category("large-mid-cap", "Large & Mid Cap Fund", "equity-scheme-large-mid-cap-fund"),
            new Category("multi-cap", "Multi Cap Fund", "equity-scheme-multi-cap-fund"),
            new Category("elss", "ELSS – Tax Saver Fund", "equity-scheme-elss-tax-saver-fund"),
            new Category("index", "Index Funds/ETFs", "other-scheme-index-funds-etfs"),
            new Category("liquid", "Liquid Fund", "debt-scheme-liquid-fund"),
            new Category("short-term-debt", "Short Term Fund", "debt-scheme-short-term-fund"),
            new Category("gold", "Gold Fund", "other-scheme-fofs-overseas-domestic"),
            new Category("hybrid", "Aggressive Hybrid Fund", "hybrid-scheme-aggressive-hybrid-fund"));
    private static final BigDecimal MONTHLY_SIP = new BigDecimal("5000.00");
    private static final int NAV_PAGE_SIZE = 250;
    private static final long CACHE_TTL_SECONDS = 15 * 60;

    private final MfNavClient client;
    private final JdbcTemplate jdbc;
    private final boolean jdbcCache;
    private final ObjectMapper cacheMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final ConcurrentHashMap<String, Cached<FundDetail>> detailCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Cached<FundSummary>> summaryCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Cached<List<FundSummary>>> categoryCache = new ConcurrentHashMap<>();

    public FundResearchService(MfNavClient client) {
        this(client, null, "memory");
    }

    @Autowired
    public FundResearchService(MfNavClient client, JdbcTemplate jdbc,
            @Value("${finpilot.research.cache-store:memory}") String cacheStore) {
        this.client = client;
        this.jdbcCache = jdbc != null && "jdbc".equalsIgnoreCase(cacheStore == null ? "" : cacheStore.trim());
        this.jdbc = this.jdbcCache ? jdbc : null;
    }

    public FundPage list(String query, String group, String plan, String option, int page, int size) {
        String cleanQuery = query == null ? "" : query.trim();
        String cleanPlan = clean(plan);
        String cleanOption = clean(option);
        if (cleanQuery.isBlank() && clean(group).isBlank()) {
            List<FundSummary> items = new ArrayList<>();
            for (Category category : REPRESENTATIVE_GROUPS) {
                JsonNode response = client.categoryFunds(category.slug(), 1, 250);
                List<FundSummary> candidates = readSummaries(response.path("results"), category.group());
                candidates.stream().filter(FundResearchService::currentOpenGrowth)
                        .sorted(Comparator.comparing(FundSummary::fundHouse, String.CASE_INSENSITIVE_ORDER)
                                .thenComparing(FundSummary::schemeName, String.CASE_INSENSITIVE_ORDER))
                        .filter(uniqueFundHouse()).limit(10).forEach(items::add);
            }
            return page(items, page, size,
                    "30 representative, active Direct Growth examples: 10 per large-, mid-, and small-cap group, alphabetical by fund house. This is not a ranking. SIP availability and minimum contribution must be confirmed with the fund house.");
        }

        Category selectedCategory = categoryFor(group);
        List<FundSummary> matching;
        int upstreamTotal = -1;
        if (selectedCategory != null) {
            if ("gold".equals(selectedCategory.key())) {
                JsonNode response = client.search("gold fund", 1, 250);
                upstreamTotal = response.path("total").asInt(-1);
                matching = readSummaries(response.path("results"), selectedCategory.group()).stream()
                        .filter(fund -> {
                            String name = fund.schemeName().toLowerCase(Locale.ROOT);
                            return name.contains("gold") && !name.contains("world")
                                    && !name.contains("silver") && !name.contains("income and gold");
                        })
                        .toList();
            } else if ("index".equals(selectedCategory.key())) {
                JsonNode response = client.search("index fund", 1, 250);
                upstreamTotal = response.path("total").asInt(-1);
                matching = readSummaries(response.path("results"), selectedCategory.group()).stream()
                        .filter(fund -> {
                            String name = fund.schemeName().toLowerCase(Locale.ROOT);
                            return name.contains("index") && !name.contains("etf") && !name.contains("elss");
                        })
                        .toList();
            } else {
                matching = cachedCategoryFunds(selectedCategory);
            }
        } else {
            JsonNode response = client.search(cleanQuery.isBlank() ? " " : cleanQuery, 1, 250);
            upstreamTotal = response.path("total").asInt(-1);
            matching = readSummaries(response.path("results"), null);
        }
        String lowerQuery = cleanQuery.toLowerCase(Locale.ROOT);
        List<FundSummary> filtered = matching.stream()
                .filter(fund -> lowerQuery.isBlank() || fund.schemeName().toLowerCase(Locale.ROOT).contains(lowerQuery)
                        || fund.fundHouse().toLowerCase(Locale.ROOT).contains(lowerQuery))
                .filter(fund -> cleanPlan.isBlank() || fund.planType().equalsIgnoreCase(cleanPlan))
                .filter(fund -> cleanOption.isBlank() || fund.optionType().equalsIgnoreCase(cleanOption))
                .sorted(Comparator.comparing(FundSummary::schemeName, String.CASE_INSENSITIVE_ORDER)).toList();
        String note = upstreamTotal > 250
                ? "Showing the first 250 upstream matches (filtered alphabetically, unranked). Narrow your search to see additional schemes. Verify SIP availability and scheme terms with the fund house."
                : "Search results are alphabetical and unranked. Verify SIP availability and scheme terms with the fund house.";
        FundPage resultPage = page(filtered, page, size, note);
        return new FundPage(enrichMissingNav(resultPage.items()), resultPage.page(), resultPage.size(),
                resultPage.totalItems(), resultPage.sourceName(), resultPage.sourceTermsUrl(), resultPage.selectionNote());
    }

    /** Enriches search-endpoint summaries that omit latest NAV/date using cached lightweight /api/funds/{code} lookups. */
    private List<FundSummary> enrichMissingNav(List<FundSummary> items) {
        boolean needsEnrichment = items.stream().anyMatch(item -> item.latestNav() == null || item.latestNavDate() == null);
        if (!needsEnrichment) return items;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<CompletableFuture<FundSummary>> futures = items.stream()
                    .map(item -> (item.latestNav() != null && item.latestNavDate() != null)
                            ? CompletableFuture.completedFuture(item)
                            : CompletableFuture.supplyAsync(() -> enrichSummary(item), executor))
                    .toList();
            return futures.stream().map(CompletableFuture::join).toList();
        }
    }

    private FundSummary enrichSummary(FundSummary fallback) {
        Cached<FundSummary> cached = summaryCache.get(fallback.schemeCode());
        if (cached != null && !cached.expired()) return cached.value();
        if (jdbcCache) {
            FundSummary shared = readCache("summary:" + fallback.schemeCode(), new TypeReference<>() {});
            if (shared != null) {
                summaryCache.put(fallback.schemeCode(), new Cached<>(shared, Instant.now()));
                return shared;
            }
        }
        try {
            JsonNode node = client.fund(fallback.schemeCode());
            if (node == null || node.isMissingNode()) return fallback;
            FundSummary enriched = summary(node, fallback.marketCapGroup());
            summaryCache.put(fallback.schemeCode(), new Cached<>(enriched, Instant.now()));
            if (jdbcCache) writeCache("summary:" + fallback.schemeCode(), enriched);
            return enriched;
        } catch (Exception unavailable) {
            return fallback;
        }
    }

    /**
     * Picks an active Direct-Growth scheme with a longer NAV history (earliest scheme code, NOT a return ranking).
     */
    public FundSummary findEstablishedExample(String query, String group) {
        String cleanQuery = clean(query).toLowerCase(Locale.ROOT);
        Category selectedCategory = categoryFor(group);
        List<FundSummary> candidates = selectedCategory != null
                ? cachedCategoryFunds(selectedCategory)
                : readSummaries(client.search(cleanQuery.isBlank() ? " " : cleanQuery, 1, 250).path("results"), null);
        String effectiveQuery = cleanQuery;
        if (effectiveQuery.isBlank() && selectedCategory != null) {
            if ("index".equals(selectedCategory.key())) effectiveQuery = "nifty 50 index";
            else if ("gold".equals(selectedCategory.key())) effectiveQuery = "gold fund";
        }
        final String needle = effectiveQuery;
        List<FundSummary> filtered = candidates.stream()
                .filter(FundResearchService::currentOpenGrowth)
                .filter(fund -> needle.isBlank() || fund.schemeName().toLowerCase(Locale.ROOT).contains(needle)
                        || fund.fundHouse().toLowerCase(Locale.ROOT).contains(needle))
                .filter(fund -> !isNoisyVariant(selectedCategory == null ? "" : selectedCategory.key(), fund.schemeName()))
                .sorted(Comparator.comparingLong(FundResearchService::numericSchemeCode)
                        .thenComparing(FundSummary::schemeName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        if (!filtered.isEmpty()) return filtered.getFirst();
        if (selectedCategory != null && !needle.isBlank()) {
            return readSummaries(client.search(needle, 1, 250).path("results"), selectedCategory.group()).stream()
                    .filter(fund -> !fund.dormant() && "Direct".equalsIgnoreCase(fund.planType())
                            && "Growth".equalsIgnoreCase(fund.optionType()))
                    .filter(fund -> !isNoisyVariant(selectedCategory.key(), fund.schemeName()))
                    .sorted(Comparator.comparingLong(FundResearchService::numericSchemeCode))
                    .findFirst().orElse(null);
        }
        return null;
    }

    /** Finds a matching active Direct-Growth scheme record for a user's tracked investment name. */
    public FundSummary findDirectGrowthByName(String name) {
        String cleanName = clean(name);
        if (cleanName.length() < 4) return null;
        String lower = cleanName.toLowerCase(Locale.ROOT);
        JsonNode response = client.search(cleanName, 1, 250);
        List<FundSummary> directCandidates = readSummaries(response.path("results"), null).stream()
                .filter(fund -> !fund.dormant() && "Direct".equalsIgnoreCase(fund.planType()))
                .filter(fund -> {
                    String schemeLower = fund.schemeName().toLowerCase(Locale.ROOT);
                    return !schemeLower.contains("bonus") && !schemeLower.contains("idcw")
                            && !schemeLower.contains("dividend") && !schemeLower.contains("payout")
                            && !schemeLower.contains("reinvest");
                })
                .toList();
        List<FundSummary> growthOnly = directCandidates.stream()
                .filter(fund -> "Growth".equalsIgnoreCase(fund.optionType()))
                .sorted(Comparator.comparingInt(fund -> scoreNameMatch(fund.schemeName().toLowerCase(Locale.ROOT), lower)))
                .toList();
        if (!growthOnly.isEmpty()) return growthOnly.getFirst();
        List<FundSummary> fallback = directCandidates.stream()
                .filter(fund -> fund.schemeName().toLowerCase(Locale.ROOT).contains("growth")
                        || "Unknown".equalsIgnoreCase(fund.optionType()))
                .sorted(Comparator.comparingInt(fund -> scoreNameMatch(fund.schemeName().toLowerCase(Locale.ROOT), lower)))
                .toList();
        return fallback.isEmpty() ? null : fallback.getFirst();
    }

    public FundDetail detail(String schemeCode) {
        Cached<FundDetail> cached = detailCache.get(schemeCode);
        if (cached != null && !cached.expired()) return cached.value();
        if (jdbcCache) {
            FundDetail shared = readCache("detail:" + schemeCode, new TypeReference<>() {});
            if (shared != null) {
                detailCache.put(schemeCode, new Cached<>(shared, Instant.now()));
                return shared;
            }
        }
        FundDetail loaded = loadDetail(schemeCode);
        detailCache.put(schemeCode, new Cached<>(loaded, Instant.now()));
        if (jdbcCache) writeCache("detail:" + schemeCode, loaded);
        return loaded;
    }

    private FundDetail loadDetail(String schemeCode) {
        JsonNode fund = client.fund(schemeCode);
        String actualCode = text(fund, "scheme_code", schemeCode);
        LocalDate latestDate = date(fund, "latest_nav_date");
        BigDecimal latestNav = decimal(fund, "latest_nav");
        FundSummary summary = summary(fund, null);
        if (latestDate == null || latestNav == null || latestNav.signum() <= 0)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,
                    "No current NAV is available for this scheme.");

        LocalDate earliest = date(fund, "earliest_nav_date");
        List<Nav> history = loadHistory(actualCode, latestDate.minusYears(5), latestDate);
        List<PerformancePeriod> periods = List.of(1, 3, 5).stream()
                .map(years -> period(history, latestDate, latestNav, years))
                .toList();
        BigDecimal averageAum = decimal(fund, "average_aum_lakhs");
        if (averageAum != null) averageAum = averageAum.multiply(new BigDecimal("100000"));
        return new FundDetail(summary, text(fund, "fund_structure", null), earliest,
                date(fund, "scheme_launch_date"), averageAum, text(fund, "aum_period", null),
                date(fund, "aum_period_end"), periods, SOURCE,
                "https://mfnav.in/html/fund/" + actualCode,
                List.of(
                        new MethodPoint("Fund return", "NAV-only annualized return from the starting NAV to the latest NAV, adjusted for the exact number of days."),
                        new MethodPoint("Starting point", "Uses the nearest NAV on or before the target date, within a 7-day limit."),
                        new MethodPoint("History coverage", "Return measures require NAV observations for at least 90% of weekdays in the period. Weekends are excluded; holidays are not separately modeled."),
                        new MethodPoint("SIP illustration", "Assumes ₹5,000 invested at the first available NAV on or after the first of each month, within 7 days, then valued at the latest NAV."),
                        new MethodPoint("Risk & long-term metrics", "Volatility, max drawdown, Sharpe, Sortino, and 7Y/10Y/inception CAGR are reported directly from mfnav.in daily_metrics when available."),
                        new MethodPoint("Not included", "IDCW payouts, taxes, and exit loads are excluded from these NAV-based figures.")),
                "mfnav.in is an independent, unofficial aggregator and is not affiliated with AMFI, SEBI, or any AMC. Data is provided as-is; verify it with AMFI or the relevant AMC. Past NAV performance does not predict future results. NAV-only returns do not include IDCW payouts. SIP results are a standardized historical illustration, not actual investor account returns. Confirm scheme availability and SIP terms with the fund house.",
                readProviderMetrics(fund.path("daily_metrics")));
    }

    private ProviderMetrics readProviderMetrics(JsonNode metrics) {
        if (metrics == null || metrics.isMissingNode() || metrics.isNull()) return null;
        List<RiskPeriod> riskPeriods = List.of(1, 3, 5).stream()
                .map(years -> new RiskPeriod(years,
                        ratioToPercent(metrics, "vol_" + years + "y"),
                        ratioToPercent(metrics, "max_dd_" + years + "y"),
                        ratioRounded(metrics, "sharpe_" + years + "y"),
                        ratioRounded(metrics, "sortino_" + years + "y")))
                .filter(p -> p.volatilityPercent() != null || p.maxDrawdownPercent() != null
                        || p.sharpeRatio() != null || p.sortinoRatio() != null)
                .toList();
        BigDecimal cagr7 = ratioToPercent(metrics, "cagr_7y");
        BigDecimal cagr10 = ratioToPercent(metrics, "cagr_10y");
        BigDecimal cagrInception = ratioToPercent(metrics, "cagr_inception");
        if (cagr7 == null && cagr10 == null && cagrInception == null && riskPeriods.isEmpty()) return null;
        return new ProviderMetrics(date(metrics, "as_of_date"), cagr7, cagr10, cagrInception, riskPeriods);
    }

    private static BigDecimal ratioToPercent(JsonNode node, String field) {
        BigDecimal value = decimal(node, field);
        return value == null ? null : value.multiply(new BigDecimal("100")).setScale(2, HALF_UP);
    }

    private static BigDecimal ratioRounded(JsonNode node, String field) {
        BigDecimal value = decimal(node, field);
        return value == null ? null : value.setScale(2, HALF_UP);
    }

    private List<Nav> loadHistory(String schemeCode, LocalDate start, LocalDate end) {
        List<Nav> values = new ArrayList<>();
        int page = 1;
        while (page <= 10) {
            JsonNode response = client.navHistory(schemeCode, start.toString(), end.toString(), page, NAV_PAGE_SIZE);
            JsonNode data = response.path("data");
            if (!data.isArray() || data.isEmpty()) break;
            StreamSupport.stream(data.spliterator(), false).map(node -> new Nav(date(node, "nav_date"), decimal(node, "nav")))
                    .filter(nav -> nav.date() != null && nav.value() != null && nav.value().signum() > 0).forEach(values::add);
            int total = response.path("total").asInt(values.size());
            if (values.size() >= total || data.size() < NAV_PAGE_SIZE) break;
            page++;
        }
        return values.stream().distinct().sorted(Comparator.comparing(Nav::date)).toList();
    }

    private PerformancePeriod period(List<Nav> history, LocalDate latestDate, BigDecimal latestNav, int years) {
        LocalDate target = latestDate.minusYears(years);
        Nav start = history.stream().filter(nav -> !nav.date().isAfter(target)).max(Comparator.comparing(Nav::date)).orElse(null);
        if (start == null || ChronoUnit.DAYS.between(start.date(), target) > 7) {
            return new PerformancePeriod(years, null, latestDate, null, null, null, null, null, List.of());
        }
        List<ChartPoint> chart = chart(history, start, latestNav, target, latestDate);
        if (!hasAdequateCoverage(history, start.date(), latestDate)) {
            return new PerformancePeriod(years, start.date(), latestDate, null, null, null, null, null, chart);
        }
        long elapsedDays = ChronoUnit.DAYS.between(start.date(), latestDate);
        if (elapsedDays <= 0) return new PerformancePeriod(years, start.date(), latestDate, null, null, null, null, null, chart);
        double ratio = latestNav.doubleValue() / start.value().doubleValue();
        BigDecimal cagr = percent(StrictMath.pow(ratio, 365.2425d / elapsedDays) - 1d);
        BigDecimal totalReturn = percent(ratio - 1d);
        SipResult sip = sip(history, target, latestDate, latestNav);
        return new PerformancePeriod(years, start.date(), latestDate, cagr, totalReturn,
                sip == null ? null : percent(sip.xirr()),
                sip == null ? null : money(sip.invested()), sip == null ? null : money(sip.finalValue()), chart);
    }

    private boolean hasAdequateCoverage(List<Nav> history, LocalDate start, LocalDate end) {
        long expectedWeekdays = 0;
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) expectedWeekdays++;
        }
        long observed = history.stream().filter(nav -> !nav.date().isBefore(start) && !nav.date().isAfter(end)).count();
        return expectedWeekdays > 0 && observed >= Math.ceil(expectedWeekdays * 0.90d);
    }

    private List<ChartPoint> chart(List<Nav> history, Nav start, BigDecimal latestNav, LocalDate target, LocalDate end) {
        List<ChartPoint> points = new ArrayList<>();
        points.add(new ChartPoint(start.date(), new BigDecimal("100.00"), start.value()));
        LocalDate month = target.withDayOfMonth(1).plusMonths(1);
        while (month.isBefore(end)) {
            LocalDate chartMonth = month;
            Nav nav = history.stream().filter(candidate -> !candidate.date().isBefore(chartMonth))
                    .filter(candidate -> ChronoUnit.DAYS.between(chartMonth, candidate.date()) <= 7).findFirst().orElse(null);
            if (nav != null && nav.date().isAfter(start.date())) {
                points.add(new ChartPoint(nav.date(), indexValue(nav.value(), start.value()), nav.value()));
            }
            month = month.plusMonths(1);
        }
        points.add(new ChartPoint(end, indexValue(latestNav, start.value()), latestNav));
        return points.stream().collect(java.util.stream.Collectors.toMap(ChartPoint::date, value -> value, (left, right) -> right,
                java.util.TreeMap::new)).values().stream().toList();
    }

    private SipResult sip(List<Nav> history, LocalDate target, LocalDate end, BigDecimal latestNav) {
        List<CashFlow> cashflows = new ArrayList<>();
        BigDecimal units = BigDecimal.ZERO;
        BigDecimal invested = BigDecimal.ZERO;
        LocalDate contributionMonth = target.withDayOfMonth(1);
        if (contributionMonth.isBefore(target)) contributionMonth = contributionMonth.plusMonths(1);
        while (!contributionMonth.isAfter(end)) {
            LocalDate planned = contributionMonth;
            Nav nav = history.stream().filter(candidate -> !candidate.date().isBefore(planned))
                    .filter(candidate -> ChronoUnit.DAYS.between(planned, candidate.date()) <= 7).findFirst().orElse(null);
            if (nav != null && !nav.date().isAfter(end)) {
                units = units.add(MONTHLY_SIP.divide(nav.value(), 12, HALF_UP));
                invested = invested.add(MONTHLY_SIP);
                cashflows.add(new CashFlow(nav.date(), MONTHLY_SIP.negate().doubleValue()));
            }
            contributionMonth = contributionMonth.plusMonths(1);
        }
        if (cashflows.size() < 2) return null;
        BigDecimal finalValue = units.multiply(latestNav);
        cashflows.add(new CashFlow(end, finalValue.doubleValue()));
        Double xirr = xirr(cashflows);
        return xirr == null ? null : new SipResult(xirr, invested, finalValue);
    }

    private Double xirr(List<CashFlow> flows) {
        LocalDate first = flows.getFirst().date();
        double low = -0.9999d, high = 10d;
        double lowValue = npv(flows, first, low), highValue = npv(flows, first, high);
        if (lowValue * highValue > 0) return null;
        for (int index = 0; index < 160; index++) {
            double middle = (low + high) / 2d;
            double value = npv(flows, first, middle);
            if (StrictMath.abs(value) < 0.000001d) return middle;
            if (lowValue * value <= 0) { high = middle; highValue = value; }
            else { low = middle; lowValue = value; }
        }
        return (low + high) / 2d;
    }

    private double npv(List<CashFlow> flows, LocalDate first, double rate) {
        return flows.stream().mapToDouble(flow -> flow.amount() / StrictMath.pow(1d + rate,
                ChronoUnit.DAYS.between(first, flow.date()) / 365.0d)).sum();
    }

    private List<FundSummary> readSummaries(JsonNode items, String group) {
        List<FundSummary> summaries = new ArrayList<>();
        if (items != null && items.isArray()) items.forEach(node -> summaries.add(summary(node, group)));
        return summaries;
    }

    private FundSummary summary(JsonNode node, String group) {
        return new FundSummary(text(node, "scheme_code", ""), text(node, "scheme_name", "Unnamed scheme"),
                text(node, "fund_house", "Unknown fund house"), text(node, "plan_type", "Unknown"),
                text(node, "option_type", "Unknown"), text(node, "isin", null), text(node, "category", "Unknown"),
                text(node, "sub_category", "Unknown"), group == null ? groupFor(text(node, "sub_category", "")) : group,
                decimal(node, "latest_nav"), date(node, "latest_nav_date"), node.path("is_dormant").asBoolean(false));
    }

    private FundPage page(List<FundSummary> all, int page, int size, String note) { return page(all, page, size, note, all.size()); }
    private FundPage page(List<FundSummary> all, int page, int size, String note, long reportedTotal) {
        int from = Math.min(all.size(), page * size);
        int to = Math.min(all.size(), from + size);
        return new FundPage(all.subList(from, to), page, size, reportedTotal, SOURCE, SOURCE_TERMS, note);
    }

    private Predicate<FundSummary> uniqueFundHouse() {
        Set<String> seen = new HashSet<>();
        return fund -> seen.add(fund.fundHouse().toLowerCase(Locale.ROOT));
    }

    private static boolean currentOpenGrowth(FundSummary fund) {
        return !fund.dormant() && fund.latestNav() != null && fund.latestNavDate() != null
                && "Direct".equalsIgnoreCase(fund.planType()) && "Growth".equalsIgnoreCase(fund.optionType());
    }

    private List<FundSummary> cachedCategoryFunds(Category category) {
        Cached<List<FundSummary>> cached = categoryCache.get(category.slug());
        if (cached != null && !cached.expired()) return cached.value();
        if (jdbcCache) {
            List<FundSummary> shared = readCache("cat:" + category.slug(), new TypeReference<>() {});
            if (shared != null) {
                categoryCache.put(category.slug(), new Cached<>(shared, Instant.now()));
                return shared;
            }
        }
        JsonNode response = client.categoryFunds(category.slug(), 1, 250);
        List<FundSummary> items = List.copyOf(readSummaries(response.path("results"), category.group()));
        categoryCache.put(category.slug(), new Cached<>(items, Instant.now()));
        if (jdbcCache) writeCache("cat:" + category.slug(), items);
        return items;
    }

    private <T> T readCache(String key, TypeReference<T> type) {
        try {
            Instant now = Instant.now();
            var rows = jdbc.query(
                    "SELECT payload_json FROM finpilot.research_cache WHERE cache_key = ? AND expires_at >= ?",
                    (rs, row) -> rs.getString("payload_json"), key, Timestamp.from(now));
            if (rows.isEmpty()) return null;
            return cacheMapper.readValue(rows.getFirst(), type);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void writeCache(String key, Object value) {
        try {
            Instant now = Instant.now();
            Instant expires = now.plusSeconds(CACHE_TTL_SECONDS);
            String json = cacheMapper.writeValueAsString(value);
            int updated = jdbc.update(
                    "UPDATE finpilot.research_cache SET payload_json = ?, stored_at = ?, expires_at = ? WHERE cache_key = ?",
                    json, Timestamp.from(now), Timestamp.from(expires), key);
            if (updated == 0) {
                jdbc.update(
                        "INSERT INTO finpilot.research_cache (cache_key, payload_json, stored_at, expires_at) VALUES (?, ?, ?, ?)",
                        key, json, Timestamp.from(now), Timestamp.from(expires));
            }
            jdbc.update("DELETE FROM finpilot.research_cache WHERE expires_at < ?", Timestamp.from(now));
        } catch (Exception ignored) {
            // Cache write failures never break live research reads.
        }
    }

    private static Category categoryFor(String group) {
        if (group == null || group.isBlank()) return null;
        String lower = group.trim().toLowerCase(Locale.ROOT);
        return ALL_CATEGORIES.stream().filter(category -> category.group().equalsIgnoreCase(group)
                || category.key().equalsIgnoreCase(group)
                || (lower.contains("flexi") && "flexi-cap".equals(category.key()))
                || (lower.contains("nifty") && "index".equals(category.key()))
                || (lower.contains("index") && "index".equals(category.key()))
                || (lower.contains("elss") && "elss".equals(category.key()))
                || (lower.contains("liquid") && "liquid".equals(category.key()))
                || ((lower.contains("short term") || lower.contains("short-term") || lower.equals("debt") || lower.contains("debt fund"))
                        && "short-term-debt".equals(category.key()))
                || (lower.contains("gold") && "gold".equals(category.key()))
                || (lower.contains("hybrid") && "hybrid".equals(category.key()))).findFirst().orElse(null);
    }

    private static boolean isNoisyVariant(String categoryKey, String schemeName) {
        String lower = schemeName.toLowerCase(Locale.ROOT);
        if ("index".equals(categoryKey)) {
            return lower.contains("elss") || lower.contains("equal weight") || lower.contains("momentum")
                    || lower.contains("value") || lower.contains("alpha") || lower.contains("quality")
                    || lower.contains("next 50") || lower.contains("midcap") || lower.contains("smallcap")
                    || lower.contains("shariah") || lower.contains("etf");
        }
        if ("gold".equals(categoryKey)) {
            return lower.contains("world") || lower.contains("silver") || lower.contains("income")
                    || lower.contains("mining") || lower.contains("equity");
        }
        return false;
    }

    private static long numericSchemeCode(FundSummary fund) {
        try { return Long.parseLong(fund.schemeCode()); }
        catch (NumberFormatException ignored) { return Long.MAX_VALUE; }
    }

    private static int scoreNameMatch(String candidate, String target) {
        if (candidate.startsWith(target)) return 0;
        if (candidate.contains(target)) return 1;
        return 2;
    }

    private static String groupFor(String subCategory) {
        if (subCategory.equalsIgnoreCase("Large Cap Fund")) return "Large cap";
        if (subCategory.equalsIgnoreCase("Mid Cap Fund")) return "Mid cap";
        if (subCategory.equalsIgnoreCase("Small Cap Fund")) return "Small cap";
        return subCategory;
    }

    private static String clean(String value) { return value == null ? "" : value.trim(); }
    private static String text(JsonNode node, String field, String fallback) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? fallback : value.asText();
    }
    private static LocalDate date(JsonNode node, String field) {
        String value = text(node, field, null);
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }
    private static BigDecimal decimal(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNumber() ? value.decimalValue() : null;
    }
    private static BigDecimal money(BigDecimal value) { return value.setScale(2, HALF_UP); }
    private static BigDecimal percent(double value) { return BigDecimal.valueOf(value * 100d).setScale(2, HALF_UP); }
    private static BigDecimal indexValue(BigDecimal value, BigDecimal base) { return value.multiply(new BigDecimal("100")).divide(base, 4, RoundingMode.HALF_UP).setScale(2, HALF_UP); }

    private record Category(String key, String group, String slug) {}
    private record Cached<T>(T value, Instant storedAt) {
        boolean expired() { return storedAt.plusSeconds(CACHE_TTL_SECONDS).isBefore(Instant.now()); }
    }
    private record Nav(LocalDate date, BigDecimal value) {}
    private record CashFlow(LocalDate date, double amount) {}
    private record SipResult(double xirr, BigDecimal invested, BigDecimal finalValue) {}
}
