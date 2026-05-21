-- prompt_templates (+ history): drop avg_cost metric column.
ALTER TABLE prompt_templates DROP COLUMN IF EXISTS avg_cost;
ALTER TABLE prompt_templates_history DROP COLUMN IF EXISTS avg_cost;


