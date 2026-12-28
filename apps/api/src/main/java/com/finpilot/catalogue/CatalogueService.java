package com.finpilot.catalogue;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.finpilot.catalogue.CatalogueDtos.ComparisonRequest;
import com.finpilot.catalogue.CatalogueDtos.DataStatus;
import com.finpilot.catalogue.CatalogueDtos.ImportResult;
import com.finpilot.catalogue.CatalogueDtos.ProductComparison;
import com.finpilot.catalogue.CatalogueDtos.ProductImportRecord;
import com.finpilot.catalogue.CatalogueDtos.ProductPage;
import com.finpilot.catalogue.CatalogueDtos.ProductResponse;
import com.finpilot.catalogue.CatalogueDtos.ProductType;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CatalogueService {
    private static final List<String> COMPARED_FIELDS = List.of("name", "type", "provider", "category",
            "minimumInvestment", "fundHouse", "schemeType", "plan", "option", "sourceName", "publishedDate", "observedAt", "dataStatus");
    private final JdbcTemplate jdbc;
    private final CatalogueImportValidator validator;

    public CatalogueService(JdbcTemplate jdbc, CatalogueImportValidator validator) {
        this.jdbc = jdbc;
        this.validator = validator;
    }

    public ProductPage list(ProductType type, String query, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (type != null) { where.append(" AND product_type = ?"); args.add(type.name()); }
        if (query != null && !query.isBlank()) {
            where.append(" AND (LOWER(name) LIKE ? OR LOWER(provider) LIKE ? OR LOWER(category) LIKE ?)");
            String pattern = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            args.add(pattern); args.add(pattern); args.add(pattern);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM finpilot.catalogue_products" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(size);
        pageArgs.add(page * size);
        List<ProductResponse> items = jdbc.query(selectSql() + where + " ORDER BY name, slug LIMIT ? OFFSET ?",
                (rs, row) -> map(rs), pageArgs.toArray());
        return new ProductPage(items, page, size, total == null ? 0 : total);
    }

    public ProductResponse get(String slug) {
        ProductResponse product = jdbc.query(selectSql() + " WHERE slug = ?", rs -> rs.next() ? map(rs) : null, slug);
        if (product == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found.");
        return product;
    }

    public ProductComparison compare(ComparisonRequest request) {
        List<String> slugs = request.slugs().stream().map(value -> value.trim().toLowerCase(Locale.ROOT)).toList();
        if (slugs.stream().distinct().count() != slugs.size())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Comparison requires distinct product slugs.");
        List<ProductResponse> products = slugs.stream().map(this::get).toList();
        return new ProductComparison(products, COMPARED_FIELDS,
                "Comparison shows supported catalogue fields only. Missing values remain unavailable; no score, ranking, or recommendation is produced. Sample records are synthetic and do not describe current offers.");
    }

    @Transactional
    public ImportResult importRecords(List<ProductImportRecord> records) {
        List<ProductImportRecord> valid = validator.validate(records, Instant.now());
        int inserted = 0, updated = 0;
        for (ProductImportRecord record : valid) {
            Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM finpilot.catalogue_products WHERE slug = ?", Integer.class, record.slug());
            if (exists != null && exists > 0) { update(record); updated++; }
            else { insert(record); inserted++; }
        }
        return new ImportResult(inserted, updated);
    }

    private void insert(ProductImportRecord r) {
        jdbc.update("""
                INSERT INTO finpilot.catalogue_products (id, slug, name, product_type, provider, category, description,
                    minimum_investment, fund_house, scheme_type, plan, investment_option, source_name, source_url,
                    published_date, observed_at, synthetic, ingested_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)
                """, UUID.randomUUID(), r.slug(), r.name(), r.type().name(), r.provider(), r.category(), r.description(),
                r.minimumInvestment(), r.fundHouse(), r.schemeType(), r.plan(), r.option(), r.sourceName(), r.sourceUrl(),
                r.publishedDate(), r.observedAt() == null ? null : Timestamp.from(r.observedAt()), r.synthetic());
    }

    private void update(ProductImportRecord r) {
        jdbc.update("""
                UPDATE finpilot.catalogue_products SET name = ?, product_type = ?, provider = ?, category = ?, description = ?,
                    minimum_investment = ?, fund_house = ?, scheme_type = ?, plan = ?, investment_option = ?, source_name = ?,
                    source_url = ?, published_date = ?, observed_at = ?, synthetic = ?, ingested_at = CURRENT_TIMESTAMP
                WHERE slug = ?
                """, r.name(), r.type().name(), r.provider(), r.category(), r.description(), r.minimumInvestment(), r.fundHouse(),
                r.schemeType(), r.plan(), r.option(), r.sourceName(), r.sourceUrl(), r.publishedDate(),
                r.observedAt() == null ? null : Timestamp.from(r.observedAt()), r.synthetic(), r.slug());
    }

    private String selectSql() {
        return """
                SELECT id, slug, name, product_type, provider, category, description, minimum_investment,
                       fund_house, scheme_type, plan, investment_option, source_name, source_url,
                       published_date, observed_at, ingested_at, synthetic
                FROM finpilot.catalogue_products
                """;
    }

    private ProductResponse map(ResultSet rs) throws SQLException {
        Timestamp observed = rs.getTimestamp("observed_at");
        Timestamp ingested = rs.getTimestamp("ingested_at");
        boolean synthetic = rs.getBoolean("synthetic");
        Instant observedAt = observed == null ? null : observed.toInstant();
        return new ProductResponse(rs.getObject("id", UUID.class), rs.getString("slug"), rs.getString("name"),
                ProductType.valueOf(rs.getString("product_type")), rs.getString("provider"), rs.getString("category"),
                rs.getString("description"), rs.getBigDecimal("minimum_investment"), rs.getString("fund_house"),
                rs.getString("scheme_type"), rs.getString("plan"), rs.getString("investment_option"),
                rs.getString("source_name"), rs.getString("source_url"),
                rs.getDate("published_date") == null ? null : rs.getDate("published_date").toLocalDate(), observedAt,
                ingested == null ? null : ingested.toInstant(),
                CatalogueFreshnessPolicy.status(synthetic, observedAt, Instant.now()), synthetic);
    }
}
