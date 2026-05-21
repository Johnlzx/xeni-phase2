-- AI Provider Keys Table for Multi-Key Load Balancing
-- Stores encrypted API keys with usage metrics for round-robin distribution

CREATE TABLE ai_provider_keys (
    id              VARCHAR(36) PRIMARY KEY,
    provider        VARCHAR(20) NOT NULL,       -- OPENAI, AZURE_OPENAI, OPENROUTER
    label           VARCHAR(100) NOT NULL,      -- Human-readable identifier
    api_key_enc     TEXT NOT NULL,              -- AES-256 encrypted API key
    base_url        VARCHAR(500),               -- Custom base URL (OpenAI, OpenRouter)
    endpoint        VARCHAR(500),               -- Azure endpoint URL
    deployment_name VARCHAR(100),               -- Azure deployment name

    enabled         BOOLEAN DEFAULT true,
    priority        INT DEFAULT 0,              -- Higher priority = preferred

    -- Usage metrics
    total_requests  BIGINT DEFAULT 0,
    total_tokens    BIGINT DEFAULT 0,
    total_errors    BIGINT DEFAULT 0,
    last_used_at    TIMESTAMP,
    last_error_at   TIMESTAMP,

    -- Audit fields
    created_at      TIMESTAMP DEFAULT NOW(),
    updated_at      TIMESTAMP DEFAULT NOW(),
    created_by      VARCHAR(255),
    updated_by      VARCHAR(255),

    CONSTRAINT uq_provider_label UNIQUE (provider, label)
);

-- Index for efficient provider lookup
CREATE INDEX idx_ai_provider_keys_provider_enabled ON ai_provider_keys(provider, enabled);

COMMENT ON TABLE ai_provider_keys IS 'Stores encrypted API keys for AI providers with load balancing support';
COMMENT ON COLUMN ai_provider_keys.api_key_enc IS 'AES-256 encrypted API key';
COMMENT ON COLUMN ai_provider_keys.priority IS 'Higher priority keys are preferred in round-robin selection';
