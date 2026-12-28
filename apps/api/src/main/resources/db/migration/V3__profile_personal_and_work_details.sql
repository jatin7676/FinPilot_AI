ALTER TABLE finpilot.user_profiles
    ADD COLUMN full_name VARCHAR(100),
    ADD COLUMN preferred_name VARCHAR(60),
    ADD COLUMN city VARCHAR(100),
    ADD COLUMN state VARCHAR(100),
    ADD COLUMN age_range VARCHAR(20) CHECK (age_range IS NULL OR age_range IN ('AGE_18_24', 'AGE_25_34', 'AGE_35_44', 'AGE_45_54', 'AGE_55_PLUS')),
    ADD COLUMN company_name VARCHAR(160),
    ADD COLUMN job_title VARCHAR(100),
    ADD COLUMN industry VARCHAR(100),
    ADD COLUMN dependents_count INTEGER CHECK (dependents_count IS NULL OR dependents_count BETWEEN 0 AND 20);
