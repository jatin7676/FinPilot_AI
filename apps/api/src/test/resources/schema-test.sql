CREATE SCHEMA IF NOT EXISTS finpilot;
CREATE TABLE IF NOT EXISTS finpilot.app_users (
    id UUID PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS finpilot.user_profiles (
    user_id UUID PRIMARY KEY REFERENCES finpilot.app_users(id) ON DELETE CASCADE,
    monthly_income NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (monthly_income >= 0),
    monthly_expenses NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (monthly_expenses >= 0),
    savings_balance NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (savings_balance >= 0),
    liabilities_balance NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (liabilities_balance >= 0),
    monthly_obligations NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (monthly_obligations >= 0),
    employment_type VARCHAR(30),
    full_name VARCHAR(100),
    preferred_name VARCHAR(60),
    city VARCHAR(100),
    state VARCHAR(100),
    age_range VARCHAR(20) CHECK (age_range IS NULL OR age_range IN ('AGE_18_24', 'AGE_25_34', 'AGE_35_44', 'AGE_45_54', 'AGE_55_PLUS')),
    company_name VARCHAR(160),
    job_title VARCHAR(100),
    industry VARCHAR(100),
    dependents_count INTEGER CHECK (dependents_count IS NULL OR dependents_count BETWEEN 0 AND 20),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS finpilot.financial_goals (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES finpilot.app_users(id) ON DELETE CASCADE,
    title VARCHAR(100) NOT NULL,
    target_amount NUMERIC(14,2) NOT NULL CHECK (target_amount > 0),
    target_date DATE NOT NULL,
    priority VARCHAR(10) NOT NULL CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS financial_goals_user_idx ON finpilot.financial_goals (user_id, target_date);
CREATE TABLE IF NOT EXISTS finpilot.tracked_investments (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES finpilot.app_users(id) ON DELETE CASCADE,
    investment_type VARCHAR(20) NOT NULL CHECK (investment_type IN ('FIXED_DEPOSIT', 'SIP')),
    name VARCHAR(160) NOT NULL,
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    frequency VARCHAR(12) NOT NULL CHECK (frequency IN ('MONTHLY', 'YEARLY', 'ONE_TIME')),
    annual_rate_percent NUMERIC(5,2) CHECK (annual_rate_percent IS NULL OR annual_rate_percent BETWEEN 0 AND 100),
    tenure_months INTEGER CHECK (tenure_months IS NULL OR tenure_months BETWEEN 1 AND 600),
    start_date DATE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (
        (investment_type = 'FIXED_DEPOSIT' AND frequency = 'ONE_TIME' AND annual_rate_percent IS NOT NULL AND tenure_months IS NOT NULL)
        OR (investment_type = 'SIP' AND annual_rate_percent IS NULL AND tenure_months IS NULL)
    )
);
CREATE INDEX IF NOT EXISTS tracked_investments_user_type_idx ON finpilot.tracked_investments (user_id, investment_type, created_at DESC);
CREATE TABLE IF NOT EXISTS finpilot.catalogue_products (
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
    observed_at TIMESTAMP WITH TIME ZONE,
    ingested_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    synthetic BOOLEAN NOT NULL DEFAULT FALSE,
    CHECK (
        (product_type = 'MUTUAL_FUND' AND fund_house IS NOT NULL AND scheme_type IS NOT NULL AND plan IS NOT NULL AND investment_option IS NOT NULL)
        OR (product_type <> 'MUTUAL_FUND' AND fund_house IS NULL AND scheme_type IS NULL AND plan IS NULL AND investment_option IS NULL)
    )
);
CREATE INDEX IF NOT EXISTS catalogue_products_type_name_idx ON finpilot.catalogue_products (product_type, name);
CREATE INDEX IF NOT EXISTS catalogue_products_provider_idx ON finpilot.catalogue_products (provider);
CREATE TABLE IF NOT EXISTS finpilot.assistant_conversations (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES finpilot.app_users(id) ON DELETE CASCADE,
    turns_json TEXT NOT NULL,
    last_access_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS assistant_conversations_expires_idx ON finpilot.assistant_conversations (expires_at);
CREATE INDEX IF NOT EXISTS assistant_conversations_user_idx ON finpilot.assistant_conversations (user_id);
CREATE TABLE IF NOT EXISTS finpilot.research_cache (
    cache_key VARCHAR(200) PRIMARY KEY,
    payload_json TEXT NOT NULL,
    stored_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS research_cache_expires_idx ON finpilot.research_cache (expires_at);
