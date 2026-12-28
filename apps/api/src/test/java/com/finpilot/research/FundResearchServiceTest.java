package com.finpilot.research;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.DayOfWeek;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.finpilot.research.FundDtos.FundDetail;
import com.finpilot.research.FundDtos.FundPage;
import org.junit.jupiter.api.Test;

class FundResearchServiceTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void representativeCatalogueContainsTenAlphabeticalDistinctFundHousesPerCapGroup() {
        MfNavClient client = mock(MfNavClient.class);
        when(client.categoryFunds(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(1), org.mockito.ArgumentMatchers.eq(250)))
                .thenAnswer(invocation -> categoryResponse(invocation.getArgument(0)));

        FundPage page = new FundResearchService(client).list(null, null, null, null, 0, 30);

        assertEquals(30, page.items().size());
        assertEquals(30, page.totalItems());
        assertEquals(10, page.items().stream().filter(fund -> "Large Cap Fund".equals(fund.marketCapGroup())).count());
        assertEquals(10, page.items().stream().filter(fund -> "Mid Cap Fund".equals(fund.marketCapGroup())).count());
        assertEquals(10, page.items().stream().filter(fund -> "Small Cap Fund".equals(fund.marketCapGroup())).count());
        assertTrue(page.selectionNote().contains("not a ranking"));
    }

    @Test
    void searchFiltersBySchemeNamePlanAndOptionWithoutChangingSourceRecords() {
        MfNavClient client = mock(MfNavClient.class);
        ArrayNode results = mapper.createArrayNode();
        results.add(mapper.createObjectNode().put("scheme_code", "10001").put("scheme_name", "Alpha Equity Direct Growth")
                .put("fund_house", "Alpha AMC").put("plan_type", "Direct").put("option_type", "Growth")
                .put("category", "Equity Scheme").put("sub_category", "Large Cap Fund").put("latest_nav", 100)
                .put("latest_nav_date", "2026-10-21").put("is_dormant", false));
        results.add(mapper.createObjectNode().put("scheme_code", "10002").put("scheme_name", "Alpha Equity Regular IDCW")
                .put("fund_house", "Alpha AMC").put("plan_type", "Regular").put("option_type", "IDCW")
                .put("category", "Equity Scheme").put("sub_category", "Large Cap Fund").put("latest_nav", 90)
                .put("latest_nav_date", "2026-10-21").put("is_dormant", false));
        ObjectNode response = mapper.createObjectNode().put("total", 2).set("results", results);
        when(client.search("Alpha", 1, 250)).thenReturn(response);

        FundPage page = new FundResearchService(client).list("Alpha", null, "Direct", "Growth", 0, 30);

        assertEquals(1, page.items().size());
        assertEquals("10001", page.items().getFirst().schemeCode());
        assertEquals(1, page.totalItems());
    }

    @Test
    void detailCalculatesAvailableOneThreeAndFiveYearFundAndSipMeasuresFromNavHistory() {
        MfNavClient client = mock(MfNavClient.class);
        LocalDate start = LocalDate.of(2021, 10, 20);
        LocalDate end = LocalDate.of(2026, 10, 20);
        ObjectNode fund = mapper.createObjectNode().put("scheme_code", "123456")
                .put("scheme_name", "Example Direct Growth").put("fund_house", "Example AMC")
                .put("plan_type", "Direct").put("option_type", "Growth").put("category", "Equity Scheme")
                .put("sub_category", "Large Cap Fund").put("latest_nav", 160).put("latest_nav_date", end.toString())
                .put("earliest_nav_date", start.toString());
        fund.set("daily_metrics", mapper.createObjectNode()
                .put("as_of_date", end.toString())
                .put("cagr_7y", 0.1425).put("cagr_10y", 0.1310).put("cagr_inception", 0.1550)
                .put("vol_3y", 0.1120).put("max_dd_3y", -0.1450).put("sharpe_3y", 0.654).put("sortino_3y", 1.234));
        ArrayNode data = mapper.createArrayNode();
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            if (date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY) continue;
            int month = (int) java.time.temporal.ChronoUnit.MONTHS.between(start.withDayOfMonth(1), date.withDayOfMonth(1));
            data.add(mapper.createObjectNode().put("nav_date", date.toString()).put("nav", 100 + month));
        }
        ObjectNode history = mapper.createObjectNode().put("total", data.size()).set("data", data);
        when(client.fund("123456")).thenReturn(fund);
        when(client.navHistory("123456", start.toString(), end.toString(), 1, 250)).thenReturn(history);

        FundDetail detail = new FundResearchService(client).detail("123456");

        assertEquals(3, detail.performance().size());
        assertEquals(java.util.List.of(1, 3, 5), detail.performance().stream().map(period -> period.years()).toList());
        assertTrue(detail.performance().stream().allMatch(period -> period.fundCagrPercent() != null));
        assertTrue(detail.performance().stream().allMatch(period -> period.sipXirrPercent() != null));
        assertTrue(detail.performance().stream().allMatch(period -> period.chart().size() > 2));
        assertNotNull(detail.providerMetrics());
        assertEquals(new BigDecimal("14.25"), detail.providerMetrics().cagr7yPercent());
        assertEquals(new BigDecimal("13.10"), detail.providerMetrics().cagr10yPercent());
        assertEquals(new BigDecimal("15.50"), detail.providerMetrics().cagrInceptionPercent());
        assertEquals(1, detail.providerMetrics().riskPeriods().size());
        assertEquals(new BigDecimal("-14.50"), detail.providerMetrics().riskPeriods().getFirst().maxDrawdownPercent());
        assertEquals(new BigDecimal("11.20"), detail.providerMetrics().riskPeriods().getFirst().volatilityPercent());
        assertEquals(new BigDecimal("0.65"), detail.providerMetrics().riskPeriods().getFirst().sharpeRatio());
        assertNotNull(detail.methodology());
        assertTrue(detail.methodology().stream().anyMatch(method -> method.detail().contains("IDCW payouts")));
    }

    @Test
    void detailKeepsPerformanceUnavailableWhenHistoryIsShort() {
        MfNavClient client = mock(MfNavClient.class);
        LocalDate end = LocalDate.of(2026, 10, 20);
        ObjectNode fund = mapper.createObjectNode().put("scheme_code", "123456")
                .put("scheme_name", "New Direct Growth").put("fund_house", "New AMC")
                .put("plan_type", "Direct").put("option_type", "Growth").put("category", "Equity Scheme")
                .put("sub_category", "Small Cap Fund").put("latest_nav", 110).put("latest_nav_date", end.toString());
        ArrayNode data = mapper.createArrayNode();
        LocalDate start = end.minusMonths(42);
        for (LocalDate date = start; !date.isAfter(end); date = date.plusDays(1)) {
            if (date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY) continue;
            int month = (int) java.time.temporal.ChronoUnit.MONTHS.between(start.withDayOfMonth(1), date.withDayOfMonth(1));
            data.add(mapper.createObjectNode().put("nav_date", date.toString()).put("nav", 100 + month / 3));
        }
        ObjectNode history = mapper.createObjectNode().put("total", data.size()).set("data", data);
        when(client.fund("123456")).thenReturn(fund);
        when(client.navHistory("123456", end.minusYears(5).toString(), end.toString(), 1, 250)).thenReturn(history);

        FundDetail detail = new FundResearchService(client).detail("123456");

        assertNotNull(detail.performance().getFirst().fundCagrPercent());
        assertNotNull(detail.performance().get(1).fundCagrPercent());
        assertNull(detail.performance().get(2).fundCagrPercent());
        assertTrue(detail.performance().get(2).chart().isEmpty());
    }

    @Test
    void goldCategoryFiltersOutNonGoldFofsAndEnrichesMissingSearchNav() {
        MfNavClient client = mock(MfNavClient.class);
        ArrayNode results = mapper.createArrayNode();
        results.add(mapper.createObjectNode().put("scheme_code", "120473")
                .put("scheme_name", "Axis Gold Fund - Direct Plan - Growth option")
                .put("fund_house", "Axis Mutual Fund").put("plan_type", "Direct").put("option_type", "Growth")
                .put("category", "Other Scheme").put("sub_category", "FoFs (Overseas/Domestic)"));
        results.add(mapper.createObjectNode().put("scheme_code", "132175")
                .put("scheme_name", "Example Aggressive Hybrid Omni FOF - Regular - IDCW")
                .put("fund_house", "Example AMC").put("plan_type", "Regular").put("option_type", "IDCW")
                .put("category", "Other Scheme").put("sub_category", "FoFs (Overseas/Domestic)"));
        results.add(mapper.createObjectNode().put("scheme_code", "119344")
                .put("scheme_name", "Example World Gold Fund - Direct Plan - Growth")
                .put("fund_house", "Example AMC").put("plan_type", "Direct").put("option_type", "Growth")
                .put("category", "Other Scheme").put("sub_category", "FoFs (Overseas/Domestic)"));
        ObjectNode searchResp = mapper.createObjectNode().put("total", 3).set("results", results);
        ObjectNode fundDetail = mapper.createObjectNode().put("scheme_code", "120473")
                .put("scheme_name", "Axis Gold Fund - Direct Plan - Growth option")
                .put("fund_house", "Axis Mutual Fund").put("plan_type", "Direct").put("option_type", "Growth")
                .put("category", "Other Scheme").put("sub_category", "FoFs (Overseas/Domestic)")
                .put("latest_nav", 39.2324).put("latest_nav_date", "2026-12-24").put("is_dormant", false);
        when(client.search("gold fund", 1, 250)).thenReturn(searchResp);
        when(client.fund("120473")).thenReturn(fundDetail);

        FundPage page = new FundResearchService(client).list(null, "gold", "Direct", "Growth", 0, 30);

        assertEquals(1, page.items().size());
        assertEquals("120473", page.items().getFirst().schemeCode());
        assertEquals(new BigDecimal("39.2324"), page.items().getFirst().latestNav());
        assertEquals(LocalDate.of(2026, 12, 24), page.items().getFirst().latestNavDate());
    }

    @Test
    void indexCategoryFiltersOutElssAndEtfs() {
        MfNavClient client = mock(MfNavClient.class);
        ArrayNode results = mapper.createArrayNode();
        results.add(mapper.createObjectNode().put("scheme_code", "120716")
                .put("scheme_name", "UTI Nifty 50 Index Fund - Growth Option- Direct")
                .put("fund_house", "UTI Mutual Fund").put("plan_type", "Direct").put("option_type", "Growth")
                .put("category", "Other Scheme").put("sub_category", "Index Funds/ETFs"));
        results.add(mapper.createObjectNode().put("scheme_code", "151165")
                .put("scheme_name", "360 ONE ELSS Tax Saver Nifty 50 Index Fund - Direct Plan - Growth")
                .put("fund_house", "360 ONE Mutual Fund").put("plan_type", "Direct").put("option_type", "Growth")
                .put("category", "Other Scheme").put("sub_category", "Index Funds/ETFs"));
        results.add(mapper.createObjectNode().put("scheme_code", "199999")
                .put("scheme_name", "Example Nifty 50 Index ETF - Direct Growth")
                .put("fund_house", "Example AMC").put("plan_type", "Direct").put("option_type", "Growth")
                .put("category", "Other Scheme").put("sub_category", "Index Funds/ETFs"));
        ObjectNode searchResp = mapper.createObjectNode().put("total", 3).set("results", results);
        ObjectNode fundDetail = mapper.createObjectNode().put("scheme_code", "120716")
                .put("scheme_name", "UTI Nifty 50 Index Fund - Growth Option- Direct")
                .put("fund_house", "UTI Mutual Fund").put("plan_type", "Direct").put("option_type", "Growth")
                .put("category", "Other Scheme").put("sub_category", "Index Funds/ETFs")
                .put("latest_nav", 178.0805).put("latest_nav_date", "2026-12-24").put("is_dormant", false);
        when(client.search("index fund", 1, 250)).thenReturn(searchResp);
        when(client.fund("120716")).thenReturn(fundDetail);

        FundPage page = new FundResearchService(client).list(null, "index", "Direct", "Growth", 0, 30);

        assertEquals(1, page.items().size());
        assertEquals("120716", page.items().getFirst().schemeCode());
        assertEquals(new BigDecimal("178.0805"), page.items().getFirst().latestNav());
    }

    private JsonNode categoryResponse(String categorySlug) {
        String categoryName = categorySlug.contains("large") ? "Large Cap Fund" : categorySlug.contains("mid") ? "Mid Cap Fund" : "Small Cap Fund";
        ArrayNode results = mapper.createArrayNode();
        for (int index = 0; index < 12; index++) {
            results.add(mapper.createObjectNode().put("scheme_code", String.valueOf(index + 1000))
                    .put("scheme_name", String.format("Fund %02d Direct Growth", index))
                    .put("fund_house", String.format("AMC %02d", index)).put("plan_type", "Direct")
                    .put("option_type", "Growth").put("category", "Equity Scheme").put("sub_category", categoryName)
                    .put("latest_nav", new BigDecimal("10.00")).put("latest_nav_date", "2026-10-21")
                    .put("is_dormant", false));
        }
        return mapper.createObjectNode().set("results", results);
    }
}
