package com.finpilot.catalogue;

import com.finpilot.catalogue.CatalogueDtos.ComparisonRequest;
import com.finpilot.catalogue.CatalogueDtos.ProductComparison;
import com.finpilot.catalogue.CatalogueDtos.ProductPage;
import com.finpilot.catalogue.CatalogueDtos.ProductResponse;
import com.finpilot.catalogue.CatalogueDtos.ProductType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/catalogue/products")
public class CatalogueController {
    private final CatalogueService service;
    public CatalogueController(CatalogueService service) { this.service = service; }

    @GetMapping
    public ProductPage list(@RequestParam(required = false) ProductType type,
            @RequestParam(required = false) @Size(max = 120) String q,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(type, q, page, size);
    }

    @GetMapping("/{slug}")
    public ProductResponse get(@PathVariable String slug) { return service.get(slug); }

    @PostMapping("/compare")
    public ProductComparison compare(@Valid @RequestBody ComparisonRequest request) { return service.compare(request); }
}
