-- Add a dedicated prompt template for type-first document classification
-- This template is used by DocumentTypeClassificationNode

INSERT INTO legalcase.prompt_templates (
    id, name, title, description,
    content, category, status, version,
    parent_template_id, default_model, model_config,
    parameter_definitions, output_schema, metadata,
    execution_count, success_count, avg_execution_time, avg_token_usage, avg_cost, success_rate,
    created_at, updated_at, created_by, updated_by, is_active
) VALUES (
    'f51a2d3e-3a7b-4b27-9f65-0b5d8f4f6e11',
    'Document Type Classifier',
    'Document Type Classifier',
    'Classify uploaded documents into system DocumentType values with confidence. JSON-only output.',
    $$# Role
You are an immigration document classifier.

CRITICAL: Respond ONLY with valid JSON. No explanations.

## Target Label Set (DocumentType)
{{#if target_label_list}}
{{#each target_label_list}}
- {{this}}
{{/each}}
{{/if}}

## Inputs
- attachments: preprocessed images/PDF pages
- filename_hint: optional filename string

## Instructions
1) Determine the single best document_type from the label set above.
2) If multiple types are present or unclear, return OTHER.
3) Provide confidence (0.0–1.0) and a short classification_reasoning.

## Output (JSON only)
{
  "document_classification": {
    "document_type": "PASSPORT | NATIONAL_IDENTIFICATION_CARD | ... | OTHER",
    "confidence": 0.93,
    "classification_reasoning": "why this type"
  },
  "processing_status": {"success": true, "error_message": null}
}
$$,
    'CLASSIFICATION',
    'ACTIVE',
    1,
    null,
    'AUTO_SELECT',
    '{"temperature":0.1,"top_p":0.9,"max_tokens":1200}',
    '{"attachments":{"name":"attachments","displayName":"Attachments","type":"JSON","required":true},"filename_hint":{"name":"filename_hint","displayName":"Filename Hint","type":"STRING","required":false},"target_label_list":{"name":"target_label_list","displayName":"Target Label List","type":"JSON","required":true}}',
    null,
    '{"output_type":"classification","structured_output":true}',
    0, 0, 0, 0, 0, 1,
    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'system', 'system', true
);
