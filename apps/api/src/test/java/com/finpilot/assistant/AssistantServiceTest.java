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
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssistantServiceTest {
    @Test
    void fundRequestPrefetchesVerifiedResearchAndReturnsItSeparatelyFromModelText() {
        AssistantModel model = mock(AssistantModel.class);
        FundResearchService research = mock(FundResearchService.class);
        var scheme = new FundDtos.FundSummary("123456", "Example Large Cap Direct Growth", "Example AMC",
                "Direct", "Growth", null, "Equity Scheme", "Large Cap Fund", "Large cap",
                new BigDecimal("100.00"), LocalDate.of(2026, 10, 21), false);
        var page = new FundDtos.FundPage(List.of(scheme), 0, 10, 1, "mfnav", "https://mfnav.in/terms", "unranked");
        var detail = new FundDtos.FundDetail(scheme, "Open Ended", null, null, null, null, null,
                List.of(), "mfnav.in", "https://mfnav.in/html/fund/123456", List.of(), "Historical data only.");
        when(research.list("", "Large Cap Fund", "Direct", "Growth", 0, 10)).thenReturn(page);
        when(research.detail("123456")).thenReturn(detail);
        when(model.complete(anyList(), anyString(), anyString(), any()))
                .thenReturn(new AssistantDtos.ModelAnswer("Here is a category-matched example.", List.of(), List.of(), null,
                        List.of(new AssistantDtos.FollowUpQuestion("Risk appetite?", List.of("Moderate", "High")))));

        var service = new AssistantService(model, new AssistantConversationStore(), mock(FinancialService.class),
                research, true, "test-model", "test-key");
        var response = service.ask(UUID.randomUUID(), "Show me large cap mutual fund schemes", null);

        assertEquals(1, response.researchExamples().size());
        assertEquals("Example Large Cap Direct Growth", response.researchExamples().getFirst().scheme().schemeName());
        assertEquals(1, response.followUpQuestions().size());
        verify(model).complete(anyList(), anyString(), contains("Example Large Cap Direct Growth"), any());
        assertTrue(response.sources().stream().anyMatch(source -> source.contains("amfiindia.com/net-asset-value")));
    }

    @Test
    void personalPlanPreloadsProfileGoalsTrackedSipsAndDeterministicProjections() {
        AssistantModel model = mock(AssistantModel.class);
        FinancialService financial = new FinancialService(null) {
            @Override
            public FinancialDtos.FinancialSummary summary(UUID userId, int emergencyTargetMonths) {
                return new FinancialDtos.FinancialSummary(new BigDecimal("35000.00"), new BigDecimal("43.75"),
                        new BigDecimal("30000.00"), new BigDecimal("-460000.00"), emergencyTargetMonths,
                        new BigDecimal("90000.00"), new BigDecimal("50000.00"), new BigDecimal("2.6667"),
                        "BUILDING_RESERVES", "Summary assumptions.");
            }
        };
        ProfileService profiles = mock(ProfileService.class);
        GoalService goals = mock(GoalService.class);
        InvestmentService investments = mock(InvestmentService.class);
        FundResearchService research = mock(FundResearchService.class);
        UUID userId = UUID.randomUUID();
        when(profiles.get(userId)).thenReturn(new ProfileDtos.ProfileResponse(userId, "Synth", "Synth", "Pune", "MH",
                ProfileDtos.AgeRange.AGE_25_34, null, null, null, 0,
                new BigDecimal("80000.00"), new BigDecimal("15000.00"), new BigDecimal("40000.00"),
                new BigDecimal("500000.00"), new BigDecimal("30000.00"), ProfileDtos.EmploymentType.FULL_TIME, Instant.now()));
        when(goals.list(userId)).thenReturn(List.of(new GoalDtos.GoalResponse(UUID.randomUUID(), "Emergency fund",
                new BigDecimal("300000.00"), LocalDate.of(2027, 12, 31), GoalDtos.Priority.HIGH, Instant.now(), Instant.now())));
        when(investments.list(userId, InvestmentDtos.InvestmentType.SIP)).thenReturn(List.of(
                new InvestmentDtos.InvestmentResponse(UUID.randomUUID(), InvestmentDtos.InvestmentType.SIP,
                        "UTI Nifty 50 Index Fund", new BigDecimal("12000.00"), InvestmentDtos.Frequency.MONTHLY,
                        null, null, LocalDate.of(2025, 1, 1), Instant.now(), Instant.now())));
        when(investments.list(userId, InvestmentDtos.InvestmentType.FIXED_DEPOSIT)).thenReturn(List.of());
        when(model.complete(anyList(), anyString(), anyString(), any()))
                .thenReturn(new AssistantDtos.ModelAnswer("Structured plan.", List.of(), List.of(), null, List.of()));

        var service = new AssistantService(model, new AssistantConversationStore(), financial, profiles, goals,
                investments, research, true, "test-model", "test-key");
        var response = service.ask(userId, "Build a complete mutual fund investment plan for me", null);

        ArgumentCaptor<String> ctxCaptor = ArgumentCaptor.forClass(String.class);
        verify(model).complete(anyList(), anyString(), ctxCaptor.capture(), any());
        String ctx = ctxCaptor.getValue();
        assertTrue(ctx.contains("80000.00"));
        assertTrue(ctx.contains("UTI Nifty 50 Index Fund"));
        assertTrue(ctx.contains("step-up 10%/yr"));
        assertTrue(response.run().toolsUsed().contains("getUserProfileAndGoals"));
        assertTrue(response.run().toolsUsed().contains("getTrackedInvestments"));
        assertTrue(response.run().toolsUsed().contains("calculateSipProjectionTable"));
    }

    @Test
    void generalNewUserModeNeverAccessesSignedInUsersPersonalData() {
        AssistantModel model = mock(AssistantModel.class);
        FinancialService financial = new FinancialService(null) {
            @Override
            public FinancialDtos.FinancialSummary summary(UUID userId, int emergencyTargetMonths) {
                throw new AssertionError("Should never read signed-in user's financial summary in general mode");
            }
        };
        ProfileService profiles = mock(ProfileService.class);
        GoalService goals = mock(GoalService.class);
        InvestmentService investments = mock(InvestmentService.class);
        FundResearchService research = mock(FundResearchService.class);
        when(model.complete(anyList(), anyString(), anyString(), any()))
                .thenAnswer(invocation -> {
                    AssistantTools tools = invocation.getArgument(3);
                    assertEquals(1, tools.toolBeans().length);
                    return new AssistantDtos.ModelAnswer("General new-investor guide.", List.of(), List.of(), null, List.of());
                });

        var service = new AssistantService(model, new AssistantConversationStore(), financial, profiles, goals,
                investments, research, true, "test-model", "test-key");
        var response = service.ask(UUID.randomUUID(),
                "Give me a general mutual fund plan for a completely new investor. Do not use my profile.", null);

        verify(profiles, never()).get(any());
        verify(goals, never()).list(any());
        verify(investments, never()).list(any(), any());
        ArgumentCaptor<String> ctxCaptor = ArgumentCaptor.forClass(String.class);
        verify(model).complete(anyList(), anyString(), ctxCaptor.capture(), any());
        assertTrue(ctxCaptor.getValue().contains("GENERAL NEW INVESTOR MODE"));
        assertTrue(ctxCaptor.getValue().contains("5000.00/month"));
        assertTrue(ctxCaptor.getValue().contains("30000.00/month"));
        assertFalse(response.run().toolsUsed().contains("getUserProfileAndGoals"));
    }

    @Test
    void followUpReusesOnlyTheBoundedCurrentConversationHistory() {
        AssistantModel model = mock(AssistantModel.class);
        when(model.complete(anyList(), anyString(), anyString(), any()))
                .thenReturn(new AssistantDtos.ModelAnswer("Your monthly surplus is ₹20,000.", List.of(), List.of(), null, List.of()))
                .thenReturn(new AssistantDtos.ModelAnswer("That gives you context for the next goal.", List.of(), List.of(), null, List.of()));
        var service = new AssistantService(model, new AssistantConversationStore(), mock(FinancialService.class),
                mock(FundResearchService.class), true, "test-model", "test-key");
        var userId = UUID.randomUUID();
        var first = service.ask(userId, "What is my monthly surplus?", null);
        var second = service.ask(userId, "How does that affect my goal?", first.conversationId());

        assertEquals(first.conversationId(), second.conversationId());
        var history = ArgumentCaptor.forClass(List.class);
        verify(model, times(2)).complete(history.capture(), anyString(), anyString(), any());
        assertEquals(0, history.getAllValues().getFirst().size());
        assertEquals(1, history.getAllValues().get(1).size());
        assertEquals("What is my monthly surplus?", ((AssistantDtos.ChatTurn) history.getAllValues().get(1).getFirst()).user());
    }

    @Test
    void disabledAssistantFailsClosedWithoutModelCall() {
        AssistantModel model = mock(AssistantModel.class);
        var service = new AssistantService(model, new AssistantConversationStore(), mock(FinancialService.class),
                mock(FundResearchService.class), false, "test-model", "test-key");
        var failure = assertThrows(ResponseStatusException.class, () -> service.ask(UUID.randomUUID(), "Hello", null));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, failure.getStatusCode());
        verify(model, never()).complete(anyList(), anyString(), anyString(), any());
    }

    @Test
    void modelFailureIsReturnedAsGenericUpstreamFailure() {
        AssistantModel model = mock(AssistantModel.class);
        when(model.complete(anyList(), anyString(), anyString(), any()))
                .thenThrow(new IllegalStateException("private prompt or provider details"));
        var service = new AssistantService(model, new AssistantConversationStore(), mock(FinancialService.class),
                mock(FundResearchService.class), true, "test-model", "test-key");
        var failure = assertThrows(ResponseStatusException.class, () -> service.ask(UUID.randomUUID(), "Hello", null));
        assertEquals(HttpStatus.BAD_GATEWAY, failure.getStatusCode());
        assertFalse(failure.getReason().contains("private prompt"));
    }

    @Test
    void rejectsInvalidStructuredAnswerAndUsesOnlySourcesRecordedByTools() {
        AssistantModel model = mock(AssistantModel.class);
        FinancialService financial = mock(FinancialService.class);
        var summary = new FinancialDtos.FinancialSummary(null, null, null, null, 6, null, null, null,
                "BUILDING_RESERVES", "Expenses proxy for essential expenses.");
        when(financial.summary(any(), eq(6))).thenReturn(summary);
        when(model.complete(anyList(), anyString(), anyString(), any()))
                .thenAnswer(invocation -> {
                    AssistantTools tools = invocation.getArgument(3);
                    tools.getFinancialSummary(6);
                    return new AssistantDtos.ModelAnswer("Your profile shows the summary is available.", List.of(),
                            List.of("A made-up source"), null, List.of());
                });
        var service = new AssistantService(model, new AssistantConversationStore(), financial,
                mock(FundResearchService.class), true, "test-model", "test-key");
        var response = service.ask(UUID.randomUUID(), "Explain my finances", null);
        assertEquals(List.of("FinPilot profile and deterministic financial summary"), response.sources());
        assertEquals(List.of("getFinancialSummary"), response.run().toolsUsed());
        assertEquals("Expenses proxy for essential expenses.", response.assumptions().getFirst());

        doReturn(new AssistantDtos.ModelAnswer(" ", List.of(), List.of(), null, List.of()))
                .when(model).complete(anyList(), anyString(), anyString(), any());
        var invalid = assertThrows(ResponseStatusException.class, () -> service.ask(UUID.randomUUID(), "bad structure", null));
        assertEquals(HttpStatus.BAD_GATEWAY, invalid.getStatusCode());
    }

    @Test
    void explicitSchemeCodeSkipsUnrelatedCategoryPrefetch() {
        AssistantModel model = mock(AssistantModel.class);
        FundResearchService research = mock(FundResearchService.class);
        when(model.complete(anyList(), anyString(), anyString(), any()))
                .thenReturn(new AssistantDtos.ModelAnswer("Fund 99999999 was not found.", List.of(), List.of(), null, List.of()));
        var service = new AssistantService(model, new AssistantConversationStore(), mock(FinancialService.class),
                research, true, "test-model", "test-key");
        service.ask(UUID.randomUUID(), "Tell me the current NAV and return for fund 99999999.", null);
        verify(research, never()).findEstablishedExample(anyString(), anyString());
        verify(research, never()).list(anyString(), anyString(), anyString(), anyString(), anyInt(), anyInt());
    }

    @Test
    void copilotReturnsConciseScreenAwareAnswerAndFailsClosedWhenDisabled() {
        AssistantModel model = mock(AssistantModel.class);
        when(model.completeCopilot(anyList(), anyString(), anyString(), any()))
                .thenReturn(new AssistantDtos.CopilotModelAnswer("Quarterly compounding earns interest every 3 months.", List.of()));
        var service = new AssistantService(model, new AssistantConversationStore(), mock(FinancialService.class),
                mock(FundResearchService.class), true, "test-model", "test-key");
        var resp = service.copilot(UUID.randomUUID(), new AssistantDtos.CopilotRequest(
                "Explain quarterly compounding here", null, "fd", "Principal Rs 1,00,000, rate 6.25%, tenure 12m"));
        assertTrue(resp.answer().contains("Quarterly compounding"));
        verify(model).completeCopilot(anyList(), eq("Explain quarterly compounding here"), contains("ACTIVE SCREEN: fd"), any());
        verify(model).completeCopilot(anyList(), anyString(), contains("Principal Rs 1,00,000"), any());

        var disabled = new AssistantService(model, new AssistantConversationStore(), mock(FinancialService.class),
                mock(FundResearchService.class), false, "test-model", "test-key");
        var err = assertThrows(ResponseStatusException.class, () -> disabled.copilot(UUID.randomUUID(),
                new AssistantDtos.CopilotRequest("Hi", null, "overview", null)));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, err.getStatusCode());
    }
}
