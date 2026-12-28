package com.finpilot.catalogue;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.finpilot.catalogue.CatalogueDtos.ProductImportRecord;
import com.finpilot.catalogue.CatalogueDtos.ProductType;
import org.springframework.stereotype.Component;

@Component
public class CatalogueImportValidator {
    public List<ProductImportRecord> validate(List<ProductImportRecord> records, Instant now) {
        if (records == null || records.isEmpty()) throw new IllegalArgumentException("Import must contain at least one product.");
        Set<String> slugs = new HashSet<>();
        Set<String> schemeKeys = new HashSet<>();
        for (int index = 0; index < records.size(); index++) {
            ProductImportRecord record = records.get(index);
            String prefix = "Record " + (index + 1) + ": ";
            if (record == null) throw new IllegalArgumentException(prefix + "record is missing.");
            if (record.slug() == null || !record.slug().matches("[a-z0-9]+(?:-[a-z0-9]+)*"))
                throw new IllegalArgumentException(prefix + "slug must use lowercase letters, numbers, and hyphens.");
            length(prefix, "slug", record.slug(), 100);
            if (!slugs.add(record.slug().toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException(prefix + "duplicate slug '" + record.slug() + "'.");
            if (blank(record.name()) || blank(record.provider()) || blank(record.category()) || blank(record.description()))
                throw new IllegalArgumentException(prefix + "name, provider, category, and description are required.");
            length(prefix, "name", record.name(), 160);
            length(prefix, "provider", record.provider(), 120);
            length(prefix, "category", record.category(), 80);
            length(prefix, "description", record.description(), 1000);
            if (record.type() == null) throw new IllegalArgumentException(prefix + "product type is required.");
            if (record.minimumInvestment() == null || record.minimumInvestment().signum() < 0
                    || record.minimumInvestment().scale() > 2 || record.minimumInvestment().precision() > 14)
                throw new IllegalArgumentException(prefix + "minimum investment must be a non-negative amount with at most 12 integer and 2 fraction digits.");
            if (blank(record.sourceName())) throw new IllegalArgumentException(prefix + "source name is required.");
            length(prefix, "source name", record.sourceName(), 160);
            length(prefix, "source URL", record.sourceUrl(), 500);
            if (record.observedAt() == null) throw new IllegalArgumentException(prefix + "observation time is required.");
            if (record.observedAt().isAfter(now)) throw new IllegalArgumentException(prefix + "observation time cannot be in the future.");
            if (record.publishedDate() != null && record.publishedDate().isAfter(LocalDate.ofInstant(now, java.time.ZoneOffset.UTC)))
                throw new IllegalArgumentException(prefix + "publication date cannot be in the future.");
            if (record.sourceUrl() != null && !record.sourceUrl().isBlank()) {
                try {
                    URI uri = URI.create(record.sourceUrl());
                    if (!uri.isAbsolute() || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())))
                        throw new IllegalArgumentException();
                } catch (IllegalArgumentException exception) {
                    throw new IllegalArgumentException(prefix + "source URL must be an absolute HTTP or HTTPS URL.");
                }
            }
            boolean hasFundMetadata = !blank(record.fundHouse()) || !blank(record.schemeType())
                    || !blank(record.plan()) || !blank(record.option());
            if (record.type() == ProductType.MUTUAL_FUND) {
                if (blank(record.fundHouse()) || blank(record.schemeType()) || blank(record.plan()) || blank(record.option()))
                    throw new IllegalArgumentException(prefix + "mutual funds require fund house, scheme type, plan, and option.");
                length(prefix, "fund house", record.fundHouse(), 160);
                length(prefix, "scheme type", record.schemeType(), 60);
                length(prefix, "plan", record.plan(), 20);
                length(prefix, "option", record.option(), 20);
                String key = String.join("|", record.fundHouse().toLowerCase(Locale.ROOT), record.name().toLowerCase(Locale.ROOT),
                        record.plan().toLowerCase(Locale.ROOT), record.option().toLowerCase(Locale.ROOT));
                if (!schemeKeys.add(key)) throw new IllegalArgumentException(prefix + "duplicate mutual-fund scheme, plan, and option.");
            } else if (hasFundMetadata) {
                throw new IllegalArgumentException(prefix + "fund metadata can only be set for mutual funds.");
            }
        }
        return List.copyOf(records);
    }

    private boolean blank(String value) { return value == null || value.isBlank(); }
    private void length(String prefix, String field, String value, int maximum) {
        if (value != null && value.length() > maximum)
            throw new IllegalArgumentException(prefix + field + " must be at most " + maximum + " characters.");
    }
}
