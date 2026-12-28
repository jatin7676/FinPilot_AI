CREATE TABLE finpilot.app_users (
    id UUID PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE finpilot.user_profiles (
    user_id UUID PRIMARY KEY REFERENCES finpilot.app_users(id) ON DELETE CASCADE,
    monthly_income NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (monthly_income >= 0),
    monthly_expenses NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (monthly_expenses >= 0),
    savings_balance NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (savings_balance >= 0),
    liabilities_balance NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (liabilities_balance >= 0),
    monthly_obligations NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (monthly_obligations >= 0),
    employment_type VARCHAR(30),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE finpilot.financial_goals (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES finpilot.app_users(id) ON DELETE CASCADE,
    title VARCHAR(100) NOT NULL,
    target_amount NUMERIC(14,2) NOT NULL CHECK (target_amount > 0),
    target_date DATE NOT NULL,
    priority VARCHAR(10) NOT NULL CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX financial_goals_user_idx ON finpilot.financial_goals (user_id, target_date);
