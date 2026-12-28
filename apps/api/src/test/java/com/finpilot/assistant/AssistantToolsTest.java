package com.finpilot.assistant;

import com.finpilot.financial.FinancialDtos;
import com.finpilot.financial.FinancialService;
import com.finpilot.research.FundResearchService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssistantToolsTest {
    private final FinancialService financial = mock(FinancialService.class);
    private final FundResearchService research = mock(FundResearchService.class);
    private final UUID authenticatedUser = UUID.randomUUID();
    private final AssistantTools tools = new AssistantTools(authenticatedUser, financial, research);

    @Test
    void summaryToolAlwaysUsesServerBoundAuthenticatedUser() {
        var summary = new FinancialDtos.FinancialSummary(BigDecimal.ZERO, null, BigDecimal.ZERO, BigDecimal.ZERO,
                6, BigDecimal.ZERO, BigDecimal.ZERO, null, "BUILDING_RESERVES", "Assumptions");
        when(financial.summary(authenticatedUser, 6)).thenReturn(summary);

        assertEquals(summary, tools.getFinancialSummary(6));
        verify(financial).summary(authenticatedUser, 6);
        assertEquals(java.util.List.of("getFinancialSummary"), tools.names());
        assertEquals(java.util.List.of("FinPilot profile and deterministic financial summary"), tools.sources());
    }

    @Test
    void rejectsInvalidToolArgumentsBeforeCallingCalculator() {
        assertThrows(IllegalArgumentException.class, () -> tools.projectSavingsGoal(
                new BigDecimal("-1"), BigDecimal.ZERO, BigDecimal.ZERO, 12));
        assertThrows(IllegalArgumentException.class, () -> tools.calculateFixedDeposit(
                new BigDecimal("1000"), new BigDecimal("7"), 10));
        assertThrows(IllegalArgumentException.class, () -> tools.getMutualFundDetails("../../other-host"));
        verify(financial, never()).goalProjection(org.mockito.ArgumentMatchers.any());
        verify(financial, never()).fixedDeposit(org.mockito.ArgumentMatchers.any());
        verify(research, never()).detail(org.mockito.ArgumentMatchers.anyString());
        assertEquals(java.util.List.of(), tools.names());
    }
}
