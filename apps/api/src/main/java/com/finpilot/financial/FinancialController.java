package com.finpilot.financial;

import java.util.UUID;

import com.finpilot.financial.FinancialDtos.FixedDepositRequest;
import com.finpilot.financial.FinancialDtos.FixedDepositScenario;
import com.finpilot.financial.FinancialDtos.FinancialSummary;
import com.finpilot.financial.FinancialDtos.GoalProjection;
import com.finpilot.financial.FinancialDtos.GoalProjectionRequest;
import com.finpilot.financial.FinancialDtos.SipRequest;
import com.finpilot.financial.FinancialDtos.SipScenario;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/financial")
public class FinancialController {
    private final FinancialService service;
    public FinancialController(FinancialService service) { this.service = service; }

    @GetMapping("/summary")
    public FinancialSummary summary(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "6") @Min(1) @Max(24) int emergencyTargetMonths) {
        return service.summary(userId(jwt), emergencyTargetMonths);
    }

    @PostMapping("/goal-projection")
    public GoalProjection goalProjection(@Valid @RequestBody GoalProjectionRequest request) { return service.goalProjection(request); }

    @PostMapping("/fd-scenario")
    public FixedDepositScenario fixedDeposit(@Valid @RequestBody FixedDepositRequest request) { return service.fixedDeposit(request); }

    @PostMapping("/sip-scenario")
    public SipScenario sip(@Valid @RequestBody SipRequest request) { return service.sip(request); }

    private UUID userId(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
