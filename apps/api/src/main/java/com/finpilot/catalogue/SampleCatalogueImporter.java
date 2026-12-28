package com.finpilot.catalogue;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.finpilot.catalogue.CatalogueDtos.ProductImportRecord;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class SampleCatalogueImporter implements ApplicationRunner {
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final CatalogueService catalogueService;

    public SampleCatalogueImporter(CatalogueService catalogueService) {
        this.catalogueService = catalogueService;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        ClassPathResource resource = new ClassPathResource("catalogue/sample-products.json");
        try (InputStream stream = resource.getInputStream()) {
            List<ProductImportRecord> records = objectMapper.readValue(stream, new TypeReference<>() {});
            catalogueService.importRecords(records);
        }
    }
}
