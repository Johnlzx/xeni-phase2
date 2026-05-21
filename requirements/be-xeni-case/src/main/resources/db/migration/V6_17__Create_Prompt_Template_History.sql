CREATE TABLE prompt_templates_history (
    id VARCHAR(36) PRIMARY KEY,
    template_id VARCHAR(36) NOT NULL,
    template_name VARCHAR(100) NOT NULL,
    version INTEGER NOT NULL,
    title VARCHAR(200),
    description VARCHAR(1000),
    content TEXT NOT NULL,
    category VARCHAR(50),
    default_model VARCHAR(50),
    model_config TEXT,
    parameter_definitions TEXT,
    output_schema TEXT,
    metadata TEXT,
    status VARCHAR(20),
    is_active BOOLEAN,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    updated_by VARCHAR(255)
);

CREATE INDEX idx_prompt_templates_history_template ON prompt_templates_history (template_id, created_at DESC);
