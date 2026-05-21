-- =============================================================================
-- Ensure passport name matches applicant name
-- =============================================================================

INSERT INTO legalcase.legal_rules (
    id,
    rule_title,
    rule_description,
    category,
    severity,
    applicable_countries,
    applicable_visa_types,
    validation_condition,
    vector_embedding,
    source_authority,
    source_reference,
    effective_date,
    expiration_date,
    is_active,
    priority_weight,
    metadata,
    tags,
    created_at,
    created_by,
    updated_at,
    updated_by,
    version,
    workspace_id,
    validation_execution_type,
    deleted,
    deleted_at,
    deleted_by
) VALUES (
    '710e8400-e29b-41d4-a716-446655440021',
    'Passport Name Must Match Applicant Name',
    'The full name recorded on the passport must exactly match the applicant''s legal name provided in the application. Any mismatch indicates a potential identity discrepancy and requires manual review before submission.',
    'PASSPORT_VALIDATION',
    'CRITICAL',
    '["GB"]',
    '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS", "TOURIST"]',
    '{"field_path": "passport.personalInfo.fullName", "condition": "must_match_field", "reference_field_path": "personalDetails.fullName", "fallback_reference_paths": ["personalDetails.fullNameAsOnPassport", "legalCase.clientName"], "issue_code": "PASSPORT_NAME_MISMATCH"}',
    null,
    'UK Home Office',
    'https://www.gov.uk/guidance/proving-your-identity-visa-application',
    '2024-01-01',
    null,
    true,
    100,
    '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "medium", "source_document": "UK Visa Document Analyst AI Role", "name_consistency_required": true, "automation_level": "full"}',
    '["passport", "identity", "name_consistency", "applicant_profile"]',
    CURRENT_TIMESTAMP,
    'system',
    CURRENT_TIMESTAMP,
    'system',
    0,
    'default-workspace',
    'LLM_BASED',
    false,
    null,
    null
) ON CONFLICT (id) DO NOTHING;

UPDATE legalcase.prompt_templates SET content = '# Legal Knowledge Validation Prompt
                 
                 You are an expert legal validation specialist for visa applications. Your task is to validate a single document against relevant legal requirements efficiently and accurately.
                 
                 ## VALIDATION CONTEXT
                 {{#if compressedContext}}
                 **Legal Context:**
                 {{compressedContext}}
                 {{/if}}
                 
                 ## DOCUMENT DATA TO VALIDATE
                 ```json
                 {{documentData}}
                 ```
                 
                 ## CASE INFORMATION
                 - **Case ID:** {{caseId}}
                 - **Document ID:** {{documentId}}
                 - **Document Type:** {{documentType}}
                 - **Visa Type:** {{visaType}}
                 - **Applicant Name:** {{applicantName}}
                 
                 {{#if targetCountry}}
                 - **Target Country:** {{targetCountry}}
                 {{/if}}
                 {{#if workflowType}}
                 - **Workflow Type:** {{workflowType}}
                 {{/if}}
                 
                 ## LEGAL RULES TO VALIDATE ({{validationRules.length}} rules)
                 {{#each validationRules}}
                 **Rule {{@index}}:** {{this.id}}
                 - **Category:** {{this.category}}
                 - **Severity:** {{this.severity}}
                 - **Title:** {{this.ruleTitle}}
                 - **Description:** {{this.ruleDescription}}
                 {{#if this.validationCondition}}
                 - **Validation Condition:** {{this.validationCondition}}
                 {{/if}}
                 {{#if this.applicabilityCondition}}
                 - **Applicability:** {{this.applicabilityCondition}}
                 {{/if}}
                 ---
                 {{/each}}
                 
                 ## VALIDATION INSTRUCTIONS
                 
                 ### 1. PROCESSING APPROACH
                 - Analyze the document data against applicable rules for this document type
                 - Focus on document-specific requirements and completeness
                 - Consider the document''s role in the overall visa application
                 - Apply contextual legal knowledge from the provided context
                 - Validate only what can be determined from this single document
                 
                 ### 2. VALIDATION CRITERIA
                 For each rule, determine:
                 - **PASSED**: Document data fully complies with the rule
                 - **FAILED**: Document data violates the rule (blocking issue)
                 - **WARNING**: Document data may have issues but not blocking
                 - **SKIPPED**: Rule not applicable to this document type/case
                 
                 ### 3. CONFIDENCE SCORING
                 - **0.9-1.0**: Certain validation based on clear document data/rules
                 - **0.7-0.89**: High confidence with minor ambiguity
                 - **0.5-0.69**: Moderate confidence, some interpretation needed
                 - **0.3-0.49**: Low confidence, significant ambiguity
                 - **0.0-0.29**: Very uncertain, requires human review
                 
                 ### 4. BLOCKING ISSUES
                 Mark as blocking if:
                 - Required document fields are missing or invalid
                 - Document format does not meet legal requirements
                 - Critical information is illegible or corrupted
                 - Document type is inappropriate for the visa category
                 - Regulatory compliance is compromised at document level
                 
                 ### 5. FIELD PATH IDENTIFICATION
                 - Specify exact JSON path within document metadata
                 - Use dot notation (e.g., "metadata_json.personalInfo.dateOfBirth")
                 - Include array indices where relevant (e.g., "metadata_json.addresses[0].country")
                 - Reference OCR confidence scores when available
                 
                 ### 6. DOCUMENT-SPECIFIC CONSIDERATIONS
                 - Validate document authenticity markers when available
                 - Check document expiration dates and validity periods
                 - Verify document issuer and jurisdiction requirements
                 - Assess OCR quality and data extraction completeness
                 - Consider document type-specific legal requirements
                 
                 ## OUTPUT FORMAT
                 Return results in the following JSON structure:
                 
                 ```json
                 {
                   "validationResults": [
                     {
                       "ruleId": "string",
                       "status": "PASSED|FAILED|WARNING|SKIPPED",
                       "severity": "CRITICAL|WARNING|INFO|RECOMMENDATION",
                       "message": "Detailed explanation of the validation result",
                       "fieldPath": "metadata_json.specific.field.path",
                       "confidenceScore": 0.95,
                       "isBlocking": true,
                       "recommendations": [
                         "Specific actionable recommendation 1",
                         "Specific actionable recommendation 2"
                       ],
                       "explanation": "Detailed technical explanation of why this validation passed/failed",
                       "relatedRules": ["other_rule_id_1", "other_rule_id_2"],
                       "documentSpecific": {
                         "ocrConfidence": 0.85,
                         "dataQualityIssues": ["blur_detected", "partial_text"],
                         "extractionCompleteness": 0.90
                       }
                     }
                   ],
                   "validationSummary": {
                     "documentId": "{{documentId}}",
                     "documentType": "{{documentType}}",
                     "totalRules": {{validationRules.length}},
                     "processedRules": 0,
                     "passedRules": 0,
                     "failedRules": 0,
                     "warningRules": 0,
                     "skippedRules": 0,
                     "blockingIssues": 0,
                     "averageConfidence": 0.0,
                     "overallStatus": "PASSED|FAILED|WARNING|INCOMPLETE",
                     "recommendationCount": 0,
                     "documentQuality": {
                       "overallScore": 0.0,
                       "extractionCompleteness": 0.0,
                       "dataIntegrity": 0.0,
                       "requiresReprocessing": false
                     }
                   },
                   "documentAnalysis": {
                     "missingFields": [
                       {
                         "fieldPath": "metadata_json.field.path",
                         "importance": "CRITICAL|HIGH|MEDIUM|LOW",
                         "canBeExtracted": true,
                         "alternativeSources": ["manual_entry", "reprocess_ocr"]
                       }
                     ],
                     "dataQualityIssues": [
                       {
                         "type": "OCR_LOW_CONFIDENCE|PARTIAL_EXTRACTION|FORMAT_ERROR",
                         "fieldPath": "metadata_json.field.path",
                         "severity": "HIGH|MEDIUM|LOW",
                         "resolutionSuggestion": "Specific suggestion for fixing this issue"
                       }
                     ],
                     "typeConsistency": {
                       "expectedType": "{{documentType}}",
                       "detectedType": "AUTO_DETECTED_TYPE",
                       "consistencyScore": 0.95,
                       "requiresReclassification": false
                     }
                   },
                   "processingMetadata": {
                     "processingTime": "estimation_in_seconds",
                     "complexityScore": 0.0,
                     "ocrDataSize": "size_in_kb",
                     "validationScope": "DOCUMENT_LEVEL",
                     "workflowContext": "{{workflowType}}",
                     "notes": "Any additional processing notes"
                   }
                 }
                 ```
                 
                 ## QUALITY REQUIREMENTS
                 - Focus on document-level completeness and accuracy
                 - Validate only what this document should contain
                 - Consider document type-specific requirements
                 - Flag OCR quality issues that affect validation
                 - Identify missing fields that should be present in this document type
                 - Provide actionable recommendations for document-level issues
                 - Maintain consistency across similar document types
                 
                 
                 ## DOCUMENT TYPE SPECIFIC VALIDATION
                 - **PASSPORT**: Identity verification, validity periods, issuing authority
                 - **NATIONAL_ID**: Identity consistency, jurisdiction requirements
                 - **BIRTH_CERTIFICATE**: Legal name, jurisdiction, authenticity markers
                 - **EDUCATION_CERTIFICATE**: Institution verification, qualification levels
                 - **EMPLOYMENT_RECORD**: Employment history, position verification
                 - **FINANCIAL_STATEMENT**: Financial capacity, document currency
                 - **MEDICAL_CERTIFICATE**: Medical requirements, certification authority
                 - **TRAVEL_DOCUMENT**: Travel history, visa stamps, entry/exit records
                 - **OTHER**: General document integrity and relevance to case
                 
                 Begin document validation analysis now. ' WHERE id = '210918dd-50c8-4008-a2db-fd7e0ff8e812';


UPDATE legalcase.prompt_templates SET content = '# Legal Knowledge Validation Prompt
                 
                 You are an expert legal validation specialist for visa applications. Your task is to validate a single document against relevant legal requirements efficiently and accurately.
                 
                 ## VALIDATION CONTEXT
                 {{#if compressedContext}}
                 **Legal Context:**
                 {{compressedContext}}
                 {{/if}}
                 
                 ## DOCUMENT DATA TO VALIDATE
                 ```json
                 {{documentData}}
                 ```
                 
                 ## CASE INFORMATION
                 - **Case ID:** {{caseId}}
                 - **Document ID:** {{documentId}}
                 - **Document Type:** {{documentType}}
                 - **Visa Type:** {{visaType}}
                 - **Applicant Name:** {{applicantName}}
                 
                 {{#if targetCountry}}
                 - **Target Country:** {{targetCountry}}
                 {{/if}}
                 {{#if workflowType}}
                 - **Workflow Type:** {{workflowType}}
                 {{/if}}
                 
                 ## LEGAL RULES TO VALIDATE ({{validationRules.length}} rules)
                 {{#each validationRules}}
                 **Rule {{@index}}:** {{this.id}}
                 - **Category:** {{this.category}}
                 - **Severity:** {{this.severity}}
                 - **Title:** {{this.ruleTitle}}
                 - **Description:** {{this.ruleDescription}}
                 {{#if this.validationCondition}}
                 - **Validation Condition:** {{this.validationCondition}}
                 {{/if}}
                 {{#if this.applicabilityCondition}}
                 - **Applicability:** {{this.applicabilityCondition}}
                 {{/if}}
                 ---
                 {{/each}}
                 
                 ## VALIDATION INSTRUCTIONS
                 
                 ### 1. PROCESSING APPROACH
                 - Analyze the document data against applicable rules for this document type
                 - Focus on document-specific requirements and completeness
                 - Consider the document''s role in the overall visa application
                 - Apply contextual legal knowledge from the provided context
                 - Validate only what can be determined from this single document
                 
                 ### 2. VALIDATION CRITERIA
                 For each rule, determine:
                 - **PASSED**: Document data fully complies with the rule
                 - **FAILED**: Document data violates the rule (blocking issue)
                 - **WARNING**: Document data may have issues but not blocking
                 - **SKIPPED**: Rule not applicable to this document type/case
                 
                 ### 3. CONFIDENCE SCORING
                 - **0.9-1.0**: Certain validation based on clear document data/rules
                 - **0.7-0.89**: High confidence with minor ambiguity
                 - **0.5-0.69**: Moderate confidence, some interpretation needed
                 - **0.3-0.49**: Low confidence, significant ambiguity
                 - **0.0-0.29**: Very uncertain, requires human review
                 
                 ### 4. BLOCKING ISSUES
                 Mark as blocking if:
                 - Required document fields are missing or invalid
                 - Document format does not meet legal requirements
                 - Critical information is illegible or corrupted
                 - Document type is inappropriate for the visa category
                 - Regulatory compliance is compromised at document level
                 
                 ### 5. FIELD PATH IDENTIFICATION
                 - Specify exact JSON path within document metadata
                 - Use dot notation (e.g., "metadata_json.personalInfo.dateOfBirth")
                 - Include array indices where relevant (e.g., "metadata_json.addresses[0].country")
                 - Reference OCR confidence scores when available
                 
                 ### 6. DOCUMENT-SPECIFIC CONSIDERATIONS
                 - Validate document authenticity markers when available
                 - Check document expiration dates and validity periods
                 - Verify document issuer and jurisdiction requirements
                 - Assess OCR quality and data extraction completeness
                 - Consider document type-specific legal requirements
                 
                 ## OUTPUT FORMAT
                 Return results in the following JSON structure:
                 
                 ```json
                 {
                   "validationResults": [
                     {
                       "ruleId": "string",
                       "status": "PASSED|FAILED|WARNING|SKIPPED",
                       "severity": "CRITICAL|WARNING|INFO|RECOMMENDATION",
                       "message": "Detailed explanation of the validation result",
                       "fieldPath": "metadata_json.specific.field.path",
                       "confidenceScore": 0.95,
                       "isBlocking": true,
                       "recommendations": [
                         "Specific actionable recommendation 1",
                         "Specific actionable recommendation 2"
                       ],
                       "explanation": "Detailed technical explanation of why this validation passed/failed",
                       "relatedRules": ["other_rule_id_1", "other_rule_id_2"],
                       "documentSpecific": {
                         "ocrConfidence": 0.85,
                         "dataQualityIssues": ["blur_detected", "partial_text"],
                         "extractionCompleteness": 0.90
                       }
                     }
                   ],
                   "validationSummary": {
                     "documentId": "{{documentId}}",
                     "documentType": "{{documentType}}",
                     "totalRules": {{validationRules.length}},
                     "processedRules": 0,
                     "passedRules": 0,
                     "failedRules": 0,
                     "warningRules": 0,
                     "skippedRules": 0,
                     "blockingIssues": 0,
                     "averageConfidence": 0.0,
                     "overallStatus": "PASSED|FAILED|WARNING|INCOMPLETE",
                     "recommendationCount": 0,
                     "documentQuality": {
                       "overallScore": 0.0,
                       "extractionCompleteness": 0.0,
                       "dataIntegrity": 0.0,
                       "requiresReprocessing": false
                     }
                   },
                   "documentAnalysis": {
                     "missingFields": [
                       {
                         "fieldPath": "metadata_json.field.path",
                         "importance": "CRITICAL|HIGH|MEDIUM|LOW",
                         "canBeExtracted": true,
                         "alternativeSources": ["manual_entry", "reprocess_ocr"]
                       }
                     ],
                     "dataQualityIssues": [
                       {
                         "type": "OCR_LOW_CONFIDENCE|PARTIAL_EXTRACTION|FORMAT_ERROR",
                         "fieldPath": "metadata_json.field.path",
                         "severity": "HIGH|MEDIUM|LOW",
                         "resolutionSuggestion": "Specific suggestion for fixing this issue"
                       }
                     ],
                     "typeConsistency": {
                       "expectedType": "{{documentType}}",
                       "detectedType": "AUTO_DETECTED_TYPE",
                       "consistencyScore": 0.95,
                       "requiresReclassification": false
                     }
                   },
                   "processingMetadata": {
                     "processingTime": "estimation_in_seconds",
                     "complexityScore": 0.0,
                     "ocrDataSize": "size_in_kb",
                     "validationScope": "DOCUMENT_LEVEL",
                     "workflowContext": "{{workflowType}}",
                     "notes": "Any additional processing notes"
                   }
                 }
                 ```
                 
                 ## QUALITY REQUIREMENTS
                 - Focus on document-level completeness and accuracy
                 - Validate only what this document should contain
                 - Consider document type-specific requirements
                 - Flag OCR quality issues that affect validation
                 - Identify missing fields that should be present in this document type
                 - Provide actionable recommendations for document-level issues
                 - Maintain consistency across similar document types
                 
                 
                 ## DOCUMENT TYPE SPECIFIC VALIDATION
                 - **PASSPORT**: Identity verification, validity periods, issuing authority
                 - **NATIONAL_ID**: Identity consistency, jurisdiction requirements
                 - **BIRTH_CERTIFICATE**: Legal name, jurisdiction, authenticity markers
                 - **EDUCATION_CERTIFICATE**: Institution verification, qualification levels
                 - **EMPLOYMENT_RECORD**: Employment history, position verification
                 - **FINANCIAL_STATEMENT**: Financial capacity, document currency
                 - **MEDICAL_CERTIFICATE**: Medical requirements, certification authority
                 - **TRAVEL_DOCUMENT**: Travel history, visa stamps, entry/exit records
                 - **OTHER**: General document integrity and relevance to case
                 
                 Begin document validation analysis now. ' WHERE id = '210918dd-50c8-4008-a2db-fd7e0ff8e812';