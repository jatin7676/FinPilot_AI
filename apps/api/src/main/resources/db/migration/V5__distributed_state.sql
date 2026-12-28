-- Optional shared tables for multi-replica deployments (enabled via ASSISTANT_STORE=jdbc / RESEARCH_CACHE_STORE=jdbc).
CREATE TABLE finpilot.assistant_conversations (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES finpilot.app_users(id) ON DELETE CASCADE,
    turns_json TEXT NOT NULL,
    last_access_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX assistant_conversations_expires_idx ON finpilot.assistant_conversations (expires_at);
CREATE INDEX assistant_conversations_user_idx ON finpilot.assistant_conversations (user_id);

CREATE TABLE finpilot.research_cache (
    cache_key VARCHAR(200) PRIMARY KEY,
    payload_json TEXT NOT NULL,
    stored_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX research_cache_expires_idx ON finpilot.research_cache (expires_at);
