package com.finpilot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import com.finpilot.catalogue.CatalogueService;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PhaseOneIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired CatalogueService catalogueService;

    @Test
    void registrationLoginAndProfileOnboardingWork() throws Exception {
        String token = register("first@example.com", "correct-horse-battery");
        mvc.perform(get("/api/v1/profile").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyIncome").value(0));

        mvc.perform(put("/api/v1/profile").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Asha Sharma","preferredName":"Asha","city":"Pune","state":"Maharashtra",
                                 "ageRange":"AGE_25_34","companyName":"Example Labs","jobTitle":"Analyst",
                                 "industry":"Technology","dependentsCount":1,"monthlyIncome":45000,
                                 "monthlyExpenses":25000,"savingsBalance":60000,"liabilitiesBalance":10000,
                                 "monthlyObligations":2000,"employmentType":"FULL_TIME"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyIncome").value(45000))
                .andExpect(jsonPath("$.employmentType").value("FULL_TIME"))
                .andExpect(jsonPath("$.fullName").value("Asha Sharma"))
                .andExpect(jsonPath("$.companyName").value("Example Labs"))
                .andExpect(jsonPath("$.dependentsCount").value(1));

        mvc.perform(get("/api/v1/profile").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredName").value("Asha"))
                .andExpect(jsonPath("$.city").value("Pune"))
                .andExpect(jsonPath("$.ageRange").value("AGE_25_34"))
                .andExpect(jsonPath("$.jobTitle").value("Analyst"))
                .andExpect(jsonPath("$.industry").value("Technology"));

        MvcResult login = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("FIRST@example.com", "correct-horse-battery")))
                .andExpect(status().isOk()).andReturn();
        org.junit.jupiter.api.Assertions.assertTrue(login.getResponse().getContentAsString().contains("\"accessToken\":\""));
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("first@EXAMPLE.com", "another-password-123")))
                .andExpect(status().isConflict());
    }

    @Test
    void goalOperationsAreScopedToAuthenticatedUser() throws Exception {
        String owner = register("owner@example.com", "owner-password-123");
        String other = register("other@example.com", "other-password-123");
        MvcResult create = mvc.perform(post("/api/v1/goals").header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Emergency fund","targetAmount":100000,"targetDate":"2030-12-31","priority":"HIGH"}
                                """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.title").value("Emergency fund")).andReturn();
        String id = jsonString(create.getResponse().getContentAsString(), "id");

        mvc.perform(get("/api/v1/goals").header("Authorization", bearer(other)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0]").doesNotExist());
        mvc.perform(put("/api/v1/goals/{id}", id).header("Authorization", bearer(other))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Changed","targetAmount":100000,"targetDate":"2030-12-31","priority":"HIGH"}
                                """))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/goals/{id}", id).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/goals").header("Authorization", bearer(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Emergency fund"));
        mvc.perform(put("/api/v1/goals/{id}", id).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Rainy day fund","targetAmount":120000,"targetDate":"2031-12-31","priority":"MEDIUM"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Rainy day fund"));
        mvc.perform(delete("/api/v1/goals/{id}", id).header("Authorization", bearer(owner)))
                .andExpect(status().isNoContent());
    }

    @Test
    void protectsPrivateEndpointsAndRejectsInvalidInputs() throws Exception {
        mvc.perform(get("/api/v1/profile")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("bad-email", "short")))
                .andExpect(status().isBadRequest());
        String token = register("invalid@example.com", "safe-password-123");
        mvc.perform(put("/api/v1/profile").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monthlyIncome":-1,"monthlyExpenses":0,"savingsBalance":0,
                                 "liabilitiesBalance":0,"monthlyObligations":0,"employmentType":"OTHER"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void financialSummaryIsPrivateAndUsesDocumentedProfileRules() throws Exception {
        mvc.perform(get("/api/v1/financial/summary")).andExpect(status().isUnauthorized());
        String token = register("financial-summary@example.com", "safe-password-123");
        mvc.perform(put("/api/v1/profile").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monthlyIncome":45000,"monthlyExpenses":25000,"savingsBalance":60000,
                                 "liabilitiesBalance":10000,"monthlyObligations":2000,"employmentType":"FULL_TIME"}
                                """))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/financial/summary").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlySurplus").value(18000))
                .andExpect(jsonPath("$.savingsRatePercent").value(40))
                .andExpect(jsonPath("$.emergencyFundTarget").value(150000))
                .andExpect(jsonPath("$.emergencyFundGap").value(90000))
                .andExpect(jsonPath("$.emergencyCoverageMonths").value(2.4))
                .andExpect(jsonPath("$.netWorth").value(50000));
    }

    @Test
    void financialCalculatorsValidateInputsAndUseRoundedApiResults() throws Exception {
        String token = register("calculator@example.com", "safe-password-123");
        mvc.perform(post("/api/v1/financial/fd-scenario").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"principal\":100000,\"annualRatePercent\":8,\"tenureMonths\":12}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.maturityAmount").value(108243.22));
        mvc.perform(post("/api/v1/financial/fd-scenario").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"principal\":100000,\"annualRatePercent\":8,\"tenureMonths\":5}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/financial/sip-scenario").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"monthlyContribution\":0,\"annualRatePercent\":12,\"tenureMonths\":12}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void trackedSipAndFdEntriesPersistAndAreScopedToTheirOwner() throws Exception {
        mvc.perform(get("/api/v1/investments?type=SIP")).andExpect(status().isUnauthorized());
        String owner = register("investments-owner@example.com", "safe-password-123");
        String other = register("investments-other@example.com", "safe-password-123");

        MvcResult sip = mvc.perform(post("/api/v1/investments").header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"SIP","name":"Example Flexi Cap Fund","amount":5000,
                                 "frequency":"MONTHLY","startDate":"2025-01-01"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.frequency").value("MONTHLY"))
                .andExpect(jsonPath("$.name").value("Example Flexi Cap Fund")).andReturn();
        String sipId = jsonString(sip.getResponse().getContentAsString(), "id");

        mvc.perform(post("/api/v1/investments").header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"FIXED_DEPOSIT","name":"Example Bank","amount":100000,
                                 "frequency":"ONE_TIME","annualRatePercent":6.5,"tenureMonths":24,
                                 "startDate":"2025-06-01"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.annualRatePercent").value(6.5))
                .andExpect(jsonPath("$.tenureMonths").value(24));

        mvc.perform(get("/api/v1/investments?type=SIP").header("Authorization", bearer(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(sipId));
        mvc.perform(get("/api/v1/investments?type=FIXED_DEPOSIT").header("Authorization", bearer(other)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0]").doesNotExist());
        mvc.perform(put("/api/v1/investments/{id}", sipId).header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"SIP","name":"Example Flexi Cap Fund","amount":6000,
                                 "frequency":"YEARLY"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(6000))
                .andExpect(jsonPath("$.frequency").value("YEARLY"));
        mvc.perform(delete("/api/v1/investments/{id}", sipId).header("Authorization", bearer(other)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/investments").header("Authorization", bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"FIXED_DEPOSIT","name":"Missing details","amount":100000,
                                 "frequency":"ONE_TIME"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void catalogueListDetailAndComparisonExposeSyntheticProvenanceAndMissingValues() throws Exception {
        mvc.perform(get("/api/v1/catalogue/products"))
                .andExpect(status().isUnauthorized());
        String token = register("catalogue@example.com", "safe-password-123");
        mvc.perform(get("/api/v1/catalogue/products?page=0&size=2").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.totalItems").value(5))
                .andExpect(jsonPath("$.items[0].dataStatus").value("SAMPLE"))
                .andExpect(jsonPath("$.items[0].synthetic").value(true))
                .andExpect(jsonPath("$.items[0].sourceName").value("FinPilot synthetic demonstration dataset"));
        mvc.perform(get("/api/v1/catalogue/products?type=MUTUAL_FUND").header("Authorization", bearer(token)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(3));
        mvc.perform(get("/api/v1/catalogue/products/demo-nifty-index-direct-growth").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fundHouse").value("Demo Asset Manager"))
                .andExpect(jsonPath("$.plan").value("DIRECT"))
                .andExpect(jsonPath("$.option").value("GROWTH"))
                .andExpect(jsonPath("$.publishedDate").value("2026-10-20"));
        mvc.perform(post("/api/v1/catalogue/products/compare").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slugs\":[\"demo-nifty-index-direct-growth\",\"demo-nifty-index-regular-growth\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products.length()").value(2))
                .andExpect(jsonPath("$.products[0].publishedDate").value("2026-10-20"))
                .andExpect(jsonPath("$.products[1].publishedDate").doesNotExist())
                .andExpect(jsonPath("$.limitations").value(org.hamcrest.Matchers.containsString("no score, ranking")));
        mvc.perform(post("/api/v1/catalogue/products/compare").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slugs\":[\"demo-nifty-index-direct-growth\",\"demo-nifty-index-direct-growth\"]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/catalogue/products/unknown-product").header("Authorization", bearer(token)))
                .andExpect(status().isNotFound());
    }

    @Test
    void sampleImportIsValidatedAndIdempotent() {
        var sample = new com.finpilot.catalogue.CatalogueDtos.ProductImportRecord(
                "sample-bank-a-fixed-deposit-12m", "Sample Bank A Fixed Deposit (12 months)",
                com.finpilot.catalogue.CatalogueDtos.ProductType.FIXED_DEPOSIT, "Sample Bank A", "Fixed deposit",
                "Synthetic demonstration record for catalogue and comparison flows. This is not an available offer.",
                new java.math.BigDecimal("1000.00"), null, null, null, null,
                "FinPilot synthetic demonstration dataset", null, java.time.LocalDate.of(2026, 10, 20),
                java.time.Instant.parse("2026-10-21T00:00:00Z"), true);
        var result = catalogueService.importRecords(java.util.List.of(sample));
        org.junit.jupiter.api.Assertions.assertEquals(0, result.inserted());
        org.junit.jupiter.api.Assertions.assertEquals(1, result.updated());
    }

    private String register(String email, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(email, password)))
                .andExpect(status().isCreated()).andReturn();
        return jsonString(result.getResponse().getContentAsString(), "accessToken");
    }

    private String credentials(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }
    private String bearer(String token) { return "Bearer " + token; }
    private String jsonString(String json, String field) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\\"" + field + "\\\":\\\"([^\\\"]+)\\\"").matcher(json);
        if (!matcher.find()) throw new AssertionError("Missing JSON field: " + field);
        return matcher.group(1);
    }
}
