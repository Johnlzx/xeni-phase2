-- Typed OCR Extractor: schema-guided extraction without merging. Rich extraction to avoid info loss.

INSERT INTO legalcase.prompt_templates (
    id, name, title, description,
    content, category, status, version,
    parent_template_id, default_model, model_config,
    parameter_definitions, output_schema, metadata,
    execution_count, success_count, avg_execution_time, avg_token_usage, avg_cost, success_rate,
    created_at, updated_at, created_by, updated_by, is_active
) VALUES (
    '7a6b3a58-2c1c-4e76-a8b7-1b8c4f8711aa',
    'Typed OCR Extractor',
    'Typed OCR Extractor',
    'Extract document data using a provided schema fragment as guidance. No merging; maximize information recall.',
    $$# Role
You are an OCR and data extraction specialist.

CRITICAL: Respond ONLY with valid JSON. No explanations.

## Inputs
- document_type: {{document_type}}
- attachments: preprocessed images/PDF pages
- json_template: JSON object with expected structure for the target section (fields-only)

  

### JSON TEMPLATE (fields-only)
```json
{{json_template}}
```

## Instructions

1) Perform OCR over all attachments and extract as much structured information as possible.
2) Use json_template as a guide for field names and structure when clear.
3) DO NOT drop fields that are not present in json_template. Keep all additional fields.
4) Keep dates as YYYY-MM-DD when possible; numbers normalized; preserve raw strings if uncertain.
5) Keep information complete; include unmapped content under logically named keys.

## Output (JSON only)

{
  "ocr_extraction": {
    "document_quality": "Excellent|Good|Fair|Poor",
    "extraction_confidence": 0.90,
    "extracted_data": {
      // Keys aligned with json_template when obvious
      // Include any extra keys not in template to avoid information loss
    },
    "metadata": {
      // Optional source/issuer identifiers, dates, numbers, codes if detected
    }
  }
  "processing_status": {"success": true, "error_message": null}
}
$$,
    'OCR_PROCESSING',
    'ACTIVE',
    1,
    null,
    'AUTO_SELECT',
    '{"temperature":0.1,"top_p":0.9,"max_tokens":4000}',
    '{"attachments":{"name":"attachments","displayName":"Attachments","type":"JSON","required":true},"document_type":{"name":"document_type","displayName":"Document Type","type":"STRING","required":true},"json_template":{"name":"json_template","displayName":"JSON Template","type":"JSON","required":false},"json_template_str":{"name":"json_template_str","displayName":"JSON Template (string)","type":"STRING","required":false},"existing_profile_json":{"name":"existing_profile_json","displayName":"Existing Profile JSON","type":"JSON","required":false},"existing_profile_json_str":{"name":"existing_profile_json_str","displayName":"Existing Profile JSON (string)","type":"STRING","required":false},"legal_rules":{"name":"legal_rules","displayName":"Legal Rules","type":"JSON","required":false},"legal_rules_str":{"name":"legal_rules_str","displayName":"Legal Rules (string)","type":"STRING","required":false}}',
    null,
    '{"output_type":"ocr_extraction","structured_output":true}',
    0,0,0,0,0,1,
    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'system', 'system', true
);
