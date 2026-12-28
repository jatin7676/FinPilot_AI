CREATE TABLE finpilot.tracked_investments (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES finpilot.app_users(id) ON DELETE CASCADE,
    investment_type VARCHAR(20) NOT NULL CHECK (investment_type IN ('FIXED_DEPOSIT', 'SIP')),
    name VARCHAR(160) NOT NULL,
    amount NUMERIC(14,2) NOT NULL CHECK (amount > 0),
    frequency VARCHAR(12) NOT NULL CHECK (frequency IN ('MONTHLY', 'YEARLY', 'ONE_TIME')),
    annual_rate_percent NUMERIC(5,2) CHECK (annual_rate_percent IS NULL OR annual_rate_percent BETWEEN 0 AND 100),
    tenure_months INTEGER CHECK (tenure_months IS NULL OR tenure_months BETWEEN 1 AND 600),
    start_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (
        (investment_type = 'FIXED_DEPOSIT' AND frequency = 'ONE_TIME' AND annual_rate_percent IS NOT NULL AND tenure_months IS NOT NULL)
        OR (investment_type = 'SIP' AND annual_rate_percent IS NULL AND tenure_months IS NULL)
    )
);
CREATE INDEX tracked_investments_user_type_idx ON finpilot.tracked_investments (user_id, investment_type, created_at DESC);
