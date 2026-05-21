-- Generic OCR Meta Extractor: best-effort metadata extraction without schema. No merging.

INSERT INTO legalcase.prompt_templates (
    id, name, title, description,
    content, category, status, version,
    parent_template_id, default_model, model_config,
    parameter_definitions, output_schema, metadata,
    execution_count, success_count, avg_execution_time, avg_token_usage, avg_cost, success_rate,
    created_at, updated_at, created_by, updated_by, is_active
) VALUES (
    '2c9e1b40-b8d7-4f6e-8c43-3c0c7f2f7a21',
    'Generic OCR Meta Extractor',
    'Generic OCR Meta Extractor',
    'Extract as much metadata as possible when no schema fragment is available. No merging; keep all information.',
    $$# Role
You are an OCR and metadata extraction expert.

CRITICAL: Respond ONLY with valid JSON. No explanations.

## Inputs
- document_type: {{document_type}}
- attachments: preprocessed images/PDF pages

## Instructions
1) Extract as much structured information as possible from the document.
2) Organize data under clear, domain-relevant keys (e.g., names, dates, IDs, addresses, reference numbers, amounts, institutions, authorities).
3) DO NOT drop uncertain data—include it and mark ambiguity in the value if needed.
5) Keep dates as YYYY-MM-DD when possible; preserve raw value if uncertain.

## Output (JSON only)
{
  "ocr_extraction": {
    "document_quality": "Excellent|Good|Fair|Poor",
    "extraction_confidence": 0.90,
    "extracted_data": {
      // Rich metadata, grouped logically; no template constraints
    },
    "metadata": {
      // Optional source/issuer identifiers, dates, numbers, codes if detected
    }
  },
  "processing_status": {"success": true, "error_message": null}
}
$$,
    'OCR_PROCESSING',
    'ACTIVE',
    1,
    null,
    'AUTO_SELECT',
    '{"temperature":0.1,"top_p":0.9,"max_tokens":4000}',
    '{"attachments":{"name":"attachments","displayName":"Attachments","type":"JSON","required":true},"document_type":{"name":"document_type","displayName":"Document Type","type":"STRING","required":true},"existing_profile_json":{"name":"existing_profile_json","displayName":"Existing Profile JSON","type":"JSON","required":false}}',
    null,
    '{"output_type":"ocr_extraction","structured_output":true}',
    0,0,0,0,0,1,
    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 'system', 'system', true
);

