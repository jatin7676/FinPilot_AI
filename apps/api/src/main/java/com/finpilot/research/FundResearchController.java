package com.finpilot.research;

import com.finpilot.research.FundDtos.FundDetail;
import com.finpilot.research.FundDtos.FundPage;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/research/funds")
public class FundResearchController {
    private final FundResearchService service;
    public FundResearchController(FundResearchService service) { this.service = service; }

    @GetMapping
    public FundPage list(@RequestParam(required = false) @Size(max = 120) String q,
            @RequestParam(required = false) @Size(max = 40) String category,
            @RequestParam(required = false) @Pattern(regexp = "(?i)Direct|Regular") String plan,
            @RequestParam(required = false) @Pattern(regexp = "(?i)Growth|IDCW") String option,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10000) int page,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
        return service.list(q, category, plan, option, page, size);
    }

    @GetMapping("/{schemeCode}")
    public FundDetail detail(@PathVariable @Pattern(regexp = "(?:[0-9]{4,8}|[A-Za-z0-9]{12})") String schemeCode) {
        return service.detail(schemeCode);
    }
}
