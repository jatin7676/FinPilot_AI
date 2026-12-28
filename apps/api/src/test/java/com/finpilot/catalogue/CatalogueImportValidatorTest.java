package com.finpilot.catalogue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.finpilot.catalogue.CatalogueDtos.ProductImportRecord;
import com.finpilot.catalogue.CatalogueDtos.ProductType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogueImportValidatorTest {
    private final CatalogueImportValidator validator = new CatalogueImportValidator();
    private final Instant now = Instant.parse("2026-10-22T00:00:00Z");

    @Test
    void acceptsValidSyntheticProductAndMutualFundMetadata() {
        assertEquals(2, validator.validate(List.of(product("sample-fd"), fund("sample-fund")), now).size());
    }

    @Test
    void rejectsDuplicateSlugsAndDuplicateSchemeVariants() {
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> validator.validate(List.of(product("same"), product("same")), now)).getMessage().contains("duplicate slug"));
        ProductImportRecord duplicateVariant = new ProductImportRecord("other-slug", "Demo Scheme", ProductType.MUTUAL_FUND,
                "Demo AMC", "Equity", "Sample", BigDecimal.ONE, "Demo AMC", "OPEN_ENDED", "DIRECT", "GROWTH",
                "Synthetic test", null, null, now, true);
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> validator.validate(List.of(fund("first-fund"), duplicateVariant), now)).getMessage().contains("duplicate mutual-fund"));
    }

    @Test
    void rejectsInvalidMoneyDatesUrlsAndIncompleteFundFields() {
        ProductImportRecord invalidMoney = new ProductImportRecord("bad-money", "Bad", ProductType.FIXED_DEPOSIT,
                "Provider", "FD", "Sample", new BigDecimal("-1.00"), null, null, null, null,
                "Synthetic test", null, null, now, true);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(List.of(invalidMoney), now));

        ProductImportRecord futureObservation = new ProductImportRecord("future", "Future", ProductType.FIXED_DEPOSIT,
                "Provider", "FD", "Sample", BigDecimal.ONE, null, null, null, null,
                "Synthetic test", null, null, now.plusSeconds(1), true);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(List.of(futureObservation), now));

        ProductImportRecord invalidUrl = new ProductImportRecord("bad-url", "Bad URL", ProductType.FIXED_DEPOSIT,
                "Provider", "FD", "Sample", BigDecimal.ONE, null, null, null, null,
                "Synthetic test", "javascript:alert(1)", null, now, true);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(List.of(invalidUrl), now));

        ProductImportRecord incompleteFund = new ProductImportRecord("bad-fund", "Fund", ProductType.MUTUAL_FUND,
                "Provider", "Equity", "Sample", BigDecimal.ONE, "AMC", "OPEN_ENDED", "DIRECT", null,
                "Synthetic test", null, LocalDate.of(2026, 10, 1), now, true);
        assertThrows(IllegalArgumentException.class, () -> validator.validate(List.of(incompleteFund), now));
    }

    @Test
    void freshnessPolicyLabelsSampleCurrentStaleAndMissingSeparately() {
        assertEquals(CatalogueDtos.DataStatus.SAMPLE, CatalogueFreshnessPolicy.status(true, null, now));
        assertEquals(CatalogueDtos.DataStatus.MISSING, CatalogueFreshnessPolicy.status(false, null, now));
        assertEquals(CatalogueDtos.DataStatus.CURRENT, CatalogueFreshnessPolicy.status(false, now.minusSeconds(29L * 86400), now));
        assertEquals(CatalogueDtos.DataStatus.STALE, CatalogueFreshnessPolicy.status(false, now.minusSeconds(31L * 86400), now));
    }

    private ProductImportRecord product(String slug) {
        return new ProductImportRecord(slug, "Sample FD", ProductType.FIXED_DEPOSIT, "Sample Provider", "Fixed deposit",
                "Synthetic test product", new BigDecimal("1000.00"), null, null, null, null,
                "Synthetic test dataset", null, LocalDate.of(2026, 10, 1), now, true);
    }

    private ProductImportRecord fund(String slug) {
        return new ProductImportRecord(slug, "Demo Scheme", ProductType.MUTUAL_FUND, "Demo AMC", "Equity",
                "Synthetic test scheme", new BigDecimal("500.00"), "Demo AMC", "OPEN_ENDED", "DIRECT", "GROWTH",
                "Synthetic test dataset", null, LocalDate.of(2026, 10, 1), now, true);
    }
}
