package com.finpilot.investments;

import java.util.List;
import java.util.UUID;

import com.finpilot.investments.InvestmentDtos.InvestmentRequest;
import com.finpilot.investments.InvestmentDtos.InvestmentResponse;
import com.finpilot.investments.InvestmentDtos.InvestmentType;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/investments")
public class InvestmentController {
    private final InvestmentService investmentService;
    public InvestmentController(InvestmentService investmentService) { this.investmentService = investmentService; }

    @GetMapping
    public List<InvestmentResponse> list(@AuthenticationPrincipal Jwt jwt, @RequestParam InvestmentType type) {
        return investmentService.list(userId(jwt), type);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InvestmentResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody InvestmentRequest request) {
        return investmentService.create(userId(jwt), request);
    }

    @PutMapping("/{id}")
    public InvestmentResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody InvestmentRequest request) {
        return investmentService.update(userId(jwt), id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        investmentService.delete(userId(jwt), id);
    }

    private UUID userId(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
}
