CREATE TABLE finpilot.catalogue_products (
    id UUID PRIMARY KEY,
    slug VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    product_type VARCHAR(30) NOT NULL CHECK (product_type IN ('FIXED_DEPOSIT', 'SAVINGS_ACCOUNT', 'MUTUAL_FUND')),
    provider VARCHAR(120) NOT NULL,
    category VARCHAR(80) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    minimum_investment NUMERIC(14,2) NOT NULL CHECK (minimum_investment >= 0),
    fund_house VARCHAR(160),
    scheme_type VARCHAR(60),
    plan VARCHAR(20),
    investment_option VARCHAR(20),
    source_name VARCHAR(160),
    source_url VARCHAR(500),
    published_date DATE,
    observed_at TIMESTAMPTZ,
    ingested_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    synthetic BOOLEAN NOT NULL DEFAULT FALSE,
    CHECK (
        (product_type = 'MUTUAL_FUND' AND fund_house IS NOT NULL AND scheme_type IS NOT NULL AND plan IS NOT NULL AND investment_option IS NOT NULL)
        OR (product_type <> 'MUTUAL_FUND' AND fund_house IS NULL AND scheme_type IS NULL AND plan IS NULL AND investment_option IS NULL)
    )
);
CREATE INDEX catalogue_products_type_name_idx ON finpilot.catalogue_products (product_type, name);
CREATE INDEX catalogue_products_provider_idx ON finpilot.catalogue_products (provider);
