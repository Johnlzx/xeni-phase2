-- prompt_executions is treated as a temporary/audit table.
-- Recreate the table to keep schema clean and aligned with token-only tracking.
-- Also removes the prompt_templates_history table (multi-version mechanism removed).

DROP TABLE IF EXISTS legalcase.prompt_executions;

CREATE TABLE legalcase.prompt_executions (
    id                    varchar(36)                                         not null
        primary key,
    template_id           varchar(36)                                         not null
        constraint fk_template_execution
            references legalcase.prompt_templates,
    template_name         varchar(100)                                        not null,
    status                varchar(20)    default 'PENDING'::character varying not null,
    ai_model              varchar(20),
    ai_provider           varchar(50),
    input_parameters      text,
    rendered_prompt       text,
    raw_response          text,
    error_message         text,
    started_at            timestamp(6),
    completed_at          timestamp(6),
    duration_ms           bigint
        constraint chk_duration_positive
            check (duration_ms >= 0),
    prompt_tokens         integer        default 0,
    completion_tokens     integer        default 0,
    metadata              text,
    execution_source      varchar(20)    default 'API'::character varying,
    from_cache            boolean        default false,
    original_execution_id varchar(36),
    reference_id          varchar(255)
);

-- NOTE: execution_context is removed; use reference_id if you need to tag business IDs (e.g., caseId).

-- Indexes (ordered for common query patterns)
CREATE INDEX idx_prompt_executions_template_id ON legalcase.prompt_executions (template_id);
CREATE INDEX idx_prompt_executions_template_name ON legalcase.prompt_executions (template_name);
CREATE INDEX idx_prompt_executions_status ON legalcase.prompt_executions (status);
CREATE INDEX idx_prompt_executions_execution_source ON legalcase.prompt_executions (execution_source);
CREATE INDEX idx_prompt_executions_ai_model ON legalcase.prompt_executions (ai_model);
CREATE INDEX idx_prompt_executions_ai_provider ON legalcase.prompt_executions (ai_provider);
CREATE INDEX idx_prompt_executions_started_at ON legalcase.prompt_executions (started_at desc);
CREATE INDEX idx_prompt_executions_duration ON legalcase.prompt_executions (duration_ms desc);
CREATE INDEX idx_prompt_executions_from_cache ON legalcase.prompt_executions (from_cache);
CREATE INDEX idx_prompt_executions_original_execution_id ON legalcase.prompt_executions (original_execution_id);
CREATE INDEX idx_prompt_executions_reference_id ON legalcase.prompt_executions (reference_id);
CREATE INDEX idx_prompt_executions_template_status ON legalcase.prompt_executions (template_name, status);

-- Drop the prompt_templates_history table (multi-version mechanism removed)
DROP TABLE IF EXISTS legalcase.prompt_templates_history;
