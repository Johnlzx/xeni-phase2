-- Add missing is_active column to prompt_templates table
ALTER TABLE prompt_templates
    ADD COLUMN is_active BOOLEAN DEFAULT TRUE;

-- Create prompt_template_parameters table for ElementCollection mapping
CREATE TABLE prompt_template_parameters
(
    template_id         VARCHAR(36)  NOT NULL,
    param_name          VARCHAR(100) NOT NULL,
    param_display_name  VARCHAR(200),
    param_description   VARCHAR(500),
    param_type          VARCHAR(20)  NOT NULL,
    param_required      BOOLEAN DEFAULT FALSE,
    param_default_value VARCHAR(255),
    param_validation    VARCHAR(1000),

    PRIMARY KEY (template_id, param_name),
    CONSTRAINT fk_template_parameters FOREIGN KEY (template_id) REFERENCES prompt_templates (id) ON DELETE CASCADE
);

-- Create index for performance
CREATE INDEX idx_prompt_template_parameters_template ON prompt_template_parameters (template_id);
CREATE INDEX idx_prompt_template_parameters_type ON prompt_template_parameters (param_type);
CREATE INDEX idx_prompt_template_parameters_required ON prompt_template_parameters (param_required);

-- Update existing templates to have is_active = true
UPDATE prompt_templates
SET is_active = TRUE
WHERE is_active IS NULL; 