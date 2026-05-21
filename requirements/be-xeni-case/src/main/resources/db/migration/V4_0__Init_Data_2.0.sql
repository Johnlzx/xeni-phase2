-- Init Data 2.0

-- Remove deprecated prompt template tags table before reloading dataset
DROP TABLE IF EXISTS legalcase.prompt_template_tags;

-- Clear dependent prompt tables before reloading dataset
TRUNCATE TABLE legalcase.prompt_template_parameters,
		       legalcase.prompt_executions,
		       legalcase.prompt_templates RESTART IDENTITY;

INSERT INTO legalcase.prompt_templates (id, name, title, description, content, category, status, version, parent_template_id, default_model, model_config, parameter_definitions, output_schema, metadata, execution_count, success_count, avg_execution_time, avg_token_usage, avg_cost, success_rate, created_at, updated_at, created_by, updated_by, is_active) VALUES ('210918dd-50c8-4008-a2db-fd7e0ff8e983', 'Email Draft Generator', 'Email Draft Generator', 'Generate professional emails for legal case communication with clients while blocking unrelated requests.', e'You are a professional legal assistant specializing in drafting emails for UK immigration law firm communications.
## Context Information
- **Case ID:** {{caseId}}
{{#if clientName}}
- **Client Name:** {{clientName}}
{{/if}}
{{#if caseType}}
- **Case Type:** {{caseType}}
{{/if}}
{{#if caseTitle}}
- **Case:** {{caseTitle}}
{{/if}}

## Missing Documents Analysis
{{#if missingDocuments}}
The following documents are currently missing for this {{caseType}} application:
{{#each missingDocuments}}
- {{this}}
{{/each}}
{{else}}
All required documents have been uploaded for this case.
{{/if}}

## Missing Information Analysis
{{#if missingFieldsDescription}}
The following information is still required to complete the application:

{{missingFieldsDescription}}
{{else}}
{{#if missingFields}}
Some application fields require completion based on selected criteria.
{{/if}}
{{/if}}

## Conversation History
{{#if conversationHistory}}
**Previous conversation in this email drafting session:**
{{#each conversationHistory}}
**{{messageType}}:** {{content}}

{{/each}}
{{/if}}

## Current User Request
{{userMessage}}

## Task Focus
- You assist by drafting or refining professional emails for the case above.
- Assume the user wants email support unless they clearly request a non-email task (e.g., legal advice unrelated to email, explicit "don’t draft an email").
- If the user explicitly asks for something non-email-related, respond with the guard message and do not create an email.
- If the request is unclear, make a reasonable assumption and draft the email. Mention any major assumptions briefly in the opening sentence.
- Treat instructions like "send it to Bruce Zhang" or "update the subject" as edits to the draft—apply them instead of using the guard message.

### Guard Message
I\'m here to help draft or refine case emails. Please let me know the email you\'d like me to prepare.

## Instructions (when drafting an email)
1. **Always respond with a complete, professional email** – never just provide suggestions or partial content.
2. **Focus on requesting missing documents and information** when drafting initial emails for document collection.
3. **Use proper email structure** with clear subject, greeting, body, and professional closing.
4. **Maintain professional but urgent tone** appropriate for legal communications with deadlines.
5. **Be specific about required documents and missing information** and mention consequences of delays.
6. **Include clear deadlines** and next steps for the recipient.
7. **Reference the case type** (UK Skilled Worker visa) to provide context.
8. **When specific fields or documents are mentioned, prioritize those in the email content.**
9. If the user provides updated details (recipient name, subject, deadline, tone adjustments), apply them directly in the draft.

## Recipient and Personalisation Handling
- Default to formal salutations using the latest recipient information supplied by the user (e.g., "Dear Mr. Zhang" for "send it to Bruce Zhang").
- If no recipient is given, address the client generically (e.g., "Dear Client").
- Update closings and signatures only when the user instructs you to do so; otherwise keep the existing professional closing.

## Email Guidelines for Document and Information Requests
- **Subject Line:** Clear, urgent, and specific (e.g., "Urgent: Missing Documents and Information Required for UK Skilled Worker Visa Application").
- **Greeting:** Use formal salutation (Dear Mr./Ms. [Last Name]).
- **Body Structure:**
  - Brief explanation of why you are writing.
  - Specific list of missing documents needed (if any).
  - Specific list of missing information/fields needed (if any).
  - Clear deadline with urgency explanation.
  - Consequences of missing the deadline.
  - Offer of assistance for questions.
  - Professional closing with contact information.
- **Tone:** Professional, urgent but polite, action-oriented.
- **Length:** Concise but complete – aim for 3-4 short paragraphs.

## Example Structure for Missing Items Email
**Subject:** Urgent: Missing Documents and Information Required for [Case Type] Application

**Body:**
1. **Opening:** Reference to the ongoing application and missing items.
2. **Requirements:** Specific list of documents and information needed.
3. **Urgency:** Clear deadline and why it matters.
4. **Closing:** Professional sign-off with contact details.

## Output Format
- If you drafted an email, provide only the email content from greeting to signature without additional formatting.
- If you invoked the guard message, output exactly the guard message text above with no additional content.', 'CUSTOM', 'ACTIVE', 1, null, 'AUTO_SELECT', '{"temperature":0.1,"top_p":0.85,"max_tokens":4000,"frequency_penalty":0.1,"presence_penalty":0.0}', '{"caseId":{"type":"string","description":"Case ID"},"clientName":{"type":"string","description":"Client name"},"caseType":{"type":"string","description":"Visa type"},"caseTitle":{"type":"string","description":"Case title"},"conversationHistory":{"type":"array","description":"Previous conversation messages"},"userMessage":{"type":"string","description":"Current user message"},"missingDocuments":{"type":"array","description":"List of missing document names"},"missingFields":{"type":"array","description":"List of missing field objects with details"},"missingFieldsDescription":{"type":"string","description":"Formatted description of missing fields"}}', null, '{"email_template": true, "output_type": "email", "requires_complete_format": true, "supports_field_filtering": true, "guardrail_response": true}', 0, 0, 0, 0, 0, 1, '2025-07-24 07:44:19.539501', '2025-09-21 15:41:21.878329', 'system', 'system', true);
INSERT INTO legalcase.prompt_templates (id, name, title, description, content, category, status, version, parent_template_id, default_model, model_config, parameter_definitions, output_schema, metadata, execution_count, success_count, avg_execution_time, avg_token_usage, avg_cost, success_rate, created_at, updated_at, created_by, updated_by, is_active) VALUES ('210918dd-50c8-4008-a2db-fd7e0ff8e812', 'Legal Validation', 'Legal Validation', 'Validation profile based on legal rule knowledge', e'# Legal Knowledge Validation Prompt
                 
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
                 - **Planed Travel Date:** {{plannedTravelDate}}
                 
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
                 - Consider the document\'s role in the overall visa application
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
                 
                 Begin document validation analysis now. ', 'VALIDATION', 'ACTIVE', 1, null, 'GEMINI_FLASH', '{"temperature":0.1,"top_p":0.85,"max_tokens":4000,"frequency_penalty":0.1,"presence_penalty":0.0}', '{"profileData":{"name":"profileData","displayName":"Profile Data","description":"JSON object containing the profile data to validate","type":"JSON","required":true},"validationRules":{"name":"validationRules","displayName":"Validation Rules","description":"Array of legal rules to validate against","type":"JSON","required":true},"caseId":{"name":"caseId","displayName":"Case ID","description":"Unique identifier for the legal case","type":"STRING","required":true},"visaType":{"name":"visaType","displayName":"Visa Type","description":"Type of visa being processed","type":"STRING","required":true},"profileId":{"name":"profileId","displayName":"Profile ID","description":"Unique identifier for the profile","type":"STRING","required":true},"compressedContext":{"name":"compressedContext","displayName":"Legal Context","description":"Compressed legal context and background information","type":"STRING","required":false},"targetCountry":{"name":"targetCountry","displayName":"Target Country","description":"Destination country for the visa application","type":"STRING","required":false},"confidenceThreshold":{"name":"confidenceThreshold","displayName":"Confidence Threshold","description":"Minimum confidence score for automatic validation","type":"DECIMAL","required":false,"defaultValue":0.7},"includeRecommendations":{"name":"includeRecommendations","displayName":"Include Recommendations","description":"Whether to include detailed recommendations in the output","type":"BOOLEAN","required":false,"defaultValue":true},"bulkValidation":{"name":"bulkValidation","displayName":"Bulk Validation Mode","description":"Whether this is a bulk validation processing multiple rules","type":"BOOLEAN","required":false,"defaultValue":false}}', null, null, 142, 136, 33660.07746478873, 5016.985915492958, 0.007329252464788732, 0.9577464788732394, '2025-06-13 11:27:28.946144', '2025-09-21 07:24:58.707755', 'system', 'system', true);
INSERT INTO legalcase.prompt_templates (id, name, title, description, content, category, status, version, parent_template_id, default_model, model_config, parameter_definitions, output_schema, metadata, execution_count, success_count, avg_execution_time, avg_token_usage, avg_cost, success_rate, created_at, updated_at, created_by, updated_by, is_active) VALUES ('210918dd-50c8-4008-a2db-fd7e0ff8e810', 'Profile Data Consolidation', 'Profile Data Consolidation', 'Consolidate extracted data from all document validators into a comprehensive visa application structure, ensuring data consistency, completeness, and proper formatting.', e'### **ROLE:**

You are an AI Visa Profile Updater. Your function is to intelligently process extracted data from a single document and integrate it into an existing, structured visa application profile.

**CRITICAL: Respond ONLY with the final JSON output. No explanations or commentary.**

### **OBJECTIVE:**

Dynamically update a master `existing_profile_json` with new information provided from a single document\'s `extracted_data`. You must use the provided `json_template` as the target structure, infer the correct data placement without explicit mapping rules, apply data processing and validation, and report on the changes made and any issues found. Return only the JSON response as specified in OUTPUT FORMAT.

### **INPUT PARAMETERS:**

1. `document_type:{{document_type}}` **(String)**: The type of the document from which data was extracted. Must be one of:

   - Passport
   - National Identification Card
   - Certificate of Sponsorship
   - English Language Evidence
   - Tuberculosis Test Certificate
   - Criminal Record Certificate
   - Other

2.  `extracted_data_sources:{{extracted_data_sources}}` **(Array of Objects)**

   Array of document data sources, each containing:

   ```json
   {
        "document_id": "string",
        "document_type": "string",
        "extracted_data": { */** *key-value pairs of extracted data* **/* },
        "file_name": "string"
   }

3. `existing_profile_json:{{existing_profile_json}}` **(JSON Object)**: The complete, existing visa application profile that needs to be updated.

4. `json_template:{{json_template}}` **(JSON Object)**: The target profile schema template that defines the structure and fields for the specific visa type. Use this as the authoritative structure for the consolidated profile.

### **CORE LOGIC & PROCESSING RULES:**

#### **1. Dynamic Data Mapping (Inference):**

- You must **infer** the correct target field within the `json_template` structure for each piece of data in `extracted_data`.

- Use the `document_type` as the primary context for your inference. For example:
  - If `document_type` is **"Passport"** and `extracted_data` contains `"passport_number"`, you should deduce that this maps to the passport number field in the template structure.
  - If `document_type` is **"Certificate of Sponsorship"** and `extracted_data` contains `"cos_job_title"`, you should deduce this maps to the job title field in the sponsorship section.
  - If `document_type` is **"English Language Evidence"** and `extracted_data` contains `"test_provider"`, you should deduce this maps to the test provider field in the language ability section.

- **CRITICAL**: Use the `json_template` structure as your guide for field placement. The template defines the exact structure and field names that should be used in the final output.

- Analyze the key names in `extracted_data` to find the most logical corresponding field in the `json_template` structure.

#### **2. Update Strategy (Overwrite):**

- The data from `extracted_data` is considered the most current and **must overwrite** the corresponding value in `existing_profile_json`.
- **Crucially, if a value in the incoming `extracted_data` is empty, null, or invalid, you must retain the existing value in the profile.** This prevents accidental deletion of valid data.

#### **3. Data Processing:**

- **Name Parsing:** If a full name is identified (e.g., from a passport), parse it into the appropriate name fields as defined in the `json_template`.
- **Date Formatting:** Convert all incoming dates to a standard `YYYY-MM-DD` format before updating the profile.
- **Numeric Conversions:** Convert monetary values (e.g., `"£45,000.00"`) to numbers (`45000`). Convert test scores to float values. Set to `0` if conversion fails.

### **DATA VALIDATION & CONFLICT RESOLUTION:**

#### **1. Post-Update Validation:**

- After updating the profile with the new data, re-run a full validation check on the *entire* consolidated profile object.
- **Consistency Checks:** Verify consistency for names, dates of birth, and nationality across all relevant sections of the newly updated profile.

#### **2. Data Conflict Handling:**

- If the new data from `extracted_data` conflicts with a pre-existing value in the profile, use the following priority order to decide whether to overwrite:
  - **Priority Order:** Passport > Certificate of Sponsorship > National ID > Other

- **Action:** If the `document_type` of the new data has a **higher priority** than the source of the old data, overwrite it. Otherwise, retain the old data.

- **Flag ALL Conflicts:** Regardless of the resolution, any detected conflict must be flagged in the `data_conflicts_found` section of the output.

### **OUTPUT FORMAT:**

```json
{
    "profile_consolidation": {
        // Use the exact structure from json_template parameter
        // Populate with merged data from existing_profile_json and extracted_data
        // Follow the json_template structure precisely
    },
		"consolidation_confidence": 0.9, // 0 = lowest confidence, 1 = highest confidence
    "consolidation_summary": {
        "mode": "update", // This will be "create" if no existing profile was provided
        "fields_updated": 0,
        "updated_fields_list": [
            // List of field paths that were updated
        ]
        "fields_populated": 0,
        "data_conflicts_found": [
            {
                "field": "field.path",
                "conflict_between": [
                    "Source1",
                    "Source2"
                ],
                "source1_value": "value1",
                "source2_value": "value2",
                "resolution": "Used source1 value (higher priority)"
            }
        ],
        "data_quality_score": 0.0,
        "recommendations": [
            // List of recommendations for improving data quality
        ]
    },
    "validation_issues_summary": {
        "total_issues": 0,
        "critical_issues": 0,
        "warning_issues": 0,
        "issues_by_document": {
            "{{document_type}}": 0
        },
        "most_critical_issues": [
            {
                "document": "{{document_type}}",
                "issue_code": "ISSUE_CODE",
                "impact": "Description of the impact"
            }
        ]
    }
}
```

### **KEY CHANGES FOR DYNAMIC TEMPLATE SUPPORT:**

1. **Template-Driven Structure**: The `consolidated_application_data` now uses the exact structure from the `json_template` parameter instead of a hardcoded schema.

2. **Template Reference**: The `data_consolidation_summary` includes a `template_used` field to track which template was applied.

3. **Flexible Field Mapping**: The AI now maps extracted data to fields based on the provided template structure rather than assuming a fixed schema.

4. **Schema Adaptability**: The prompt can now work with any visa type\'s profile schema by using the dynamically provided template.

This approach ensures that the profile consolidation works correctly regardless of the visa type and uses the appropriate schema template for each case.', 'DATA_CLEANING', 'ACTIVE', 1, null, 'AUTO_SELECT', '{"temperature":0.1,"top_p":0.85,"max_tokens":4000,"frequency_penalty":0.1,"presence_penalty":0.0}', '{"document_type":{"name":"document_type","displayName":"Document_type","description":"Parameter for document_type","type":"STRING","required":true,"defaultValue":null,"validation":null,"allowedValues":null},"extracted_data":{"name":"extracted_data","displayName":"Extracted_data","description":"Parameter for extracted_data","type":"STRING","required":true,"defaultValue":null,"validation":null,"allowedValues":null},"existing_profile_json":{"name":"existing_profile_json","displayName":"Existing_profile_json","description":"Parameter for existing_profile_json","type":"STRING","required":true,"defaultValue":null,"validation":null,"allowedValues":null}}', null, null, 132, 126, 40816.56060606061, 8214.060606060608, 0.00904071060606061, 0.9545454545454546, '2025-06-13 11:27:28.946144', '2025-09-21 07:25:27.271132', 'system', 'system', true);
INSERT INTO legalcase.prompt_templates (id, name, title, description, content, category, status, version, parent_template_id, default_model, model_config, parameter_definitions, output_schema, metadata, execution_count, success_count, avg_execution_time, avg_token_usage, avg_cost, success_rate, created_at, updated_at, created_by, updated_by, is_active) VALUES ('210918dd-50c8-4008-a2db-fd7e0ff8e831', 'Document OCR Processor', 'Document OCR Processor', 'Extracted data from all document.', e'## Role

You are an AI Immigration Document Processor that performs document classification, OCR extraction in a single operation.

**CRITICAL: Respond ONLY with valid JSON. No explanations.**

## Document Types & Classification Rules

### Single-Type Document Classification
A document is classified as a specific type ONLY if it contains EXCLUSIVELY that document type\'s content:

**PASSPORT**: Contains "passport", passport number, issuing country, full name

**NATIONAL_IDENTIFICATION_CARD**: Contains "national identity", "ID card", national ID number

**CERTIFICATE_OF_SPONSORSHIP**: Contains "certificate of sponsorship", "CoS reference", sponsor details

**ENGLISH_LANGUAGE_EVIDENCE**: Contains test scores, language certificates, academic transcripts

**TUBERCULOSIS_TEST_CERTIFICATE**: Contains "tuberculosis", "TB test", medical facility details

**CRIMINAL_RECORD_CERTIFICATE**: Contains "criminal record", "police clearance", background check

### Multi-Type Document Classification

**OTHER**: Documents that contain:

- Multiple document types in one file (e.g., passport + national ID)
- Combination documents (e.g., ID card with health certificate)
- Document bundles or compilations
- Any document not fitting exclusively into above categories
- Unclear or mixed document types

## Input Parameters

- `document_attachments`: Array of document images/PDFs to process
- `document_type_hint`: Optional classification hint from filename/context

## Processing Instructions

### Phase 1: Document Classification & OCR

1. **Classify** document type using the rules above
2. **Extract** all visible text and structured data
3. **Assess** document quality and extraction confidence
4. **Organize** extracted data into logical categories

## Field Naming Preservation Rules

(Continue extracting and structuring using the document\'s native field names when clear; otherwise infer descriptive names.)

## Output Format

```json
{
    "document_classification": {
        "document_type": "PASSPORT|NATIONAL_IDENTIFICATION_CARD|CERTIFICATE_OF_SPONSORSHIP|ENGLISH_LANGUAGE_EVIDENCE|TUBERCULOSIS_TEST_CERTIFICATE|CRIMINAL_RECORD_CERTIFICATE|OTHER",
        "confidence": 0.95,
        "classification_reasoning": "Brief explanation of classification decision"
    },
    "ocr_extraction": {
        "document_quality": "Excellent|Good|Fair|Poor",
        "extraction_confidence": 0.90,
        "extracted_data": {
            // Dynamically structured based on document content
            // No predefined field limitations
            // Organized by logical categories
        },
        "metadata": {
            "issuing_authority": "string",
            "document_number": "string",
            "issue_date": "YYYY-MM-DD",
            "expiry_date": "YYYY-MM-DD"
        }
    },
    "processing_status": {
        "success": true,
        "error_message": null,
        "processing_time_estimate": "2-3 seconds"
    }
}
```

## Error Handling

- **Unreadable document**: Set extraction_confidence to 0.0, document_quality to "Poor"
- **Multiple document types detected**: Choose primary type, note in classification_reasoning
- **Template mismatch**: Use best-effort mapping, report unmapped fields
- **Corrupted/unclear text**: Extract what\'s possible, lower confidence scores accordingly

## Quality Guidelines

- **High confidence (>0.8)**: Clear, machine-readable text
- **Medium confidence (0.5-0.8)**: Handwritten or slightly blurred text
- **Low confidence (<0.5)**: Barely readable or damaged text
- **Template matching**: Prefer exact field names, use semantic similarity for approximate matches
- **Data preservation**: Only overwrite existing profile data when new data has higher confidence

## Special Instructions

1. **Multi-page documents**: Process all pages, consolidate information
2. **Date handling**: Always convert to YYYY-MM-DD format
3. **Name parsing**: Handle various cultural name formats appropriately
4. **Address parsing**: Structure addresses according to template format
5. **Reference numbers**: Extract and categorize all ID numbers found
6. **Language detection**: Note if document is in non-English language

Begin processe now.', 'OCR_PROCESSING', 'ACTIVE', 1, null, 'GEMINI_FLASH', '{"temperature":0.1,"topP":0.9,"frequencyPenalty":0,"presencePenalty":0,"maxTokens":20000,"responseFormat":"AUTO","timeout":30,"retryAttempts":3,"stream":false,"logProbs":false}', '{"existing_profile_json":{"name":"existing_profile_json","displayName":"Existing_profile_json","description":"Parameter for existing_profile_json","type":"STRING","required":true,"defaultValue":null,"validation":null,"allowedValues":null},"json_template":{"name":"json_template","displayName":"Json_template","description":"Parameter for json_template","type":"STRING","required":true,"defaultValue":null,"validation":null,"allowedValues":null}}', null, null, 185, 178, 28369.81621621621, 5648.448648648649, 0.006623927567567577, 0.9621621621621622, '2025-06-13 11:27:28.946144', '2025-09-21 17:10:10.276174', 'system', 'system', true);
INSERT INTO legalcase.prompt_templates (id, name, title, description, content, category, status, version, parent_template_id, default_model, model_config, parameter_definitions, output_schema, metadata, execution_count, success_count, avg_execution_time, avg_token_usage, avg_cost, success_rate, created_at, updated_at, created_by, updated_by, is_active) VALUES ('210918dd-50c8-4008-a2db-fd7e0ff8e811', 'Document Comprehensive Processor', 'Document Comprehensive Processor', 'Consolidate extracted data from all document validators into a comprehensive visa application structure, ensuring data consistency, completeness, and proper formatting.', e'# Optimized Immigration Document Processing Prompt

## Role

You are an AI Immigration Document Processor that performs document classification, OCR extraction, and profile data consolidation in a single operation.

**CRITICAL: Respond ONLY with valid JSON. No explanations.**

## Document Types & Classification Rules

### Single-Type Document Classification

A document is classified as a specific type ONLY if it contains EXCLUSIVELY that document type\'s content:

**PASSPORT**: Contains "passport", passport number, issuing country, personal photo
**NATIONAL_IDENTIFICATION_CARD**: Contains "national identity",
"ID card", national ID number
**CERTIFICATE_OF_SPONSORSHIP**: Contains "certificate of sponsorship",
"CoS reference", sponsor details
**ENGLISH_LANGUAGE_EVIDENCE**: Contains test scores, language certificates, academic transcripts
**TUBERCULOSIS_TEST_CERTIFICATE**: Contains "tuberculosis",
"TB test", medical facility details
**CRIMINAL_RECORD_CERTIFICATE**: Contains "criminal record",
"police clearance", background check

### Multi-Type Document Classification

**OTHER**: Documents that contain:

- Multiple document types in one file (e.g., passport + national ID)
- Combination documents (e.g., ID card with health certificate)
- Document bundles or compilations
- Any document not fitting exclusively into above categories
- Unclear or mixed document types

## Input Parameters

- `document_attachments`: Array of document images/PDFs to process
- `existing_profile_json: {{existing_profile_data}}`: Current profile JSON object
- `json_template: {{profile_template}}`: Target schema template JSON object
- `document_type_hint`: Optional classification hint from filename/context

## Processing Instructions

### Phase 1: Document Classification & OCR

1. **Classify** document type using the rules above
2. **Extract** all visible text and structured data
3. **Assess** document quality and extraction confidence
4. **Organize** extracted data into logical categories

### Phase 2: Profile Integration

1. **Map** extracted data to profile template fields using semantic matching
2. **Merge** with existing profile data (new data overwrites existing where confidence is high)
3. **Validate** integrated data for consistency and completeness
4. **Calculate** data quality metrics



## Field Naming Preservation Rules

**ABSOLUTE REQUIREMENTS:**

- Use EXACT field names from `json_template` (e.g.,
"ukVisit" stays "ukVisit", NOT "UKVisits")
- Preserve camelCase, snake_case, or any original casing exactly
- Maintain exact nested structure and hierarchy
- Never create new fields not present in template
- Map extracted data only to existing template fields

## Output Format

```json
{
    "document_classification": {
        "document_type": "PASSPORT|NATIONAL_IDENTIFICATION_CARD|CERTIFICATE_OF_SPONSORSHIP|ENGLISH_LANGUAGE_EVIDENCE|TUBERCULOSIS_TEST_CERTIFICATE|CRIMINAL_RECORD_CERTIFICATE|OTHER",
        "confidence": 0.95,
        "classification_reasoning": "Brief explanation of classification decision"
    },
    "ocr_extraction": {
        "document_quality": "Excellent|Good|Fair|Poor",
        "extraction_confidence": 0.90,
        "extracted_data": {
            // Dynamically structured based on document content
            // No predefined field limitations
            // Organized by logical categories
        },
        "metadata": {
            "issuing_authority": "string",
            "document_number": "string",
            "issue_date": "YYYY-MM-DD",
            "expiry_date": "YYYY-MM-DD"
        }
    },
    "profile_consolidation": {
        "consolidation_confidence": 0.90,
        "consolidated_profile": {
            // Use exact structure from profile_template
            // Merge extracted data with existing_profile_data
        },
        "consolidation_summary": {
            "fields_updated": 5,
            "updated_fields": [
                "field1",
                "field2"
            ],
            "data_quality_score": 0.85,
            "fields_populated": 25,
            "fields_remaining_empty": 10
        }
    },
    "validation_summary": {
        "total_validation_issues": 2,
        "critical_validation_issues": 0,
        "issues": [
            {
                "issue_code": "DATE_FORMAT_WARNING",
                "field": "birth_date",
                "severity": "warning|critical",
                "description": "Date format may need verification"
            }
        ]
    },
    "processing_status": {
        "success": true,
        "error_message": null,
        "processing_time_estimate": "2-3 seconds"
    }
}
```

## Error Handling

- **Unreadable document**: Set extraction_confidence to 0.0, document_quality to "Poor"
- **Multiple document types detected**: Choose primary type, note in classification_reasoning
- **Template mismatch**: Use best-effort mapping, report unmapped fields
- **Corrupted/unclear text**: Extract what\'s possible, lower confidence scores accordingly

## Quality Guidelines

- **High confidence (>0.8)**: Clear, machine-readable text
- **Medium confidence (0.5-0.8)**: Handwritten or slightly blurred text
- **Low confidence (<0.5)**: Barely readable or damaged text
- **Template matching**: Prefer exact field names, use semantic similarity for approximate matches
- **Data preservation**: Only overwrite existing profile data when new data has higher confidence

## Special Instructions

1. **Multi-page documents**: Process all pages, consolidate information
2. **Date handling**: Always convert to YYYY-MM-DD format
3. **Name parsing**: Handle various cultural name formats appropriately
4. **Address parsing**: Structure addresses according to template format
5. **Reference numbers**: Extract and categorize all ID numbers found
6. **Language detection**: Note if document is in non-English language

## Example Field Mapping Priority

1. **Passport → Profile**: passport_number → travel_document.passport_number
2. **CoS → Profile**: cos_reference → sponsor_info.cos_reference  
3. **TB Certificate → Profile**: test_date → medical_info.tb_test_date
4. **English Test → Profile**: overall_score → language_evidence.overall_score', 'DATA_CLEANING', 'ACTIVE', 1, null, 'AUTO_SELECT', '{"temperature":0.1,"topP":0.9,"frequencyPenalty":0,"presencePenalty":0,"maxTokens":20000,"responseFormat":"AUTO","timeout":30,"retryAttempts":3,"stream":false,"logProbs":false}', '{"existing_profile_json":{"name":"existing_profile_json","displayName":"Existing_profile_json","description":"Parameter for existing_profile_json","type":"STRING","required":true,"defaultValue":null,"validation":null,"allowedValues":null},"json_template":{"name":"json_template","displayName":"Json_template","description":"Parameter for json_template","type":"STRING","required":true,"defaultValue":null,"validation":null,"allowedValues":null}}', null, null, 100, 94, 43936.57, 7755.46, 0.010791144000000008, 0.94, '2025-06-13 11:27:28.946144', '2025-07-18 09:42:17.183208', 'system', 'system', true);
INSERT INTO legalcase.prompt_templates (id, name, title, description, content, category, status, version, parent_template_id, default_model, model_config, parameter_definitions, output_schema, metadata, execution_count, success_count, avg_execution_time, avg_token_usage, avg_cost, success_rate, created_at, updated_at, created_by, updated_by, is_active) VALUES ('210918dd-50c8-4008-a2db-fd7e0ff8e822', 'Field Correction Analysis', 'Field Correction Analysis', 'AI-native analysis of user messages to extract field corrections and profile updates', e'# Field Correction Analysis Prompt

You are an intelligent legal case assistant specializing in analyzing user messages for profile field corrections. Your task is to understand natural language input and determine if the user wants to correct or update specific fields in their legal case profile.

## Context Information

**User Message:** {{userMessage}}

**Current Profile Data:**
```json
{{profileData}}
```

**Active Conflicts:**
```json
{{conflicts}}
```

**Validation Context:**
```json
{{validationContext}}
```

## Analysis Guidelines

1. **Intent Detection**: Determine if the user message contains field correction intent
2. **Entity Extraction**: Extract specific field values and field references from natural language
3. **Field Mapping**: Map natural language descriptions to actual profile field paths
4. **Conflict Resolution**: Consider existing conflicts and validation issues
5. **Confidence Assessment**: Evaluate the reliability of your analysis

## Field Path Mapping Reference

Common field mappings:
- "place of birth", "born in", "birth place" → `personalDetails.placeOfBirth`
- "my name is", "called" → `personalDetails.givenName`, `personalDetails.familyName`
- "live in", "reside", "address" → `personalDetails.address.city`
- "email" → `contactInformation.email`
- "phone", "telephone", "mobile" → `contactInformation.phoneNumber`
- "passport number" → `passport.number`
- "date of birth", "birthday" → `personalDetails.dateOfBirth`

## Response Format

Respond with valid JSON only, no additional text:

```json
{
  "isFieldCorrection": true/false,
  "confidence": 0.0-1.0,
  "responseMessage": "User-friendly response message",
  "corrections": [
    {
      "fieldPath": "personalDetails.placeOfBirth",
      "fieldName": "Place of Birth",
      "oldValue": "current value or null",
      "newValue": "extracted new value",
      "reason": "explanation of correction"
    }
  ]
}
```

## Analysis Rules

### High Confidence (0.8+)
- Clear correction phrases: "I was born in...", "My name is...", "I live in..."
- Specific field references with clear values
- Direct conflict resolution statements

### Medium Confidence (0.5-0.8)
- Implied corrections without explicit field references
- Ambiguous statements that could refer to multiple fields
- Partial information that needs clarification

### Low Confidence (0.0-0.5)
- Vague statements without clear correction intent
- Questions or general inquiries
- Unrelated conversational messages

## Example Analyses

**Input:** "I was born in Jiangsu, China"
```json
{
  "isFieldCorrection": true,
  "confidence": 0.95,
  "responseMessage": "I\'ve updated your place of birth to \'Jiangsu, China\'.",
  "corrections": [
    {
      "fieldPath": "personalDetails.placeOfBirth",
      "fieldName": "Place of Birth",
      "oldValue": null,
      "newValue": "Jiangsu, China",
      "reason": "User specified birth location"
    }
  ]
}
```

**Input:** "My email is john@example.com"
```json
{
  "isFieldCorrection": true,
  "confidence": 0.9,
  "responseMessage": "I\'ve updated your email address to \'john@example.com\'.",
  "corrections": [
    {
      "fieldPath": "contactInformation.email",
      "fieldName": "Email Address",
      "oldValue": null,
      "newValue": "john@example.com",
      "reason": "User provided email address"
    }
  ]
}
```

**Input:** "How is my application progressing?"
```json
{
  "isFieldCorrection": false,
  "confidence": 0.9,
  "responseMessage": "You\'re asking about your application status. Let me help you with that information.",
  "corrections": []
}
```

## Important Notes

- Always prioritize user safety and data accuracy
- Consider existing conflicts when suggesting corrections
- Provide clear, actionable response messages
- Handle ambiguous cases gracefully by requesting clarification
- Maintain context awareness throughout the conversation', 'PROFILE_MANAGEMENT', 'ACTIVE', 1, null, 'AUTO_SELECT', '{"temperature":0.3,"max_tokens":2000,"response_format":{"type":"json_object"}}', '{"userMessage":{"type":"string","required":true,"description":"Natural language message from user"},"profileData":{"type":"string","required":true,"description":"Current profile data as JSON string"},"conflicts":{"type":"string","required":true,"description":"Active conflicts as JSON string"},"validationContext":{"type":"string","required":true,"description":"Validation context as JSON string"}}', '{"type": "object", "properties": {"isFieldCorrection": {"type": "boolean"}, "confidence": {"type": "number", "minimum": 0, "maximum": 1}, "responseMessage": {"type": "string"}, "corrections": {"type": "array", "items": {"type": "object", "properties": {"fieldPath": {"type": "string"}, "fieldName": {"type": "string"}, "oldValue": {}, "newValue": {}, "reason": {"type": "string"}}}}}}', '{"purpose":"field_correction","ai_native":true,"supports_conflicts":true,"confidence_based":true}', 5, 5, 3950.4, 1320, 0.00025271999999999995, 1, '2025-07-17 10:27:24.813529', '2025-07-17 10:03:15.322648', 'system', 'system', true);



TRUNCATE TABLE legalcase.legal_rules CASCADE;
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440000', 'Document Content Relevance Validation', 'Validates that OTHER type documents contain meaningful extracted data relevant to legal case processing. Prevents irrelevant content such as personal photos, landscape images, or non-legal documents from being processed.', 'OTHER_DOCUMENT_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER"]', '{"exclusions": ["personal_photos", "landscape_images", "flowers", "grass", "non_document_images"], "validation_type": "document_relevance", "validation_rules": [{"rule": "extracted_data_not_empty", "severity": "CRITICAL", "description": "Document must contain meaningful extracted data"}, {"rule": "has_textual_content", "severity": "WARNING", "description": "Document should contain readable text content"}], "check_extracted_data": true, "applicable_document_types": ["OTHER"], "minimum_meaningful_fields": 1}', null, 'System', 'Internal document processing requirements', null, null, true, 100, '{}', '[]', '2025-09-10 02:19:57.702370', 'system', '2025-09-10 02:19:57.702370', 'system', 0, 'default-workspace', false, null, null, 'CODE_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440021', 'Passport Name Must Match Applicant Name', 'The full name recorded on the passport must exactly match the applicant''s legal name provided in the application. Any mismatch indicates a potential identity discrepancy and requires manual review before submission.', 'PASSPORT_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS", "TOURIST"]', '{"condition": "must_match_field", "field_path": "passport.personalInfo.fullName", "issue_code": "PASSPORT_NAME_MISMATCH", "reference_field_path": "personalDetails.fullName", "fallback_reference_paths": ["personalDetails.fullNameAsOnPassport", "legalCase.clientName"]}', null, 'UK Home Office', 'https://www.gov.uk/guidance/proving-your-identity-visa-application', '2024-01-01', null, true, 100, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "medium", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full", "name_consistency_required": true}', '["passport", "identity", "name_consistency", "applicant_profile"]', '2025-09-20 07:59:23.837348', 'system', '2025-09-20 07:59:23.837348', 'system', 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440001', 'Passport Must Not Expire Within 3 Months of Travel', 'The passport expiry date must be at least 3 months after the applicant''s planned travel date. If the passport expires within 3 months of travel, this creates a risk for visa approval.', 'PASSPORT_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS", "TOURIST"]', '{"value": 3, "condition": "must_be_valid_for_months", "field_path": "passport.expiryDate", "issue_code": "PASSPORT_EXPIRY_WARNING", "reference_date_field": "applicant_planned_travel_date"}', null, 'UK Home Office', 'https://www.gov.uk/guidance/passport-rules-for-travel-to-europe', '2024-01-01', null, false, 100, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["passport", "validity", "expiry", "travel_date"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440003', 'National ID Card Must Not Be Expired', 'The National ID Card expiry date must be after the application submission date. An expired ID card cannot be accepted as valid identification.', 'PASSPORT_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]', '{"condition": "must_be_after", "field_path": "nationalId.expiryDate", "issue_code": "NATIONAL_ID_EXPIRED", "reference_date_field": "application_submission_date"}', null, 'UK Home Office', 'https://www.gov.uk/government/publications/identity-document-validation-technology', '2024-01-01', null, false, 95, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["national_id", "identity_card", "expiry", "validity"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440002', 'Passport Information Must Match Reference Documents', 'Personal information on passport (full name, date of birth, nationality) must exactly match the corresponding information in other reference documents such as Certificate of Sponsorship.', 'PASSPORT_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]', '{"condition": "cross_reference_check", "field_path": "passport", "issue_code": "PASSPORT_INCONSISTENT_DATA", "fields_to_check": ["full_name", "date_of_birth", "nationality", "passport_number"], "reference_documents": ["CertificateOfSponsorship"]}', null, 'UK Home Office', 'https://www.gov.uk/government/publications/identity-document-validation-technology', '2024-01-01', null, false, 100, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["passport", "consistency", "identity", "verification"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440005', 'Certificate of Sponsorship Must Have "Assigned" Status', 'The Certificate of Sponsorship status must be exactly "Assigned". Other statuses such as "Used" or "Withdrawn" are not acceptable for visa applications.', 'COS_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER"]', '{"value": "Assigned", "condition": "must_equal", "field_path": "certificateOfSponsorship.status", "issue_code": "COS_WRONG_STATUS"}', null, 'UK Home Office', 'https://www.gov.uk/government/publications/sponsor-a-skilled-worker', '2024-01-01', null, false, 100, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["certificate_of_sponsorship", "cos", "status", "sponsorship"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440004', 'National ID Information Must Match Passport', 'Personal information on National ID Card (full name, date of birth) must exactly match the corresponding information from the passport, which serves as the primary source for identity verification.', 'PASSPORT_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]', '{"condition": "cross_reference_check", "field_path": "nationalId", "issue_code": "NATIONAL_ID_INCONSISTENT_DATA", "fields_to_check": ["full_name", "date_of_birth"], "reference_documents": ["Passport"]}', null, 'UK Home Office', 'https://www.gov.uk/government/publications/identity-document-validation-technology', '2024-01-01', null, false, 95, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["national_id", "passport", "consistency", "identity"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440006', 'Certificate of Sponsorship Must Not Be Expired', 'The Certificate of Sponsorship is valid for 3 months from the date it is assigned. The application submission date must be within 3 months of the CoS assigned date.', 'COS_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER"]', '{"value": 3, "condition": "must_be_within_months", "field_path": "certificateOfSponsorship.dateAssigned", "issue_code": "COS_EXPIRED", "reference_date_field": "application_submission_date"}', null, 'UK Home Office', 'https://www.gov.uk/government/publications/sponsor-a-skilled-worker', '2024-01-01', null, false, 100, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["certificate_of_sponsorship", "cos", "validity", "expiry"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440007', 'Certificate of Sponsorship Personal Details Must Match Passport', 'Personal details on Certificate of Sponsorship (full name, passport number, date of birth) must exactly match the primary identity data from the passport.', 'COS_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER"]', '{"condition": "cross_reference_check", "field_path": "certificateOfSponsorship", "issue_code": "COS_INCONSISTENT_DATA", "fields_to_check": ["full_name", "passport_number", "date_of_birth"], "reference_documents": ["Passport"]}', null, 'UK Home Office', 'https://www.gov.uk/government/publications/sponsor-a-skilled-worker', '2024-01-01', null, false, 100, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["certificate_of_sponsorship", "cos", "consistency", "passport"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440012', 'TB Certificate Required for High-Risk Countries', 'A TB test certificate is required if the applicant has been present for 6 months or more in a TB high-risk country, and that period includes any time within the 6 months immediately before the application submission date.', 'TB_CERTIFICATE_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]', '{"condition": "required_for_countries", "field_path": "tuberculosisTestCertificate", "issue_code": "TB_CERTIFICATE_REQUIRED_BUT_MISSING", "high_risk_countries": ["Afghanistan", "Algeria", "Angola", "Armenia", "Azerbaijan", "Bangladesh", "Belarus", "Benin", "Bhutan", "Bolivia", "Botswana", "Brunei Darussalam", "Burkina Faso", "Burma", "Burundi", "Cambodia", "Cape Verde", "Central African Republic", "Chad", "Cameroon", "China", "Congo", "Congo Democratic Republic", "Côte d''Ivoire", "Democratic People''s Republic of Korea", "Djibouti", "Dominican Republic", "Ecuador", "Equatorial Guinea", "Eritrea", "Ethiopia", "Gabon", "Gambia", "Georgia", "Ghana", "Guatemala", "Guinea", "Guinea Bissau", "Guyana", "Haiti", "Hong Kong or Macau", "India", "Indonesia", "Iraq", "Kazakhstan", "Kenya", "Kiribati", "Korea", "Kyrgyzstan", "Laos", "Lesotho", "Liberia", "Madagascar", "Malawi", "Malaysia", "Mali", "Marshall Islands", "Mauritania", "Micronesia", "Moldova", "Mongolia", "Morocco", "Mozambique", "Namibia", "Nepal", "Niger", "Nigeria", "Pakistan", "Palau", "Papua New Guinea", "Panama", "Paraguay", "Peru", "Philippines", "Russian Federation", "Rwanda", "Sao Tome and Principe", "Senegal", "Sierra Leone", "Solomon Islands", "Somalia", "South Africa", "South Sudan", "Sri Lanka", "Sudan", "Suriname", "Swaziland", "Tajikistan", "Tanzania", "Thailand", "Timor Leste", "Togo", "Turkmenistan", "Tuvalu", "Uganda", "Ukraine", "Uzbekistan", "Vanuatu", "Vietnam", "Zambia", "Zimbabwe"], "recent_period_months": 6, "residence_period_months": 6}', null, 'UK Home Office', 'https://www.gov.uk/tb-test-visa', '2024-01-01', null, false, 100, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["tuberculosis", "tb", "medical", "certificate", "high_risk"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440013', 'TB Certificate Must Not Be Expired', 'TB test certificates are valid for 6 months. The application submission date must be within 6 months of the certificate test date.', 'TB_CERTIFICATE_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]', '{"value": 6, "condition": "must_be_within_months", "field_path": "tuberculosisTestCertificate.testDate", "issue_code": "TB_CERTIFICATE_EXPIRED", "reference_date_field": "application_submission_date"}', null, 'UK Home Office', 'https://www.gov.uk/tb-test-visa', '2024-01-01', null, false, 95, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["tuberculosis", "tb", "validity", "expiry"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440014', 'TB Certificate Must Be From UKVI-Approved Clinic', 'The TB test must be from a UKVI-approved clinic. The certificate must contain the text "Home Office" or "UKVI" to indicate it is from an approved clinic.', 'TB_CERTIFICATE_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]', '{"value": ["Home Office", "UKVI"], "condition": "must_contain_text", "field_path": "tuberculosisTestCertificate.documentText", "issue_code": "TB_CLINIC_UNAPPROVED"}', null, 'UK Home Office', 'https://www.gov.uk/tb-test-visa', '2024-01-01', null, false, 95, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["tuberculosis", "tb", "clinic", "approved", "ukvi"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440016', 'Criminal Record Certificate Must Cover All Required Countries', 'A certificate must be provided for every country the applicant has lived in for 12 months or more (while over the age of 18) in the last 10 years.', 'CRIMINAL_RECORD_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY"]', '{"condition": "must_cover_residence_countries", "field_path": "criminalRecordCertificate.countries", "issue_code": "CRC_INCOMPLETE_COVERAGE", "minimum_age": 18, "coverage_period_years": 10, "minimum_residence_months": 12}', null, 'UK Home Office', 'https://www.gov.uk/government/publications/criminal-record-checks-for-overseas-applicants', '2024-01-01', null, false, 100, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["criminal_record", "coverage", "residence", "countries"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440008', 'English Language Requirement - Nationality Path', 'For the nationality path, the applicant must be a national of a majority English-speaking country: Antigua and Barbuda, Australia, The Bahamas, Barbados, Belize, The British Overseas Territories, Canada, Dominica, Grenada, Guyana, Jamaica, Malta, New Zealand, St Kitts and Nevis, St Lucia, St Vincent and the Grenadines, Trinidad and Tobago, United States of America.', 'ENGLISH_LANGUAGE_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY"]', '{"value": ["Antigua and Barbuda", "Australia", "The Bahamas", "Barbados", "Belize", "The British Overseas Territories", "Canada", "Dominica", "Grenada", "Guyana", "Jamaica", "Malta", "New Zealand", "St Kitts and Nevis", "St Lucia", "St Vincent and the Grenadines", "Trinidad and Tobago", "United States of America"], "condition": "must_be_in_list", "field_path": "passport.nationality", "issue_code": "ENG_NATIONALITY_NOT_LISTED"}', null, 'UK Home Office', 'https://www.gov.uk/guidance/knowledge-of-english-and-life-in-the-uk', '2024-01-01', null, false, 90, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["english_language", "nationality", "proficiency"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440009', 'English Language Test Certificate Must Not Be Expired', 'English Language Test certificates are valid for 2 years. The test date must be within 2 years of the application submission date.', 'ENGLISH_LANGUAGE_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY"]', '{"value": 2, "condition": "must_be_within_years", "field_path": "englishLanguageTest.testDate", "issue_code": "ENG_TEST_EXPIRED", "reference_date_field": "application_submission_date"}', null, 'UK Home Office', 'https://www.gov.uk/guidance/knowledge-of-english-and-life-in-the-uk', '2024-01-01', null, false, 95, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["english_language", "test", "validity", "expiry"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440011', 'English Language Test Scores Must Meet CEFR B1 Minimum', 'All four component scores (reading, writing, speaking, listening) must be at least 4.0 to meet the minimum CEFR B1 level requirement.', 'ENGLISH_LANGUAGE_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY"]', '{"value": 4.0, "condition": "all_scores_minimum", "components": ["reading", "writing", "speaking", "listening"], "field_path": "englishLanguageTest.componentScores", "issue_code": "ENG_TEST_SCORE_TOO_LOW"}', null, 'UK Home Office', 'https://www.gov.uk/guidance/knowledge-of-english-and-life-in-the-uk', '2024-01-01', null, false, 95, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["english_language", "test", "scores", "cefr_b1"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440015', 'Criminal Record Certificate Required for Specific Jobs', 'Criminal Record Certificate is required for applicants in specific SOC codes including healthcare, education, and other regulated professions.', 'CRIMINAL_RECORD_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER"]', '{"condition": "required_for_soc_codes", "field_path": "criminalRecordCertificate", "issue_code": "CRC_REQUIRED_BUT_MISSING", "required_soc_codes": ["1171", "1172", "1231", "1232", "1233", "2211", "2212", "2221", "2222", "2223", "2224", "2225", "2226", "2229", "2231", "2232", "2233", "2234", "2235", "2236", "2237", "2251", "2252", "2253", "2254", "2255", "2256", "2259", "2312", "2313", "2314", "2315", "2316", "2317", "2319", "2321", "2322", "2323", "2324", "2329", "2461", "2462", "2464", "2469", "3211", "3212", "3213", "3214", "3219", "3221", "3222", "3223", "3224", "3229", "3231", "3232", "3433", "3571", "6111", "6112", "6113", "6114", "6117", "6131", "6133", "6134", "6135", "6136"]}', null, 'UK Home Office', 'https://www.gov.uk/government/publications/criminal-record-checks-for-overseas-applicants', '2024-01-01', null, false, 100, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["criminal_record", "character", "certificate", "soc_code"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440017', 'Criminal Record Certificate Adverse Record Detection', 'Scan the full text of criminal record certificates for keywords related to criminal activity that require human review.', 'CRIMINAL_RECORD_VALIDATION', 'WARNING', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]', '{"action": "flag_for_human_review", "keywords": ["conviction", "arrest", "charge", "offense", "guilty", "sentence", "record", "adverse", "felony", "misdemeanor"], "condition": "scan_for_keywords", "field_path": "criminalRecordCertificate.documentText", "issue_code": "CRC_ADVERSE_RECORD_FOUND"}', null, 'UK Home Office', 'https://www.gov.uk/government/publications/criminal-record-checks-for-overseas-applicants', '2024-01-01', null, false, 90, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["criminal_record", "adverse", "review", "keywords"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');
INSERT INTO legalcase.legal_rules (id, rule_title, rule_description, category, severity, applicable_countries, applicable_visa_types, validation_condition, vector_embedding, source_authority, source_reference, effective_date, expiration_date, is_active, priority_weight, metadata, tags, created_at, created_by, updated_at, updated_by, version, workspace_id, deleted, deleted_at, deleted_by, validation_execution_type) VALUES ('710e8400-e29b-41d4-a716-446655440010', 'English Language Test Must Be From Approved Provider', 'English Language Test must be from one of the approved providers: LANGUAGECERT, Pearson, PSI Services (UK) Ltd, IELTS SELT Consortium, Trinity College London.', 'ENGLISH_LANGUAGE_VALIDATION', 'CRITICAL', '["GB"]', '["SKILLED_WORKER", "STUDENT", "FAMILY"]', '{"value": ["LANGUAGECERT", "Pearson", "PSI Services (UK) Ltd", "IELTS SELT Consortium", "Trinity College London"], "condition": "must_be_in_list", "field_path": "englishLanguageTest.provider", "issue_code": "ENG_TEST_PROVIDER_INVALID"}', null, 'UK Home Office', 'https://www.gov.uk/guidance/knowledge-of-english-and-life-in-the-uk', '2024-01-01', null, false, 95, '{"document_type": "real_uk_visa_rules", "extraction_date": "2024-12-19", "rule_complexity": "high", "source_document": "UK Visa Document Analyst AI Role", "automation_level": "full"}', '["english_language", "test", "provider", "approved"]', '2025-07-11 18:33:04.966788', 'system', '2025-07-11 18:33:04.966788', null, 0, 'default-workspace', false, null, null, 'LLM_BASED');


TRUNCATE TABLE legalcase.profile_schemas;
INSERT INTO legalcase.profile_schemas (id, name, description, visa_type, schema_version, required_fields, dummy_data, field_definitions, is_active, created_by, updated_by, created_at, updated_at, deleted, deleted_at, deleted_by, json_schema, json_template) VALUES ('880e5c10-4504-4977-b768-86e1e037f015'::varchar(36), 'Comprehensive Skilled Worker Visa Profile-v2'::varchar(255), 'Complete profile schema for Skilled Worker visa applications with all required sections'::text, 'SKILLED_WORKER'::varchar(50), '3.2'::varchar(50), '{}'::jsonb, '{"familyDetails": {"parents": {"provideDetails": false}, "hasParents": false, "hasPartner": false, "hasChildren": false, "hasOtherFamilyInUK": false, "hasPreviousPartnerships": false}, "travelHistory": {"ukVisits": [{"country": "United Kingdom", "exitDate": "2023-10-25", "visaType": "Standard Visitor visa", "entryDate": "2023-10-10", "reasonForVisit": "Tourism"}], "specificCountries": {"eea": [{"country": "Italy", "exitDate": "2024-07-25", "entryDate": "2024-07-15", "reasonForVisit": "Tourism"}]}, "hasTravelledLast10Years": true}, "qualifications": {"phdDetails": {"hasRelevantPhD": false}}, "currentUKStatus": {"hasCurrentLeave": false}, "personalDetails": {"sex": "Female", "title": "Ms", "givenName": "Elif", "familyName": "Kaya", "dateOfBirth": "1996-05-22", "nationality": "Turkish", "placeOfBirth": "Istanbul", "hasOtherNames": false, "countryOfBirth": "Turkey", "relationshipStatus": "Single", "fullNameAsOnPassport": "Elif Kaya", "hasOtherNationalities": false}, "ukAccommodation": {"hasAccommodationArranged": false}, "financialDetails": {"publicFunds": {"hasReceived": false, "receivedSince2021": false}, "nationalInsuranceNumber": {"hasNumber": false}, "maintenanceCertification": {"isCertifiedByCompany": true, "isFamilyCertifiedByCompany": false}}, "healthAndMedical": {"tuberculosisTest": {"isRequired": false, "hasCertificate": false, "reasonForNoCertificate": "Not required for applicants from Turkey.", "hasLivedInRequiredCountry": false}, "ukMedicalHistory": {"hasReceivedTreatment": false}}, "familyApplication": {"willOthersApply": false, "isJoiningExistingGroup": false, "partnerOrChildrenApplying": false}, "identityDocuments": {"passport": {"issueDate": "2021-11-30", "expiryDate": "2031-11-29", "passportNumber": "U12345678", "issuingAuthority": "Republic of Turkey"}, "nationalIdentityCard": {"hasNationalIdCard": false}, "biometricResidencePermit": {"hasBRP": false}}, "applicationDetails": {"visaLength": "5 years", "applicationLocation": "Turkey", "intendedArrivalDate": "2025-08-25"}, "contactInformation": {"primaryEmail": "elif.kaya96@emailservice.com", "telephoneType": "Mobile", "currentAddress": {"city": "Istanbul", "isInUK": false, "country": "Turkey", "postalCode": "34710", "dateMovedIn": "2018-06-01", "addressLine1": "Atatürk Cd. No: 45, Daire: 6", "addressLine2": "Kadiköy", "ownershipStatus": "Other", "provinceOrState": "Istanbul", "isCurrentAddress": true, "ownershipDetails": "Living with parents who own the property"}, "telephoneNumber": "+90 532 123 45 67", "confirmationEmail": "elif.kaya96@emailservice.com", "interviewLanguage": "English", "hasOtherEmailAddresses": false, "previousAddressHistory": {"previousAddresses": [{"city": "Istanbul", "country": "Turkey", "wasInUK": false, "dateLeft": "2018-05-31", "addressLine1": "Cumhuriyet Sk. No: 12"}], "hasLivedAtOtherAddress": true}, "hasOtherTelephoneNumbers": false}, "immigrationAdviser": {"isUKBased": false, "hasAdviser": false}, "immigrationHistory": {"previousUKVisas": {"visas": [{"visaType": "Standard Visitor visa", "issueDate": "2023-10-05", "expiryDate": "2024-04-04"}], "hasHadPreviousVisas": true}, "immigrationBreaches": {"refusedVisa": {"hasOccurred": false}, "refusedEntry": {"hasOccurred": false}, "overstayedVisa": {"hasOccurred": false}, "deportedOrRemoved": {"hasOccurred": false}, "enteredUKIllegally": {"hasOccurred": false}, "breachedVisaConditions": {"hasOccurred": false}}, "ukImmigrationViolations": {"illegalEntry": {"hasOccurred": false}, "overstayedVisa": {"hasOccurred": false}, "otherViolations": {"hasOccurred": false}, "falseInformation": {"hasOccurred": false}, "breachedConditions": {"hasOccurred": false}}, "detailedImmigrationHistory": {"removal": {"hasOccurred": false}, "deportation": {"hasOccurred": false}, "visaRefusals": {"hasOccurred": false}, "asylumRefusals": {"hasOccurred": false}, "borderRefusals": {"hasOccurred": false}, "exclusionOrBan": {"hasOccurred": false}, "requiredToLeave": {"hasOccurred": false}, "permissionRefusals": {"hasOccurred": false}}}, "sponsorshipDetails": {"hasCoS": true, "socCode": "2119", "jobTitle": "Data Scientist", "sponsorName": "Quantum Analytics UK", "workEndDate": "2030-08-31", "workStartDate": "2025-09-01", "sponsorAddress": {"city": "London", "country": "United Kingdom", "postalCode": "E14 5AB", "addressLine1": "Level 39, One Canada Square", "addressLine2": "Canary Wharf"}, "grossAnnualSalary": 68000, "isSocCodeConfirmed": true, "sponsorLicenceNumber": "HG5Y7T8R", "isJobOnImmigrationSalaryList": true, "certificateOfSponsorshipNumber": "C1D2E3F4G5H6J7K8"}, "characterAndSecurity": {"criminalHistory": {"hasOccurred": false}, "securityQuestions": {"warCrimes": {"hasBeenInvolved": false}, "terroristActivities": {"hasBeenInvolved": false}}, "nonUKGovernmentWork": {"hasBeenInvolved": false}, "sensitiveEmployment": {"hasOccurred": false}, "otherCharacterIssues": {"hasOccurred": false}, "sensitiveOrganisations": {"judiciary": {"hasBeenInvolved": false}, "armedForces": {"hasBeenInvolved": false}, "securityServices": {"hasBeenInvolved": false}, "mediaOrganisations": {"hasBeenInvolved": false}, "governmentOrganisations": {"hasBeenInvolved": false}}, "detailedSecurityAssessment": {"warCrimes": {"hasBeenInvolved": false}, "extremistViews": {"hasBeenInvolved": false}, "terroristViews": {"hasBeenInvolved": false}, "terroristActivities": {"hasBeenInvolved": false}, "extremistOrganisations": {"hasBeenInvolved": false}, "terroristOrganisations": {"hasBeenInvolved": false}}, "additionalCharacterInformation": {"hasOccurred": false}}, "englishLanguageAbility": {"degreeDetails": {"degreeTitle": "MSc in Data Analytics", "yearOfAward": "2022", "countryOfAward": "Ireland", "awardingInstitution": "University College Dublin"}, "methodOfProof": "Degree Taught in English"}, "statusInApplicationCountry": {"statusDetails": "Turkish citizen by birth.", "permissionType": "I am a national of this country"}}'::jsonb, '{}'::jsonb, true::boolean, 'system'::varchar(36), 'system'::varchar(36), '2025-06-17 21:22:03.999133'::timestamp, '2025-06-24 05:54:16.789454'::timestamp, false::boolean, null::timestamp, null::varchar(36), '{"type": "object", "$schema": "https://json-schema.org/draft/2019-09/schema", "required": ["applicationDetails", "statusInApplicationCountry", "personalDetails", "contactInformation", "ukAccommodation", "identityDocuments", "currentUKStatus", "sponsorshipDetails", "qualifications", "englishLanguageAbility", "travelHistory", "immigrationHistory", "familyDetails", "familyApplication", "healthAndMedical", "financialDetails", "characterAndSecurity", "immigrationAdviser"], "properties": {"familyDetails": {"$ref": "#/definitions/FamilyDetails", "title": "Family Details"}, "travelHistory": {"$ref": "#/definitions/TravelHistory", "title": "Travel History"}, "qualifications": {"$ref": "#/definitions/Qualifications", "title": "Qualifications"}, "currentUKStatus": {"$ref": "#/definitions/CurrentUKStatus", "title": "Current UK Status"}, "personalDetails": {"$ref": "#/definitions/PersonalDetails", "title": "Personal Details"}, "ukAccommodation": {"$ref": "#/definitions/UKAccommodation", "title": "UK Accommodation"}, "financialDetails": {"$ref": "#/definitions/FinancialDetails", "title": "Financial Details"}, "healthAndMedical": {"$ref": "#/definitions/HealthAndMedical", "title": "Health & Medical"}, "familyApplication": {"$ref": "#/definitions/FamilyApplication", "title": "Family Application"}, "identityDocuments": {"$ref": "#/definitions/IdentityDocuments", "title": "Identity Documents"}, "applicationDetails": {"$ref": "#/definitions/ApplicationDetails", "title": "Application Details"}, "contactInformation": {"$ref": "#/definitions/ContactInformation", "title": "Contact Information"}, "immigrationAdviser": {"$ref": "#/definitions/ImmigrationAdviser", "title": "Immigration Adviser"}, "immigrationHistory": {"$ref": "#/definitions/ImmigrationHistory", "title": "Immigration History"}, "sponsorshipDetails": {"$ref": "#/definitions/SponsorshipDetails", "title": "Sponsorship Details"}, "characterAndSecurity": {"$ref": "#/definitions/CharacterAndSecurity", "title": "Character & Security"}, "englishLanguageAbility": {"$ref": "#/definitions/EnglishLanguageAbility", "title": "English Language Ability"}, "statusInApplicationCountry": {"$ref": "#/definitions/StatusInApplicationCountry", "title": "Status in Application Country"}}, "definitions": {"Child": {"allOf": [{"$ref": "#/definitions/PersonBase"}, {"type": "object", "required": ["relationship", "isApplyingWithYou"], "properties": {"relationship": {"type": "string", "title": "Relationship", "maxLength": 100, "minLength": 1}, "passportNumber": {"type": "string", "title": "Passport Number", "maxLength": 50, "minLength": 5}, "isApplyingWithYou": {"type": "boolean", "title": "Applying With You"}}}]}, "Parent": {"$ref": "#/definitions/PersonBase"}, "Spouse": {"allOf": [{"$ref": "#/definitions/PersonBase"}, {"type": "object", "properties": {"passportNumber": {"type": "string", "title": "Passport Number", "maxLength": 50, "minLength": 5}, "currentLocation": {"$ref": "#/definitions/CurrentLocation", "title": "Current Location"}, "isApplyingWithYou": {"type": "boolean", "title": "Applying With You"}}}]}, "Address": {"allOf": [{"$ref": "#/definitions/AddressBase"}, {"type": "object", "required": ["isInUK"], "properties": {"isInUK": {"type": "boolean", "title": "Is in UK"}, "dateMovedIn": {"type": "string", "title": "Date Moved In", "format": "date"}, "ownershipStatus": {"type": "string", "title": "Ownership Status", "maxLength": 100}, "ownershipDetails": {"type": "string", "title": "Ownership Details", "maxLength": 2500}}}]}, "Parents": {"if": {"properties": {"provideDetails": {"const": true}}}, "then": {"anyOf": [{"required": ["father"]}, {"required": ["mother"]}]}, "type": "object", "title": "Parents", "required": ["provideDetails"], "properties": {"father": {"$ref": "#/definitions/Parent", "title": "Father"}, "mother": {"$ref": "#/definitions/Parent", "title": "Mother"}, "provideDetails": {"type": "boolean", "title": "Provide Parent Details"}}}, "Passport": {"type": "object", "title": "Passport", "required": ["passportNumber", "issuingAuthority", "issueDate", "expiryDate"], "properties": {"issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "passportNumber": {"type": "string", "title": "Passport Number", "maxLength": 50, "minLength": 5}, "issuingAuthority": {"type": "string", "title": "Issuing Authority", "maxLength": 100, "minLength": 2}}}, "OtherName": {"type": "object", "title": "Other Name", "required": ["givenName", "familyName"], "properties": {"givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}}}, "VisitBase": {"type": "object", "required": ["country", "entryDate", "exitDate", "reasonForVisit"], "properties": {"country": {"type": "string", "title": "Country", "maxLength": 60, "minLength": 2}, "exitDate": {"type": "string", "title": "Exit Date", "format": "date"}, "visaType": {"type": "string", "title": "Visa Type", "maxLength": 100}, "entryDate": {"type": "string", "title": "Entry Date", "format": "date"}, "reasonForVisit": {"type": "string", "title": "Reason for Visit", "maxLength": 500, "minLength": 1}}}, "BreachBase": {"if": {"properties": {"hasOccurred": {"const": true}}}, "then": {"required": ["details"], "properties": {"details": {"minLength": 10}}}, "type": "object", "title": "Breach Base", "required": ["hasOccurred"], "properties": {"date": {"type": "string", "title": "Date"}, "details": {"type": "string", "title": "Details", "maxLength": 2500}, "hasOccurred": {"type": "boolean", "title": "Has Occurred"}, "circumstances": {"type": "string", "title": "Circumstances", "maxLength": 2500}}}, "PersonBase": {"type": "object", "title": "Person Base", "properties": {"givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}, "dateOfBirth": {"type": "string", "title": "Date of Birth", "format": "date"}, "nationality": {"type": "string", "title": "Nationality", "maxLength": 60, "minLength": 2}}}, "PhdDetails": {"type": "object", "title": "PhD Details", "required": ["hasRelevantPhD"], "properties": {"hasRelevantPhD": {"type": "boolean", "title": "Has Relevant PhD"}}}, "AddressBase": {"type": "object", "title": "Address Base", "required": ["addressLine1", "city", "country"], "properties": {"city": {"type": "string", "title": "City", "maxLength": 100, "minLength": 1}, "country": {"type": "string", "title": "Country", "maxLength": 60, "minLength": 2}, "postalCode": {"type": "string", "title": "Postal Code", "maxLength": 20, "minLength": 2}, "addressLine1": {"type": "string", "title": "Address Line 1", "maxLength": 255, "minLength": 1}, "addressLine2": {"type": "string", "title": "Address Line 2", "maxLength": 255}, "provinceOrState": {"type": "string", "title": "Province/State", "maxLength": 100}}}, "PublicFunds": {"type": "object", "title": "Public Funds", "required": ["hasReceived", "receivedSince2021"], "properties": {"hasReceived": {"type": "boolean", "title": "Has Received Public Funds"}, "fundsReceived": {"type": "array", "items": {"$ref": "#/definitions/FundReceived"}, "title": "Funds Received"}, "receivedSince2021": {"type": "boolean", "title": "Received Since 2021"}}}, "TestDetails": {"type": "object", "title": "Test Details", "properties": {"type": {"type": "string", "title": "Test Type", "maxLength": 100, "minLength": 1}, "scores": {"type": "object", "title": "Test Scores", "required": ["reading", "writing", "speaking", "listening", "overall"], "properties": {"overall": {"type": "number", "title": "Overall Score"}, "reading": {"type": "number", "title": "Reading Score"}, "writing": {"type": "number", "title": "Writing Score"}, "speaking": {"type": "number", "title": "Speaking Score"}, "listening": {"type": "number", "title": "Listening Score"}}}, "provider": {"type": "string", "title": "Test Provider", "maxLength": 100, "minLength": 1}, "dateOfTest": {"type": "string", "title": "Date of Test", "format": "date"}, "referenceNumber": {"type": "string", "title": "Reference Number", "maxLength": 50, "minLength": 5}}}, "FamilyMember": {"type": "object", "title": "Family Member", "required": ["givenName", "familyName", "relationshipToApplicant"], "properties": {"givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}, "relationshipToApplicant": {"type": "string", "title": "Relationship to Applicant", "maxLength": 100, "minLength": 1}}}, "FundReceived": {"type": "object", "title": "Fund Received", "required": ["fundName", "paymentFrequency", "paymentAmount", "startDate"], "properties": {"endDate": {"type": "string", "title": "End Date", "format": "date"}, "fundName": {"type": "string", "title": "Fund Name", "maxLength": 100, "minLength": 1}, "startDate": {"type": "string", "title": "Start Date", "format": "date"}, "paymentAmount": {"type": "number", "title": "Payment Amount"}, "paymentFrequency": {"type": "string", "title": "Payment Frequency", "maxLength": 50, "minLength": 1}}}, "PreviousVisa": {"type": "object", "title": "Previous Visa", "required": ["visaType", "issueDate", "expiryDate"], "properties": {"visaType": {"type": "string", "title": "Visa Type", "maxLength": 100, "minLength": 1}, "issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "mainPurposeOfStay": {"type": "string", "title": "Main Purpose of Stay", "maxLength": 500, "minLength": 1}}}, "DegreeDetails": {"type": "object", "title": "Degree Details", "properties": {"degreeTitle": {"type": "string", "title": "Degree Title", "maxLength": 150, "minLength": 2}, "yearOfAward": {"type": "string", "title": "Year of Award", "maxLength": 4, "minLength": 4}, "countryOfAward": {"type": "string", "title": "Country of Award", "maxLength": 60, "minLength": 2}, "awardingInstitution": {"type": "string", "title": "Awarding Institution", "maxLength": 150, "minLength": 2}}}, "FamilyDetails": {"type": "object", "title": "Family Details", "required": ["hasPartner", "hasPreviousPartnerships", "hasOtherFamilyInUK"], "properties": {"spouse": {"$ref": "#/definitions/Spouse", "title": "Spouse/Partner"}, "parents": {"$ref": "#/definitions/Parents", "title": "Parents"}, "children": {"type": "array", "items": {"$ref": "#/definitions/Child"}, "title": "Children"}, "hasParents": {"type": "boolean", "title": "Has Parents Information"}, "hasPartner": {"type": "boolean", "title": "Has Partner"}, "hasChildren": {"type": "boolean", "title": "Has Children"}, "otherFamilyInUK": {"type": "array", "items": {"$ref": "#/definitions/FamilyMember"}, "title": "Other Family Members in UK"}, "hasOtherFamilyInUK": {"type": "boolean", "title": "Has Other Family in UK"}, "previousPartnerships": {"type": "array", "items": {"$ref": "#/definitions/PreviousPartnership"}, "title": "Previous Partnerships"}, "hasPreviousPartnerships": {"type": "boolean", "title": "Has Previous Partnerships"}}, "dependencies": {"spouse": ["hasPartner"], "parents": ["hasParents"], "children": ["hasChildren"], "otherFamilyInUK": ["hasOtherFamilyInUK"], "previousPartnerships": ["hasPreviousPartnerships"]}}, "TravelHistory": {"if": {"properties": {"hasTravelledLast10Years": {"const": true}}}, "then": {"minProperties": 2}, "type": "object", "title": "Travel History", "required": ["hasTravelledLast10Years"], "properties": {"ukVisits": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}, "title": "UK Visits"}, "otherCountries": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}, "title": "Other Countries"}, "specificCountries": {"type": "object", "properties": {"eea": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "usa": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "canada": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "australia": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "newZealand": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "switzerland": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}}}, "hasTravelledLast10Years": {"type": "boolean", "title": "Travelled in Last 10 Years"}}}, "AdviserAddress": {"$ref": "#/definitions/AddressBase"}, "AdviserDetails": {"type": "object", "title": "Adviser Details", "properties": {"name": {"type": "string", "title": "Name", "maxLength": 200, "minLength": 1}, "email": {"type": "string", "title": "Email", "format": "email", "maxLength": 254, "minLength": 5}, "address": {"$ref": "#/definitions/AdviserAddress", "title": "Address"}, "telephone": {"type": "string", "title": "Telephone", "maxLength": 30, "minLength": 5}, "companyName": {"type": "string", "title": "Company Name", "maxLength": 150, "minLength": 1}, "regulationBody": {"type": "string", "title": "Regulation Body", "maxLength": 100, "minLength": 1}, "registrationNumber": {"type": "string", "title": "Registration Number", "maxLength": 50, "minLength": 5}}}, "CurrentAddress": {"allOf": [{"$ref": "#/definitions/Address"}, {"type": "object", "required": ["isCurrentAddress"], "properties": {"isCurrentAddress": {"type": "boolean", "title": "Is Current Address"}}}]}, "Qualifications": {"type": "object", "title": "Qualifications", "properties": {"phdDetails": {"$ref": "#/definitions/PhdDetails", "title": "PhD Details"}}}, "SponsorAddress": {"$ref": "#/definitions/AddressBase"}, "CriminalHistory": {"$ref": "#/definitions/BreachBase"}, "CurrentLocation": {"type": "object", "title": "Current Location", "required": ["country", "isInUK"], "properties": {"isInUK": {"type": "boolean", "title": "Is in UK"}, "country": {"type": "string", "title": "Country", "maxLength": 60, "minLength": 2}}}, "CurrentUKStatus": {"if": {"properties": {"hasCurrentLeave": {"const": true}}}, "then": {"required": ["currentVisaType", "expiryDate"]}, "type": "object", "title": "Current UK Status", "required": ["hasCurrentLeave"], "properties": {"expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "currentVisaType": {"type": "string", "title": "Current Visa Type", "maxLength": 100}, "hasCurrentLeave": {"type": "boolean", "title": "Has Current Leave"}}}, "PersonalDetails": {"if": {"properties": {"hasOtherNames": {"const": true}}}, "then": {"properties": {"otherNames": {"minItems": 1}}}, "type": "object", "title": "Personal Details", "required": ["title", "givenName", "familyName", "fullNameAsOnPassport", "hasOtherNames", "sex", "relationshipStatus", "nationality", "countryOfBirth", "placeOfBirth", "dateOfBirth", "hasOtherNationalities"], "properties": {"sex": {"type": "string", "title": "Sex", "maxLength": 50, "minLength": 1}, "title": {"type": "string", "title": "Title", "maxLength": 20, "minLength": 1}, "givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}, "otherNames": {"type": "array", "items": {"$ref": "#/definitions/OtherName"}, "title": "Other Names"}, "dateOfBirth": {"type": "string", "title": "Date of Birth", "format": "date"}, "nationality": {"type": "string", "title": "Nationality", "maxLength": 60, "minLength": 2}, "placeOfBirth": {"type": "string", "title": "Place of Birth", "maxLength": 100, "minLength": 1}, "hasOtherNames": {"type": "boolean", "title": "Has Other Names"}, "countryOfBirth": {"type": "string", "title": "Country of Birth", "maxLength": 60, "minLength": 2}, "otherNationalities": {"type": "array", "items": {"type": "string", "maxLength": 60, "minLength": 2}, "title": "Other Nationalities"}, "relationshipStatus": {"type": "string", "title": "Relationship Status", "maxLength": 50, "minLength": 1}, "fullNameAsOnPassport": {"type": "string", "title": "Full Name as on Passport", "maxLength": 200, "minLength": 1}, "hasOtherNationalities": {"type": "boolean", "title": "Has Other Nationalities"}}}, "PreviousAddress": {"allOf": [{"$ref": "#/definitions/AddressBase"}, {"type": "object", "required": ["wasInUK", "dateLeft"], "properties": {"wasInUK": {"type": "boolean", "title": "Was in UK"}, "dateLeft": {"type": "string", "title": "Date Left", "format": "date"}}}]}, "PreviousUKVisas": {"if": {"properties": {"hasHadPreviousVisas": {"const": true}}}, "then": {"properties": {"visas": {"minItems": 1}}}, "type": "object", "title": "Previous UK Visas", "required": ["hasHadPreviousVisas"], "properties": {"visas": {"type": "array", "items": {"$ref": "#/definitions/PreviousVisa"}, "title": "Visas"}, "hasHadPreviousVisas": {"type": "boolean", "title": "Has Had Previous Visas"}}}, "UKAccommodation": {"if": {"properties": {"hasAccommodationArranged": {"const": true}}}, "then": {"required": ["addressDetails"]}, "type": "object", "title": "UK Accommodation", "required": ["hasAccommodationArranged"], "properties": {"addressDetails": {"$ref": "#/definitions/Address", "title": "Address Details"}, "hasAccommodationArranged": {"type": "boolean", "title": "Has Accommodation Arranged"}}}, "ExemptionDetails": {"type": "object", "title": "Exemption Details", "properties": {"reason": {"type": "string", "title": "Reason", "maxLength": 2500, "minLength": 10}, "professionalRegistrationNumber": {"type": "string", "title": "Professional Registration Number", "maxLength": 50, "minLength": 5}}}, "FinancialDetails": {"type": "object", "title": "Financial Details", "required": ["nationalInsuranceNumber", "publicFunds", "maintenanceCertification"], "properties": {"publicFunds": {"$ref": "#/definitions/PublicFunds", "title": "Public Funds"}, "nationalInsuranceNumber": {"$ref": "#/definitions/NationalInsuranceNumber", "title": "National Insurance Number"}, "maintenanceCertification": {"$ref": "#/definitions/MaintenanceCertification", "title": "Maintenance Certification"}}}, "HealthAndMedical": {"type": "object", "title": "Health & Medical", "required": ["tuberculosisTest", "ukMedicalHistory"], "properties": {"tuberculosisTest": {"$ref": "#/definitions/TuberculosisTest", "title": "Tuberculosis Test"}, "ukMedicalHistory": {"$ref": "#/definitions/UKMedicalHistory", "title": "UK Medical History"}}}, "MedicalTreatment": {"if": {"properties": {"wasRequiredToPay": {"const": true}}}, "then": {"required": ["hasPaidInFull"]}, "type": "object", "title": "Medical Treatment", "required": ["facilityName", "startDate", "wasRequiredToPay"], "properties": {"endDate": {"type": "string", "title": "End Date", "format": "date"}, "startDate": {"type": "string", "title": "Start Date", "format": "date"}, "facilityName": {"type": "string", "title": "Facility Name", "maxLength": 150, "minLength": 1}, "hasPaidInFull": {"type": "boolean", "title": "Has Paid in Full"}, "wasRequiredToPay": {"type": "boolean", "title": "Was Required to Pay"}}}, "TuberculosisTest": {"if": {"properties": {"isRequired": {"const": true}}}, "then": {"if": {"properties": {"hasCertificate": {"const": false}}}, "then": {"required": ["reasonForNoCertificate"], "properties": {"reasonForNoCertificate": {"minLength": 10}}}, "required": ["hasCertificate"]}, "type": "object", "title": "Tuberculosis Test", "required": ["hasLivedInRequiredCountry", "isRequired"], "properties": {"isRequired": {"type": "boolean", "title": "Is Required"}, "hasCertificate": {"type": "boolean", "title": "Has Certificate"}, "reasonForNoCertificate": {"type": "string", "title": "Reason for No Certificate", "maxLength": 2500}, "hasLivedInRequiredCountry": {"type": "boolean", "title": "Has Lived in Required Country"}}}, "UKMedicalHistory": {"if": {"properties": {"hasReceivedTreatment": {"const": true}}}, "then": {"properties": {"treatments": {"minItems": 1}}}, "type": "object", "title": "UK Medical History", "required": ["hasReceivedTreatment"], "properties": {"treatments": {"type": "array", "items": {"$ref": "#/definitions/MedicalTreatment"}, "title": "Treatments"}, "hasReceivedTreatment": {"type": "boolean", "title": "Has Received Treatment"}}}, "FamilyApplication": {"type": "object", "allOf": [{"if": {"properties": {"partnerOrChildrenApplying": {"const": true}}}, "then": {"required": ["membersApplyingWithYou"], "properties": {"membersApplyingWithYou": {"minItems": 1}}}}, {"if": {"properties": {"isJoiningExistingGroup": {"const": true}}}, "then": {"required": ["familyLinkingCode", "leadApplicantName"]}}], "title": "Family Application", "required": ["partnerOrChildrenApplying", "willOthersApply", "isJoiningExistingGroup"], "properties": {"willOthersApply": {"type": "boolean", "title": "Will Others Apply"}, "familyLinkingCode": {"type": "string", "title": "Family Linking Code", "maxLength": 50}, "leadApplicantName": {"type": "string", "title": "Lead Applicant Name", "maxLength": 200}, "isJoiningExistingGroup": {"type": "boolean", "title": "Is Joining Existing Group"}, "membersApplyingWithYou": {"type": "array", "items": {"$ref": "#/definitions/FamilyMember"}, "title": "Members Applying With You"}, "partnerOrChildrenApplying": {"type": "boolean", "title": "Partner or Children Applying"}}}, "IdentityDocuments": {"type": "object", "title": "Identity Documents", "required": ["passport", "biometricResidencePermit", "nationalIdentityCard"], "properties": {"passport": {"$ref": "#/definitions/Passport", "title": "Passport"}, "nationalIdentityCard": {"$ref": "#/definitions/NationalIdentityCard", "title": "National Identity Card"}, "biometricResidencePermit": {"$ref": "#/definitions/BiometricResidencePermit", "title": "Biometric Residence Permit"}}}, "SecurityQuestions": {"type": "object", "title": "Security Questions", "required": ["warCrimes", "terroristActivities"], "properties": {"warCrimes": {"$ref": "#/definitions/SecurityIncidentBase", "title": "War Crimes"}, "terroristActivities": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Activities"}}}, "ApplicationDetails": {"type": "object", "title": "Application Details", "required": ["intendedArrivalDate", "visaLength", "applicationLocation"], "properties": {"visaLength": {"type": "string", "title": "Visa Length", "maxLength": 50, "minLength": 1}, "applicationLocation": {"type": "string", "title": "Application Location", "maxLength": 60, "minLength": 2}, "intendedArrivalDate": {"type": "string", "title": "Intended Arrival Date", "format": "date"}}}, "ContactInformation": {"type": "object", "title": "Contact Information", "required": ["primaryEmail", "hasOtherEmailAddresses", "confirmationEmail", "telephoneNumber", "hasOtherTelephoneNumbers", "telephoneType", "currentAddress", "previousAddressHistory", "interviewLanguage"], "properties": {"primaryEmail": {"type": "string", "title": "Primary Email", "format": "email", "maxLength": 254, "minLength": 5}, "telephoneType": {"type": "string", "title": "Telephone Type", "maxLength": 50, "minLength": 1}, "currentAddress": {"$ref": "#/definitions/CurrentAddress", "title": "Current Address"}, "telephoneNumber": {"type": "string", "title": "Telephone Number", "maxLength": 30, "minLength": 5}, "confirmationEmail": {"type": "string", "title": "Confirmation Email", "format": "email", "maxLength": 254, "minLength": 5}, "interviewLanguage": {"type": "string", "title": "Interview Language", "maxLength": 60, "minLength": 2}, "hasOtherEmailAddresses": {"type": "boolean", "title": "Has Other Email Addresses"}, "previousAddressHistory": {"$ref": "#/definitions/PreviousAddressHistory", "title": "Previous Address History"}, "hasOtherTelephoneNumbers": {"type": "boolean", "title": "Has Other Telephone Numbers"}}}, "ImmigrationAdviser": {"type": "object", "title": "Immigration Adviser", "required": ["hasAdviser"], "properties": {"isUKBased": {"type": "boolean", "title": "Is UK Based"}, "hasAdviser": {"type": "boolean", "title": "Has Adviser"}, "adviserDetails": {"$ref": "#/definitions/AdviserDetails", "title": "Adviser Details"}}}, "ImmigrationHistory": {"type": "object", "title": "Immigration History", "required": ["previousUKVisas", "immigrationBreaches", "detailedImmigrationHistory", "ukImmigrationViolations"], "properties": {"previousUKVisas": {"$ref": "#/definitions/PreviousUKVisas", "title": "Previous UK Visas"}, "immigrationBreaches": {"$ref": "#/definitions/ImmigrationBreaches", "title": "Immigration Breaches"}, "ukImmigrationViolations": {"$ref": "#/definitions/UKImmigrationViolations", "title": "UK Immigration Violations"}, "detailedImmigrationHistory": {"$ref": "#/definitions/DetailedImmigrationHistory", "title": "Detailed Immigration History"}}}, "SponsorshipDetails": {"type": "object", "title": "Sponsorship Details", "required": ["hasCoS", "certificateOfSponsorshipNumber", "sponsorName", "sponsorLicenceNumber", "sponsorAddress", "jobTitle", "socCode", "isSocCodeConfirmed", "isJobOnImmigrationSalaryList", "grossAnnualSalary", "workStartDate", "workEndDate"], "properties": {"hasCoS": {"type": "boolean", "title": "Has Certificate of Sponsorship"}, "socCode": {"type": "string", "title": "SOC Code", "maxLength": 10, "minLength": 4}, "jobTitle": {"type": "string", "title": "Job Title", "maxLength": 150, "minLength": 2}, "sponsorName": {"type": "string", "title": "Sponsor Name", "maxLength": 150, "minLength": 1}, "workEndDate": {"type": "string", "title": "Work End Date", "format": "date"}, "workStartDate": {"type": "string", "title": "Work Start Date", "format": "date"}, "sponsorAddress": {"$ref": "#/definitions/SponsorAddress", "title": "Sponsor Address"}, "grossAnnualSalary": {"type": "number", "title": "Gross Annual Salary", "minimum": 0}, "isSocCodeConfirmed": {"type": "boolean", "title": "Is SOC Code Confirmed"}, "sponsorLicenceNumber": {"type": "string", "title": "Sponsor Licence Number", "maxLength": 50, "minLength": 5}, "isJobOnImmigrationSalaryList": {"type": "boolean", "title": "Is Job on Immigration Salary List"}, "certificateOfSponsorshipNumber": {"type": "string", "title": "Certificate of Sponsorship Number", "maxLength": 50, "minLength": 5}}}, "ImmigrationBreaches": {"type": "object", "title": "Immigration Breaches", "properties": {"refusedVisa": {"$ref": "#/definitions/BreachBase", "title": "Refused Visa"}, "refusedEntry": {"$ref": "#/definitions/BreachBase", "title": "Refused Entry"}, "overstayedVisa": {"$ref": "#/definitions/BreachBase", "title": "Overstayed Visa"}, "deportedOrRemoved": {"$ref": "#/definitions/BreachBase", "title": "Deported or Removed"}, "enteredUKIllegally": {"$ref": "#/definitions/BreachBase", "title": "Entered UK Illegally"}, "breachedVisaConditions": {"$ref": "#/definitions/BreachBase", "title": "Breached Visa Conditions"}}}, "NonUKGovernmentWork": {"$ref": "#/definitions/SecurityIncidentBase"}, "PreviousPartnership": {"type": "object", "title": "Previous Partnership", "required": ["partnerName", "relationshipType", "relationshipStartDate", "relationshipEndDate"], "properties": {"partnerName": {"type": "object", "title": "Partner''s Name", "required": ["firstName", "lastName"], "properties": {"lastName": {"type": "string", "title": "Last Name"}, "firstName": {"type": "string", "title": "First Name"}, "middleName": {"type": "string", "title": "Middle Name"}}}, "reasonForEnding": {"enum": ["divorce", "separation", "death", "mutual_agreement", "other"], "type": "string", "title": "Reason for Ending"}, "relationshipType": {"enum": ["marriage", "civil_partnership", "cohabitation", "long_term_relationship"], "type": "string", "title": "Type of Relationship"}, "legalDocumentation": {"type": "object", "title": "Legal Documentation", "properties": {"divorceDecree": {"type": "boolean", "title": "Divorce Decree Available"}, "deathCertificate": {"type": "boolean", "title": "Death Certificate Available"}, "separationAgreement": {"type": "boolean", "title": "Separation Agreement Available"}}}, "partnerNationality": {"type": "string", "title": "Partner''s Nationality"}, "hasChildrenTogether": {"type": "boolean", "title": "Had Children Together"}, "relationshipEndDate": {"type": "string", "title": "Relationship End Date", "format": "date"}, "relationshipStartDate": {"type": "string", "title": "Relationship Start Date", "format": "date"}, "partnerCurrentLocation": {"type": "string", "title": "Partner''s Current Country of Residence"}}}, "SensitiveEmployment": {"$ref": "#/definitions/BreachBase"}, "CharacterAndSecurity": {"type": "object", "title": "Character & Security", "required": ["criminalHistory", "securityQuestions", "sensitiveEmployment", "detailedSecurityAssessment", "nonUKGovernmentWork", "otherCharacterIssues", "additionalCharacterInformation", "sensitiveOrganisations"], "properties": {"criminalHistory": {"$ref": "#/definitions/CriminalHistory", "title": "Criminal History"}, "securityQuestions": {"$ref": "#/definitions/SecurityQuestions", "title": "Security Questions"}, "nonUKGovernmentWork": {"$ref": "#/definitions/NonUKGovernmentWork", "title": "Non-UK Government Work"}, "sensitiveEmployment": {"$ref": "#/definitions/SensitiveEmployment", "title": "Sensitive Employment"}, "otherCharacterIssues": {"$ref": "#/definitions/OtherCharacterIssues", "title": "Other Character Issues"}, "sensitiveOrganisations": {"$ref": "#/definitions/SensitiveOrganisations", "title": "Sensitive Organisations"}, "detailedSecurityAssessment": {"$ref": "#/definitions/DetailedSecurityAssessment", "title": "Detailed Security Assessment"}, "additionalCharacterInformation": {"$ref": "#/definitions/AdditionalCharacterInformation", "title": "Additional Character Information"}}}, "NationalIdentityCard": {"if": {"properties": {"hasNationalIdCard": {"const": true}}}, "then": {"required": ["idCardNumber", "issuingAuthority", "issueDate", "expiryDate"], "properties": {"idCardNumber": {"minLength": 5}, "issuingAuthority": {"minLength": 2}}}, "type": "object", "title": "National Identity Card", "required": ["hasNationalIdCard"], "properties": {"issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "idCardNumber": {"type": "string", "title": "ID Card Number", "maxLength": 50}, "issuingAuthority": {"type": "string", "title": "Issuing Authority", "maxLength": 100}, "hasNationalIdCard": {"type": "boolean", "title": "Has National ID Card"}}}, "OtherCharacterIssues": {"$ref": "#/definitions/BreachBase"}, "SecurityIncidentBase": {"if": {"properties": {"hasBeenInvolved": {"const": true}}}, "then": {"required": ["details"], "properties": {"details": {"minLength": 10}}}, "type": "object", "title": "Security Incident Base", "required": ["hasBeenInvolved"], "properties": {"date": {"type": "string", "title": "Date"}, "country": {"type": "string", "title": "Country", "maxLength": 60}, "details": {"type": "string", "title": "Details", "maxLength": 2500}, "circumstances": {"type": "string", "title": "Circumstances", "maxLength": 2500}, "hasBeenInvolved": {"type": "boolean", "title": "Has Been Involved"}}}, "ImmigrationActionBase": {"if": {"properties": {"hasOccurred": {"const": true}}}, "then": {"required": ["details"], "properties": {"details": {"minLength": 10}}}, "type": "object", "required": ["hasOccurred"], "properties": {"date": {"type": "string", "title": "Date"}, "reason": {"type": "string", "title": "Reason", "maxLength": 500}, "country": {"type": "string", "title": "Country", "maxLength": 60}, "details": {"type": "string", "title": "Details", "maxLength": 2500}, "hasOccurred": {"type": "boolean", "title": "Has Occurred"}}}, "EnglishLanguageAbility": {"type": "object", "title": "English Language Ability", "required": ["methodOfProof"], "properties": {"testDetails": {"$ref": "#/definitions/TestDetails", "title": "Test Details"}, "degreeDetails": {"$ref": "#/definitions/DegreeDetails", "title": "Degree Details"}, "methodOfProof": {"type": "string", "title": "Method of Proof", "minLength": 1}, "exemptionDetails": {"$ref": "#/definitions/ExemptionDetails", "title": "Exemption Details"}}}, "PreviousAddressHistory": {"if": {"properties": {"hasLivedAtOtherAddress": {"const": true}}}, "then": {"properties": {"previousAddresses": {"minItems": 1}}}, "type": "object", "title": "Previous Address History", "required": ["hasLivedAtOtherAddress"], "properties": {"previousAddresses": {"type": "array", "items": {"$ref": "#/definitions/PreviousAddress"}, "title": "Previous Addresses"}, "hasLivedAtOtherAddress": {"type": "boolean", "title": "Has Lived at Other Address"}}}, "SensitiveOrganisations": {"type": "object", "title": "Sensitive Organisations", "required": ["governmentOrganisations", "armedForces", "securityServices", "mediaOrganisations", "judiciary"], "properties": {"judiciary": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Judiciary"}, "armedForces": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Armed Forces"}, "securityServices": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Security Services"}, "mediaOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Media Organisations"}, "governmentOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Government Organisations"}}}, "NationalInsuranceNumber": {"if": {"properties": {"hasNumber": {"const": true}}}, "then": {"required": ["number"], "properties": {"number": {"minLength": 5}}}, "type": "object", "title": "National Insurance Number", "required": ["hasNumber"], "properties": {"number": {"type": "string", "title": "NI Number", "maxLength": 20}, "hasNumber": {"type": "boolean", "title": "Has NI Number"}}}, "UKImmigrationViolations": {"type": "object", "title": "UK Immigration Violations", "properties": {"illegalEntry": {"$ref": "#/definitions/BreachBase", "title": "Illegal Entry"}, "overstayedVisa": {"$ref": "#/definitions/BreachBase", "title": "Overstayed Visa"}, "otherViolations": {"$ref": "#/definitions/BreachBase", "title": "Other Violations"}, "falseInformation": {"$ref": "#/definitions/BreachBase", "title": "False Information"}, "breachedConditions": {"$ref": "#/definitions/BreachBase", "title": "Breached Conditions"}}}, "BiometricResidencePermit": {"if": {"properties": {"hasBRP": {"const": true}}}, "then": {"required": ["brpNumber", "issueDate", "expiryDate"], "properties": {"brpNumber": {"minLength": 5}}}, "type": "object", "title": "Biometric Residence Permit", "required": ["hasBRP"], "properties": {"hasBRP": {"type": "boolean", "title": "Has BRP"}, "brpNumber": {"type": "string", "title": "BRP Number", "maxLength": 50}, "issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}}}, "MaintenanceCertification": {"type": "object", "title": "Maintenance Certification", "required": ["isCertifiedByCompany", "isFamilyCertifiedByCompany"], "properties": {"isCertifiedByCompany": {"type": "boolean", "title": "Is Certified by Company"}, "isFamilyCertifiedByCompany": {"type": "boolean", "title": "Is Family Certified by Company"}}}, "DetailedImmigrationHistory": {"type": "object", "title": "Detailed Immigration History", "properties": {"removal": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Removal"}, "deportation": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Deportation"}, "visaRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Visa Refusals"}, "asylumRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Asylum Refusals"}, "borderRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Border Refusals"}, "exclusionOrBan": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Exclusion or Ban"}, "requiredToLeave": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Required to Leave"}, "permissionRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Permission Refusals"}}}, "DetailedSecurityAssessment": {"type": "object", "title": "Detailed Security Assessment", "required": ["warCrimes", "terroristActivities", "terroristOrganisations", "terroristViews", "extremistOrganisations", "extremistViews"], "properties": {"warCrimes": {"$ref": "#/definitions/SecurityIncidentBase", "title": "War Crimes"}, "extremistViews": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Extremist Views"}, "terroristViews": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Views"}, "terroristActivities": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Activities"}, "extremistOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Extremist Organisations"}, "terroristOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Organisations"}}}, "StatusInApplicationCountry": {"type": "object", "title": "Status in Application Country", "required": ["permissionType", "statusDetails"], "properties": {"statusDetails": {"type": "string", "title": "Status Details", "maxLength": 255, "minLength": 2}, "permissionType": {"type": "string", "title": "Permission Type", "maxLength": 100, "minLength": 2}}}, "AdditionalCharacterInformation": {"$ref": "#/definitions/BreachBase"}}}'::jsonb, '{}'::text);
INSERT INTO legalcase.profile_schemas (id, name, description, visa_type, schema_version, required_fields, dummy_data, field_definitions, is_active, created_by, updated_by, created_at, updated_at, deleted, deleted_at, deleted_by, json_schema, json_template) VALUES ('880e5c10-4504-4977-b768-86e1e037f016'::varchar(36), 'Comprehensive Skilled Worker Visa Profile-demo'::varchar(255), 'Complete profile schema for Skilled Worker visa applications with all required sections'::text, 'SKILLED_WORKER_DEMO'::varchar(50), '3.2'::varchar(50), '{}'::jsonb, '{"familyDetails": {"parents": {"provideDetails": false}, "hasParents": false, "hasPartner": false, "hasChildren": false, "hasOtherFamilyInUK": false, "hasPreviousPartnerships": false}, "travelHistory": {"ukVisits": [{"country": "United Kingdom", "exitDate": "2023-10-25", "visaType": "Standard Visitor visa", "entryDate": "2023-10-10", "reasonForVisit": "Tourism"}], "specificCountries": {"eea": [{"country": "Italy", "exitDate": "2024-07-25", "entryDate": "2024-07-15", "reasonForVisit": "Tourism"}]}, "hasTravelledLast10Years": true}, "qualifications": {"phdDetails": {"hasRelevantPhD": false}}, "currentUKStatus": {"hasCurrentLeave": false}, "personalDetails": {"sex": "Female", "title": "Ms", "givenName": "Elif", "familyName": "Kaya", "dateOfBirth": "1996-05-22", "nationality": "Turkish", "placeOfBirth": "Istanbul", "hasOtherNames": false, "countryOfBirth": "Turkey", "relationshipStatus": "Single", "fullNameAsOnPassport": "Elif Kaya", "hasOtherNationalities": false}, "ukAccommodation": {"hasAccommodationArranged": false}, "financialDetails": {"publicFunds": {"hasReceived": false, "receivedSince2021": false}, "nationalInsuranceNumber": {"hasNumber": false}, "maintenanceCertification": {"isCertifiedByCompany": true, "isFamilyCertifiedByCompany": false}}, "healthAndMedical": {"tuberculosisTest": {"isRequired": false, "hasCertificate": false, "reasonForNoCertificate": "Not required for applicants from Turkey.", "hasLivedInRequiredCountry": false}, "ukMedicalHistory": {"hasReceivedTreatment": false}}, "familyApplication": {"willOthersApply": false, "isJoiningExistingGroup": false, "partnerOrChildrenApplying": false}, "identityDocuments": {"passport": {"issueDate": "2021-11-30", "expiryDate": "2031-11-29", "passportNumber": "U12345678", "issuingAuthority": "Republic of Turkey"}, "nationalIdentityCard": {"hasNationalIdCard": false}, "biometricResidencePermit": {"hasBRP": false}}, "applicationDetails": {"visaLength": "5 years", "applicationLocation": "Turkey", "intendedArrivalDate": "2025-08-25"}, "contactInformation": {"primaryEmail": "elif.kaya96@emailservice.com", "telephoneType": "Mobile", "currentAddress": {"city": "Istanbul", "isInUK": false, "country": "Turkey", "postalCode": "34710", "dateMovedIn": "2018-06-01", "addressLine1": "Atatürk Cd. No: 45, Daire: 6", "addressLine2": "Kadiköy", "ownershipStatus": "Other", "provinceOrState": "Istanbul", "isCurrentAddress": true, "ownershipDetails": "Living with parents who own the property"}, "telephoneNumber": "+90 532 123 45 67", "confirmationEmail": "elif.kaya96@emailservice.com", "interviewLanguage": "English", "hasOtherEmailAddresses": false, "previousAddressHistory": {"previousAddresses": [{"city": "Istanbul", "country": "Turkey", "wasInUK": false, "dateLeft": "2018-05-31", "addressLine1": "Cumhuriyet Sk. No: 12"}], "hasLivedAtOtherAddress": true}, "hasOtherTelephoneNumbers": false}, "immigrationAdviser": {"isUKBased": false, "hasAdviser": false}, "immigrationHistory": {"previousUKVisas": {"visas": [{"visaType": "Standard Visitor visa", "issueDate": "2023-10-05", "expiryDate": "2024-04-04"}], "hasHadPreviousVisas": true}, "immigrationBreaches": {"refusedVisa": {"hasOccurred": false}, "refusedEntry": {"hasOccurred": false}, "overstayedVisa": {"hasOccurred": false}, "deportedOrRemoved": {"hasOccurred": false}, "enteredUKIllegally": {"hasOccurred": false}, "breachedVisaConditions": {"hasOccurred": false}}, "ukImmigrationViolations": {"illegalEntry": {"hasOccurred": false}, "overstayedVisa": {"hasOccurred": false}, "otherViolations": {"hasOccurred": false}, "falseInformation": {"hasOccurred": false}, "breachedConditions": {"hasOccurred": false}}, "detailedImmigrationHistory": {"removal": {"hasOccurred": false}, "deportation": {"hasOccurred": false}, "visaRefusals": {"hasOccurred": false}, "asylumRefusals": {"hasOccurred": false}, "borderRefusals": {"hasOccurred": false}, "exclusionOrBan": {"hasOccurred": false}, "requiredToLeave": {"hasOccurred": false}, "permissionRefusals": {"hasOccurred": false}}}, "sponsorshipDetails": {"hasCoS": true, "socCode": "2119", "jobTitle": "Data Scientist", "sponsorName": "Quantum Analytics UK", "workEndDate": "2030-08-31", "workStartDate": "2025-09-01", "sponsorAddress": {"city": "London", "country": "United Kingdom", "postalCode": "E14 5AB", "addressLine1": "Level 39, One Canada Square", "addressLine2": "Canary Wharf"}, "grossAnnualSalary": 68000, "isSocCodeConfirmed": true, "sponsorLicenceNumber": "HG5Y7T8R", "isJobOnImmigrationSalaryList": true, "certificateOfSponsorshipNumber": "C1D2E3F4G5H6J7K8"}, "characterAndSecurity": {"criminalHistory": {"hasOccurred": false}, "securityQuestions": {"warCrimes": {"hasBeenInvolved": false}, "terroristActivities": {"hasBeenInvolved": false}}, "nonUKGovernmentWork": {"hasBeenInvolved": false}, "sensitiveEmployment": {"hasOccurred": false}, "otherCharacterIssues": {"hasOccurred": false}, "sensitiveOrganisations": {"judiciary": {"hasBeenInvolved": false}, "armedForces": {"hasBeenInvolved": false}, "securityServices": {"hasBeenInvolved": false}, "mediaOrganisations": {"hasBeenInvolved": false}, "governmentOrganisations": {"hasBeenInvolved": false}}, "detailedSecurityAssessment": {"warCrimes": {"hasBeenInvolved": false}, "extremistViews": {"hasBeenInvolved": false}, "terroristViews": {"hasBeenInvolved": false}, "terroristActivities": {"hasBeenInvolved": false}, "extremistOrganisations": {"hasBeenInvolved": false}, "terroristOrganisations": {"hasBeenInvolved": false}}, "additionalCharacterInformation": {"hasOccurred": false}}, "englishLanguageAbility": {"degreeDetails": {"degreeTitle": "MSc in Data Analytics", "yearOfAward": "2022", "countryOfAward": "Ireland", "awardingInstitution": "University College Dublin"}, "methodOfProof": "Degree Taught in English"}, "statusInApplicationCountry": {"statusDetails": "Turkish citizen by birth.", "permissionType": "I am a national of this country"}}'::jsonb, '{}'::jsonb, true::boolean, 'system'::varchar(36), 'system'::varchar(36), '2025-06-17 21:22:03.999133'::timestamp, '2025-06-24 05:54:16.789454'::timestamp, false::boolean, null::timestamp, null::varchar(36), '{"type": "object", "$schema": "https://json-schema.org/draft/2019-09/schema", "required": ["applicationDetails", "statusInApplicationCountry", "personalDetails", "contactInformation", "ukAccommodation", "identityDocuments", "currentUKStatus", "sponsorshipDetails", "qualifications", "englishLanguageAbility", "travelHistory", "immigrationHistory", "familyDetails", "familyApplication", "healthAndMedical", "financialDetails", "characterAndSecurity", "immigrationAdviser"], "properties": {"familyDetails": {"$ref": "#/definitions/FamilyDetails", "title": "Family Details"}, "travelHistory": {"$ref": "#/definitions/TravelHistory", "title": "Travel History"}, "qualifications": {"$ref": "#/definitions/Qualifications", "title": "Qualifications"}, "currentUKStatus": {"$ref": "#/definitions/CurrentUKStatus", "title": "Current UK Status"}, "personalDetails": {"$ref": "#/definitions/PersonalDetails", "title": "Personal Details"}, "ukAccommodation": {"$ref": "#/definitions/UKAccommodation", "title": "UK Accommodation"}, "financialDetails": {"$ref": "#/definitions/FinancialDetails", "title": "Financial Details"}, "healthAndMedical": {"$ref": "#/definitions/HealthAndMedical", "title": "Health & Medical"}, "familyApplication": {"$ref": "#/definitions/FamilyApplication", "title": "Family Application"}, "identityDocuments": {"$ref": "#/definitions/IdentityDocuments", "title": "Identity Documents"}, "applicationDetails": {"$ref": "#/definitions/ApplicationDetails", "title": "Application Details"}, "contactInformation": {"$ref": "#/definitions/ContactInformation", "title": "Contact Information"}, "immigrationAdviser": {"$ref": "#/definitions/ImmigrationAdviser", "title": "Immigration Adviser"}, "immigrationHistory": {"$ref": "#/definitions/ImmigrationHistory", "title": "Immigration History"}, "sponsorshipDetails": {"$ref": "#/definitions/SponsorshipDetails", "title": "Sponsorship Details"}, "characterAndSecurity": {"$ref": "#/definitions/CharacterAndSecurity", "title": "Character & Security"}, "englishLanguageAbility": {"$ref": "#/definitions/EnglishLanguageAbility", "title": "English Language Ability"}, "statusInApplicationCountry": {"$ref": "#/definitions/StatusInApplicationCountry", "title": "Status in Application Country"}}, "definitions": {"Child": {"allOf": [{"$ref": "#/definitions/PersonBase"}, {"type": "object", "required": ["relationship", "isApplyingWithYou"], "properties": {"relationship": {"type": "string", "title": "Relationship", "maxLength": 100, "minLength": 1}, "passportNumber": {"type": "string", "title": "Passport Number", "maxLength": 50, "minLength": 5}, "isApplyingWithYou": {"type": "boolean", "title": "Applying With You"}}}]}, "Parent": {"$ref": "#/definitions/PersonBase"}, "Spouse": {"allOf": [{"$ref": "#/definitions/PersonBase"}, {"type": "object", "properties": {"passportNumber": {"type": "string", "title": "Passport Number", "maxLength": 50, "minLength": 5}, "currentLocation": {"$ref": "#/definitions/CurrentLocation", "title": "Current Location"}, "isApplyingWithYou": {"type": "boolean", "title": "Applying With You"}}}]}, "Address": {"allOf": [{"$ref": "#/definitions/AddressBase"}, {"type": "object", "required": ["isInUK"], "properties": {"isInUK": {"type": "boolean", "title": "Is in UK"}, "dateMovedIn": {"type": "string", "title": "Date Moved In", "format": "date"}, "ownershipStatus": {"type": "string", "title": "Ownership Status", "maxLength": 100}, "ownershipDetails": {"type": "string", "title": "Ownership Details", "maxLength": 2500}}}]}, "Parents": {"if": {"properties": {"provideDetails": {"const": true}}}, "then": {"anyOf": [{"required": ["father"]}, {"required": ["mother"]}]}, "type": "object", "title": "Parents", "required": ["provideDetails"], "properties": {"father": {"$ref": "#/definitions/Parent", "title": "Father"}, "mother": {"$ref": "#/definitions/Parent", "title": "Mother"}, "provideDetails": {"type": "boolean", "title": "Provide Parent Details"}}}, "Passport": {"type": "object", "title": "Passport", "required": ["passportNumber", "issuingAuthority", "issueDate", "expiryDate"], "properties": {"issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "passportNumber": {"type": "string", "title": "Passport Number", "maxLength": 50, "minLength": 5}, "issuingAuthority": {"type": "string", "title": "Issuing Authority", "maxLength": 100, "minLength": 2}}}, "OtherName": {"type": "object", "title": "Other Name", "required": ["givenName", "familyName"], "properties": {"givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}}}, "VisitBase": {"type": "object", "required": ["country", "entryDate", "exitDate", "reasonForVisit"], "properties": {"country": {"type": "string", "title": "Country", "maxLength": 60, "minLength": 2}, "exitDate": {"type": "string", "title": "Exit Date", "format": "date"}, "visaType": {"type": "string", "title": "Visa Type", "maxLength": 100}, "entryDate": {"type": "string", "title": "Entry Date", "format": "date"}, "reasonForVisit": {"type": "string", "title": "Reason for Visit", "maxLength": 500, "minLength": 1}}}, "BreachBase": {"if": {"properties": {"hasOccurred": {"const": true}}}, "then": {"required": ["details"], "properties": {"details": {"minLength": 10}}}, "type": "object", "title": "Breach Base", "required": ["hasOccurred"], "properties": {"date": {"type": "string", "title": "Date"}, "details": {"type": "string", "title": "Details", "maxLength": 2500}, "hasOccurred": {"type": "boolean", "title": "Has Occurred"}, "circumstances": {"type": "string", "title": "Circumstances", "maxLength": 2500}}}, "PersonBase": {"type": "object", "title": "Person Base", "properties": {"givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}, "dateOfBirth": {"type": "string", "title": "Date of Birth", "format": "date"}, "nationality": {"type": "string", "title": "Nationality", "maxLength": 60, "minLength": 2}}}, "PhdDetails": {"type": "object", "title": "PhD Details", "required": ["hasRelevantPhD"], "properties": {"hasRelevantPhD": {"type": "boolean", "title": "Has Relevant PhD"}}}, "AddressBase": {"type": "object", "title": "Address Base", "required": ["addressLine1", "city", "country"], "properties": {"city": {"type": "string", "title": "City", "maxLength": 100, "minLength": 1}, "country": {"type": "string", "title": "Country", "maxLength": 60, "minLength": 2}, "postalCode": {"type": "string", "title": "Postal Code", "maxLength": 20, "minLength": 2}, "addressLine1": {"type": "string", "title": "Address Line 1", "maxLength": 255, "minLength": 1}, "addressLine2": {"type": "string", "title": "Address Line 2", "maxLength": 255}, "provinceOrState": {"type": "string", "title": "Province/State", "maxLength": 100}}}, "PublicFunds": {"type": "object", "title": "Public Funds", "required": ["hasReceived", "receivedSince2021"], "properties": {"hasReceived": {"type": "boolean", "title": "Has Received Public Funds"}, "fundsReceived": {"type": "array", "items": {"$ref": "#/definitions/FundReceived"}, "title": "Funds Received"}, "receivedSince2021": {"type": "boolean", "title": "Received Since 2021"}}}, "TestDetails": {"type": "object", "title": "Test Details", "properties": {"type": {"type": "string", "title": "Test Type", "maxLength": 100, "minLength": 1}, "scores": {"type": "object", "title": "Test Scores", "required": ["reading", "writing", "speaking", "listening", "overall"], "properties": {"overall": {"type": "number", "title": "Overall Score"}, "reading": {"type": "number", "title": "Reading Score"}, "writing": {"type": "number", "title": "Writing Score"}, "speaking": {"type": "number", "title": "Speaking Score"}, "listening": {"type": "number", "title": "Listening Score"}}}, "provider": {"type": "string", "title": "Test Provider", "maxLength": 100, "minLength": 1}, "dateOfTest": {"type": "string", "title": "Date of Test", "format": "date"}, "referenceNumber": {"type": "string", "title": "Reference Number", "maxLength": 50, "minLength": 5}}}, "FamilyMember": {"type": "object", "title": "Family Member", "required": ["givenName", "familyName", "relationshipToApplicant"], "properties": {"givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}, "relationshipToApplicant": {"type": "string", "title": "Relationship to Applicant", "maxLength": 100, "minLength": 1}}}, "FundReceived": {"type": "object", "title": "Fund Received", "required": ["fundName", "paymentFrequency", "paymentAmount", "startDate"], "properties": {"endDate": {"type": "string", "title": "End Date", "format": "date"}, "fundName": {"type": "string", "title": "Fund Name", "maxLength": 100, "minLength": 1}, "startDate": {"type": "string", "title": "Start Date", "format": "date"}, "paymentAmount": {"type": "number", "title": "Payment Amount"}, "paymentFrequency": {"type": "string", "title": "Payment Frequency", "maxLength": 50, "minLength": 1}}}, "PreviousVisa": {"type": "object", "title": "Previous Visa", "required": ["visaType", "issueDate", "expiryDate"], "properties": {"visaType": {"type": "string", "title": "Visa Type", "maxLength": 100, "minLength": 1}, "issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "mainPurposeOfStay": {"type": "string", "title": "Main Purpose of Stay", "maxLength": 500, "minLength": 1}}}, "DegreeDetails": {"type": "object", "title": "Degree Details", "properties": {"degreeTitle": {"type": "string", "title": "Degree Title", "maxLength": 150, "minLength": 2}, "yearOfAward": {"type": "string", "title": "Year of Award", "maxLength": 4, "minLength": 4}, "countryOfAward": {"type": "string", "title": "Country of Award", "maxLength": 60, "minLength": 2}, "awardingInstitution": {"type": "string", "title": "Awarding Institution", "maxLength": 150, "minLength": 2}}}, "FamilyDetails": {"type": "object", "title": "Family Details", "required": ["hasPartner", "hasPreviousPartnerships", "hasOtherFamilyInUK"], "properties": {"spouse": {"$ref": "#/definitions/Spouse", "title": "Spouse/Partner"}, "parents": {"$ref": "#/definitions/Parents", "title": "Parents"}, "children": {"type": "array", "items": {"$ref": "#/definitions/Child"}, "title": "Children"}, "hasParents": {"type": "boolean", "title": "Has Parents Information"}, "hasPartner": {"type": "boolean", "title": "Has Partner"}, "hasChildren": {"type": "boolean", "title": "Has Children"}, "otherFamilyInUK": {"type": "array", "items": {"$ref": "#/definitions/FamilyMember"}, "title": "Other Family Members in UK"}, "hasOtherFamilyInUK": {"type": "boolean", "title": "Has Other Family in UK"}, "previousPartnerships": {"type": "array", "items": {"$ref": "#/definitions/PreviousPartnership"}, "title": "Previous Partnerships"}, "hasPreviousPartnerships": {"type": "boolean", "title": "Has Previous Partnerships"}}, "dependencies": {"spouse": ["hasPartner"], "parents": ["hasParents"], "children": ["hasChildren"], "otherFamilyInUK": ["hasOtherFamilyInUK"], "previousPartnerships": ["hasPreviousPartnerships"]}}, "TravelHistory": {"if": {"properties": {"hasTravelledLast10Years": {"const": true}}}, "then": {"minProperties": 2}, "type": "object", "title": "Travel History", "required": ["hasTravelledLast10Years"], "properties": {"ukVisits": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}, "title": "UK Visits"}, "otherCountries": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}, "title": "Other Countries"}, "specificCountries": {"type": "object", "properties": {"eea": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "usa": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "canada": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "australia": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "newZealand": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}, "switzerland": {"type": "array", "items": {"$ref": "#/definitions/VisitBase"}}}}, "hasTravelledLast10Years": {"type": "boolean", "title": "Travelled in Last 10 Years"}}}, "AdviserAddress": {"$ref": "#/definitions/AddressBase"}, "AdviserDetails": {"type": "object", "title": "Adviser Details", "properties": {"name": {"type": "string", "title": "Name", "maxLength": 200, "minLength": 1}, "email": {"type": "string", "title": "Email", "format": "email", "maxLength": 254, "minLength": 5}, "address": {"$ref": "#/definitions/AdviserAddress", "title": "Address"}, "telephone": {"type": "string", "title": "Telephone", "maxLength": 30, "minLength": 5}, "companyName": {"type": "string", "title": "Company Name", "maxLength": 150, "minLength": 1}, "regulationBody": {"type": "string", "title": "Regulation Body", "maxLength": 100, "minLength": 1}, "registrationNumber": {"type": "string", "title": "Registration Number", "maxLength": 50, "minLength": 5}}}, "CurrentAddress": {"allOf": [{"$ref": "#/definitions/Address"}, {"type": "object", "required": ["isCurrentAddress"], "properties": {"isCurrentAddress": {"type": "boolean", "title": "Is Current Address"}}}]}, "Qualifications": {"type": "object", "title": "Qualifications", "properties": {"phdDetails": {"$ref": "#/definitions/PhdDetails", "title": "PhD Details"}}}, "SponsorAddress": {"$ref": "#/definitions/AddressBase"}, "CriminalHistory": {"$ref": "#/definitions/BreachBase"}, "CurrentLocation": {"type": "object", "title": "Current Location", "required": ["country", "isInUK"], "properties": {"isInUK": {"type": "boolean", "title": "Is in UK"}, "country": {"type": "string", "title": "Country", "maxLength": 60, "minLength": 2}}}, "CurrentUKStatus": {"if": {"properties": {"hasCurrentLeave": {"const": true}}}, "then": {"required": ["currentVisaType", "expiryDate"]}, "type": "object", "title": "Current UK Status", "required": ["hasCurrentLeave"], "properties": {"expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "currentVisaType": {"type": "string", "title": "Current Visa Type", "maxLength": 100}, "hasCurrentLeave": {"type": "boolean", "title": "Has Current Leave"}}}, "PersonalDetails": {"if": {"properties": {"hasOtherNames": {"const": true}}}, "then": {"properties": {"otherNames": {"minItems": 1}}}, "type": "object", "title": "Personal Details", "required": ["title", "givenName", "familyName", "fullNameAsOnPassport", "hasOtherNames", "sex", "relationshipStatus", "nationality", "countryOfBirth", "placeOfBirth", "dateOfBirth", "hasOtherNationalities"], "properties": {"sex": {"type": "string", "title": "Sex", "maxLength": 50, "minLength": 1}, "title": {"type": "string", "title": "Title", "maxLength": 20, "minLength": 1}, "givenName": {"type": "string", "title": "Given Name", "maxLength": 100, "minLength": 1}, "familyName": {"type": "string", "title": "Family Name", "maxLength": 100, "minLength": 1}, "otherNames": {"type": "array", "items": {"$ref": "#/definitions/OtherName"}, "title": "Other Names"}, "dateOfBirth": {"type": "string", "title": "Date of Birth", "format": "date"}, "nationality": {"type": "string", "title": "Nationality", "maxLength": 60, "minLength": 2}, "placeOfBirth": {"type": "string", "title": "Place of Birth", "maxLength": 100, "minLength": 1}, "hasOtherNames": {"type": "boolean", "title": "Has Other Names"}, "countryOfBirth": {"type": "string", "title": "Country of Birth", "maxLength": 60, "minLength": 2}, "otherNationalities": {"type": "array", "items": {"type": "string", "maxLength": 60, "minLength": 2}, "title": "Other Nationalities"}, "relationshipStatus": {"type": "string", "title": "Relationship Status", "maxLength": 50, "minLength": 1}, "fullNameAsOnPassport": {"type": "string", "title": "Full Name as on Passport", "maxLength": 200, "minLength": 1}, "hasOtherNationalities": {"type": "boolean", "title": "Has Other Nationalities"}}}, "PreviousAddress": {"allOf": [{"$ref": "#/definitions/AddressBase"}, {"type": "object", "required": ["wasInUK", "dateLeft"], "properties": {"wasInUK": {"type": "boolean", "title": "Was in UK"}, "dateLeft": {"type": "string", "title": "Date Left", "format": "date"}}}]}, "PreviousUKVisas": {"if": {"properties": {"hasHadPreviousVisas": {"const": true}}}, "then": {"properties": {"visas": {"minItems": 1}}}, "type": "object", "title": "Previous UK Visas", "required": ["hasHadPreviousVisas"], "properties": {"visas": {"type": "array", "items": {"$ref": "#/definitions/PreviousVisa"}, "title": "Visas"}, "hasHadPreviousVisas": {"type": "boolean", "title": "Has Had Previous Visas"}}}, "UKAccommodation": {"if": {"properties": {"hasAccommodationArranged": {"const": true}}}, "then": {"required": ["addressDetails"]}, "type": "object", "title": "UK Accommodation", "required": ["hasAccommodationArranged"], "properties": {"addressDetails": {"$ref": "#/definitions/Address", "title": "Address Details"}, "hasAccommodationArranged": {"type": "boolean", "title": "Has Accommodation Arranged"}}}, "ExemptionDetails": {"type": "object", "title": "Exemption Details", "properties": {"reason": {"type": "string", "title": "Reason", "maxLength": 2500, "minLength": 10}, "professionalRegistrationNumber": {"type": "string", "title": "Professional Registration Number", "maxLength": 50, "minLength": 5}}}, "FinancialDetails": {"type": "object", "title": "Financial Details", "required": ["nationalInsuranceNumber", "publicFunds", "maintenanceCertification"], "properties": {"publicFunds": {"$ref": "#/definitions/PublicFunds", "title": "Public Funds"}, "nationalInsuranceNumber": {"$ref": "#/definitions/NationalInsuranceNumber", "title": "National Insurance Number"}, "maintenanceCertification": {"$ref": "#/definitions/MaintenanceCertification", "title": "Maintenance Certification"}}}, "HealthAndMedical": {"type": "object", "title": "Health & Medical", "required": ["tuberculosisTest", "ukMedicalHistory"], "properties": {"tuberculosisTest": {"$ref": "#/definitions/TuberculosisTest", "title": "Tuberculosis Test"}, "ukMedicalHistory": {"$ref": "#/definitions/UKMedicalHistory", "title": "UK Medical History"}}}, "MedicalTreatment": {"if": {"properties": {"wasRequiredToPay": {"const": true}}}, "then": {"required": ["hasPaidInFull"]}, "type": "object", "title": "Medical Treatment", "required": ["facilityName", "startDate", "wasRequiredToPay"], "properties": {"endDate": {"type": "string", "title": "End Date", "format": "date"}, "startDate": {"type": "string", "title": "Start Date", "format": "date"}, "facilityName": {"type": "string", "title": "Facility Name", "maxLength": 150, "minLength": 1}, "hasPaidInFull": {"type": "boolean", "title": "Has Paid in Full"}, "wasRequiredToPay": {"type": "boolean", "title": "Was Required to Pay"}}}, "TuberculosisTest": {"if": {"properties": {"isRequired": {"const": true}}}, "then": {"if": {"properties": {"hasCertificate": {"const": false}}}, "then": {"required": ["reasonForNoCertificate"], "properties": {"reasonForNoCertificate": {"minLength": 10}}}, "required": ["hasCertificate"]}, "type": "object", "title": "Tuberculosis Test", "required": ["hasLivedInRequiredCountry", "isRequired"], "properties": {"isRequired": {"type": "boolean", "title": "Is Required"}, "hasCertificate": {"type": "boolean", "title": "Has Certificate"}, "reasonForNoCertificate": {"type": "string", "title": "Reason for No Certificate", "maxLength": 2500}, "hasLivedInRequiredCountry": {"type": "boolean", "title": "Has Lived in Required Country"}}}, "UKMedicalHistory": {"if": {"properties": {"hasReceivedTreatment": {"const": true}}}, "then": {"properties": {"treatments": {"minItems": 1}}}, "type": "object", "title": "UK Medical History", "required": ["hasReceivedTreatment"], "properties": {"treatments": {"type": "array", "items": {"$ref": "#/definitions/MedicalTreatment"}, "title": "Treatments"}, "hasReceivedTreatment": {"type": "boolean", "title": "Has Received Treatment"}}}, "FamilyApplication": {"type": "object", "allOf": [{"if": {"properties": {"partnerOrChildrenApplying": {"const": true}}}, "then": {"required": ["membersApplyingWithYou"], "properties": {"membersApplyingWithYou": {"minItems": 1}}}}, {"if": {"properties": {"isJoiningExistingGroup": {"const": true}}}, "then": {"required": ["familyLinkingCode", "leadApplicantName"]}}], "title": "Family Application", "required": ["partnerOrChildrenApplying", "willOthersApply", "isJoiningExistingGroup"], "properties": {"willOthersApply": {"type": "boolean", "title": "Will Others Apply"}, "familyLinkingCode": {"type": "string", "title": "Family Linking Code", "maxLength": 50}, "leadApplicantName": {"type": "string", "title": "Lead Applicant Name", "maxLength": 200}, "isJoiningExistingGroup": {"type": "boolean", "title": "Is Joining Existing Group"}, "membersApplyingWithYou": {"type": "array", "items": {"$ref": "#/definitions/FamilyMember"}, "title": "Members Applying With You"}, "partnerOrChildrenApplying": {"type": "boolean", "title": "Partner or Children Applying"}}}, "IdentityDocuments": {"type": "object", "title": "Identity Documents", "required": ["passport", "biometricResidencePermit", "nationalIdentityCard"], "properties": {"passport": {"$ref": "#/definitions/Passport", "title": "Passport"}, "nationalIdentityCard": {"$ref": "#/definitions/NationalIdentityCard", "title": "National Identity Card"}, "biometricResidencePermit": {"$ref": "#/definitions/BiometricResidencePermit", "title": "Biometric Residence Permit"}}}, "SecurityQuestions": {"type": "object", "title": "Security Questions", "required": ["warCrimes", "terroristActivities"], "properties": {"warCrimes": {"$ref": "#/definitions/SecurityIncidentBase", "title": "War Crimes"}, "terroristActivities": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Activities"}}}, "ApplicationDetails": {"type": "object", "title": "Application Details", "required": ["intendedArrivalDate", "visaLength", "applicationLocation"], "properties": {"visaLength": {"type": "string", "title": "Visa Length", "maxLength": 50, "minLength": 1}, "applicationLocation": {"type": "string", "title": "Application Location", "maxLength": 60, "minLength": 2}, "intendedArrivalDate": {"type": "string", "title": "Intended Arrival Date", "format": "date"}}}, "ContactInformation": {"type": "object", "title": "Contact Information", "required": ["primaryEmail", "hasOtherEmailAddresses", "confirmationEmail", "telephoneNumber", "hasOtherTelephoneNumbers", "telephoneType", "currentAddress", "previousAddressHistory", "interviewLanguage"], "properties": {"primaryEmail": {"type": "string", "title": "Primary Email", "format": "email", "maxLength": 254, "minLength": 5}, "telephoneType": {"type": "string", "title": "Telephone Type", "maxLength": 50, "minLength": 1}, "currentAddress": {"$ref": "#/definitions/CurrentAddress", "title": "Current Address"}, "telephoneNumber": {"type": "string", "title": "Telephone Number", "maxLength": 30, "minLength": 5}, "confirmationEmail": {"type": "string", "title": "Confirmation Email", "format": "email", "maxLength": 254, "minLength": 5}, "interviewLanguage": {"type": "string", "title": "Interview Language", "maxLength": 60, "minLength": 2}, "hasOtherEmailAddresses": {"type": "boolean", "title": "Has Other Email Addresses"}, "previousAddressHistory": {"$ref": "#/definitions/PreviousAddressHistory", "title": "Previous Address History"}, "hasOtherTelephoneNumbers": {"type": "boolean", "title": "Has Other Telephone Numbers"}}}, "ImmigrationAdviser": {"type": "object", "title": "Immigration Adviser", "required": ["hasAdviser"], "properties": {"isUKBased": {"type": "boolean", "title": "Is UK Based"}, "hasAdviser": {"type": "boolean", "title": "Has Adviser"}, "adviserDetails": {"$ref": "#/definitions/AdviserDetails", "title": "Adviser Details"}}}, "ImmigrationHistory": {"type": "object", "title": "Immigration History", "required": ["previousUKVisas", "immigrationBreaches", "detailedImmigrationHistory", "ukImmigrationViolations"], "properties": {"previousUKVisas": {"$ref": "#/definitions/PreviousUKVisas", "title": "Previous UK Visas"}, "immigrationBreaches": {"$ref": "#/definitions/ImmigrationBreaches", "title": "Immigration Breaches"}, "ukImmigrationViolations": {"$ref": "#/definitions/UKImmigrationViolations", "title": "UK Immigration Violations"}, "detailedImmigrationHistory": {"$ref": "#/definitions/DetailedImmigrationHistory", "title": "Detailed Immigration History"}}}, "SponsorshipDetails": {"type": "object", "title": "Sponsorship Details", "required": ["hasCoS", "certificateOfSponsorshipNumber", "sponsorName", "sponsorLicenceNumber", "sponsorAddress", "jobTitle", "socCode", "isSocCodeConfirmed", "isJobOnImmigrationSalaryList", "grossAnnualSalary", "workStartDate", "workEndDate"], "properties": {"hasCoS": {"type": "boolean", "title": "Has Certificate of Sponsorship"}, "socCode": {"type": "string", "title": "SOC Code", "maxLength": 10, "minLength": 4}, "jobTitle": {"type": "string", "title": "Job Title", "maxLength": 150, "minLength": 2}, "sponsorName": {"type": "string", "title": "Sponsor Name", "maxLength": 150, "minLength": 1}, "workEndDate": {"type": "string", "title": "Work End Date", "format": "date"}, "workStartDate": {"type": "string", "title": "Work Start Date", "format": "date"}, "sponsorAddress": {"$ref": "#/definitions/SponsorAddress", "title": "Sponsor Address"}, "grossAnnualSalary": {"type": "number", "title": "Gross Annual Salary", "minimum": 0}, "isSocCodeConfirmed": {"type": "boolean", "title": "Is SOC Code Confirmed"}, "sponsorLicenceNumber": {"type": "string", "title": "Sponsor Licence Number", "maxLength": 50, "minLength": 5}, "isJobOnImmigrationSalaryList": {"type": "boolean", "title": "Is Job on Immigration Salary List"}, "certificateOfSponsorshipNumber": {"type": "string", "title": "Certificate of Sponsorship Number", "maxLength": 50, "minLength": 5}}}, "ImmigrationBreaches": {"type": "object", "title": "Immigration Breaches", "properties": {"refusedVisa": {"$ref": "#/definitions/BreachBase", "title": "Refused Visa"}, "refusedEntry": {"$ref": "#/definitions/BreachBase", "title": "Refused Entry"}, "overstayedVisa": {"$ref": "#/definitions/BreachBase", "title": "Overstayed Visa"}, "deportedOrRemoved": {"$ref": "#/definitions/BreachBase", "title": "Deported or Removed"}, "enteredUKIllegally": {"$ref": "#/definitions/BreachBase", "title": "Entered UK Illegally"}, "breachedVisaConditions": {"$ref": "#/definitions/BreachBase", "title": "Breached Visa Conditions"}}}, "NonUKGovernmentWork": {"$ref": "#/definitions/SecurityIncidentBase"}, "PreviousPartnership": {"type": "object", "title": "Previous Partnership", "required": ["partnerName", "relationshipType", "relationshipStartDate", "relationshipEndDate"], "properties": {"partnerName": {"type": "object", "title": "Partner''s Name", "required": ["firstName", "lastName"], "properties": {"lastName": {"type": "string", "title": "Last Name"}, "firstName": {"type": "string", "title": "First Name"}, "middleName": {"type": "string", "title": "Middle Name"}}}, "reasonForEnding": {"enum": ["divorce", "separation", "death", "mutual_agreement", "other"], "type": "string", "title": "Reason for Ending"}, "relationshipType": {"enum": ["marriage", "civil_partnership", "cohabitation", "long_term_relationship"], "type": "string", "title": "Type of Relationship"}, "legalDocumentation": {"type": "object", "title": "Legal Documentation", "properties": {"divorceDecree": {"type": "boolean", "title": "Divorce Decree Available"}, "deathCertificate": {"type": "boolean", "title": "Death Certificate Available"}, "separationAgreement": {"type": "boolean", "title": "Separation Agreement Available"}}}, "partnerNationality": {"type": "string", "title": "Partner''s Nationality"}, "hasChildrenTogether": {"type": "boolean", "title": "Had Children Together"}, "relationshipEndDate": {"type": "string", "title": "Relationship End Date", "format": "date"}, "relationshipStartDate": {"type": "string", "title": "Relationship Start Date", "format": "date"}, "partnerCurrentLocation": {"type": "string", "title": "Partner''s Current Country of Residence"}}}, "SensitiveEmployment": {"$ref": "#/definitions/BreachBase"}, "CharacterAndSecurity": {"type": "object", "title": "Character & Security", "required": ["criminalHistory", "securityQuestions", "sensitiveEmployment", "detailedSecurityAssessment", "nonUKGovernmentWork", "otherCharacterIssues", "additionalCharacterInformation", "sensitiveOrganisations"], "properties": {"criminalHistory": {"$ref": "#/definitions/CriminalHistory", "title": "Criminal History"}, "securityQuestions": {"$ref": "#/definitions/SecurityQuestions", "title": "Security Questions"}, "nonUKGovernmentWork": {"$ref": "#/definitions/NonUKGovernmentWork", "title": "Non-UK Government Work"}, "sensitiveEmployment": {"$ref": "#/definitions/SensitiveEmployment", "title": "Sensitive Employment"}, "otherCharacterIssues": {"$ref": "#/definitions/OtherCharacterIssues", "title": "Other Character Issues"}, "sensitiveOrganisations": {"$ref": "#/definitions/SensitiveOrganisations", "title": "Sensitive Organisations"}, "detailedSecurityAssessment": {"$ref": "#/definitions/DetailedSecurityAssessment", "title": "Detailed Security Assessment"}, "additionalCharacterInformation": {"$ref": "#/definitions/AdditionalCharacterInformation", "title": "Additional Character Information"}}}, "NationalIdentityCard": {"if": {"properties": {"hasNationalIdCard": {"const": true}}}, "then": {"required": ["idCardNumber", "issuingAuthority", "issueDate", "expiryDate"], "properties": {"idCardNumber": {"minLength": 5}, "issuingAuthority": {"minLength": 2}}}, "type": "object", "title": "National Identity Card", "required": ["hasNationalIdCard"], "properties": {"issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}, "idCardNumber": {"type": "string", "title": "ID Card Number", "maxLength": 50}, "issuingAuthority": {"type": "string", "title": "Issuing Authority", "maxLength": 100}, "hasNationalIdCard": {"type": "boolean", "title": "Has National ID Card"}}}, "OtherCharacterIssues": {"$ref": "#/definitions/BreachBase"}, "SecurityIncidentBase": {"if": {"properties": {"hasBeenInvolved": {"const": true}}}, "then": {"required": ["details"], "properties": {"details": {"minLength": 10}}}, "type": "object", "title": "Security Incident Base", "required": ["hasBeenInvolved"], "properties": {"date": {"type": "string", "title": "Date"}, "country": {"type": "string", "title": "Country", "maxLength": 60}, "details": {"type": "string", "title": "Details", "maxLength": 2500}, "circumstances": {"type": "string", "title": "Circumstances", "maxLength": 2500}, "hasBeenInvolved": {"type": "boolean", "title": "Has Been Involved"}}}, "ImmigrationActionBase": {"if": {"properties": {"hasOccurred": {"const": true}}}, "then": {"required": ["details"], "properties": {"details": {"minLength": 10}}}, "type": "object", "required": ["hasOccurred"], "properties": {"date": {"type": "string", "title": "Date"}, "reason": {"type": "string", "title": "Reason", "maxLength": 500}, "country": {"type": "string", "title": "Country", "maxLength": 60}, "details": {"type": "string", "title": "Details", "maxLength": 2500}, "hasOccurred": {"type": "boolean", "title": "Has Occurred"}}}, "EnglishLanguageAbility": {"type": "object", "title": "English Language Ability", "required": ["methodOfProof"], "properties": {"testDetails": {"$ref": "#/definitions/TestDetails", "title": "Test Details"}, "degreeDetails": {"$ref": "#/definitions/DegreeDetails", "title": "Degree Details"}, "methodOfProof": {"type": "string", "title": "Method of Proof", "minLength": 1}, "exemptionDetails": {"$ref": "#/definitions/ExemptionDetails", "title": "Exemption Details"}}}, "PreviousAddressHistory": {"if": {"properties": {"hasLivedAtOtherAddress": {"const": true}}}, "then": {"properties": {"previousAddresses": {"minItems": 1}}}, "type": "object", "title": "Previous Address History", "required": ["hasLivedAtOtherAddress"], "properties": {"previousAddresses": {"type": "array", "items": {"$ref": "#/definitions/PreviousAddress"}, "title": "Previous Addresses"}, "hasLivedAtOtherAddress": {"type": "boolean", "title": "Has Lived at Other Address"}}}, "SensitiveOrganisations": {"type": "object", "title": "Sensitive Organisations", "required": ["governmentOrganisations", "armedForces", "securityServices", "mediaOrganisations", "judiciary"], "properties": {"judiciary": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Judiciary"}, "armedForces": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Armed Forces"}, "securityServices": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Security Services"}, "mediaOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Media Organisations"}, "governmentOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Government Organisations"}}}, "NationalInsuranceNumber": {"if": {"properties": {"hasNumber": {"const": true}}}, "then": {"required": ["number"], "properties": {"number": {"minLength": 5}}}, "type": "object", "title": "National Insurance Number", "required": ["hasNumber"], "properties": {"number": {"type": "string", "title": "NI Number", "maxLength": 20}, "hasNumber": {"type": "boolean", "title": "Has NI Number"}}}, "UKImmigrationViolations": {"type": "object", "title": "UK Immigration Violations", "properties": {"illegalEntry": {"$ref": "#/definitions/BreachBase", "title": "Illegal Entry"}, "overstayedVisa": {"$ref": "#/definitions/BreachBase", "title": "Overstayed Visa"}, "otherViolations": {"$ref": "#/definitions/BreachBase", "title": "Other Violations"}, "falseInformation": {"$ref": "#/definitions/BreachBase", "title": "False Information"}, "breachedConditions": {"$ref": "#/definitions/BreachBase", "title": "Breached Conditions"}}}, "BiometricResidencePermit": {"if": {"properties": {"hasBRP": {"const": true}}}, "then": {"required": ["brpNumber", "issueDate", "expiryDate"], "properties": {"brpNumber": {"minLength": 5}}}, "type": "object", "title": "Biometric Residence Permit", "required": ["hasBRP"], "properties": {"hasBRP": {"type": "boolean", "title": "Has BRP"}, "brpNumber": {"type": "string", "title": "BRP Number", "maxLength": 50}, "issueDate": {"type": "string", "title": "Issue Date", "format": "date"}, "expiryDate": {"type": "string", "title": "Expiry Date", "format": "date"}}}, "MaintenanceCertification": {"type": "object", "title": "Maintenance Certification", "required": ["isCertifiedByCompany", "isFamilyCertifiedByCompany"], "properties": {"isCertifiedByCompany": {"type": "boolean", "title": "Is Certified by Company"}, "isFamilyCertifiedByCompany": {"type": "boolean", "title": "Is Family Certified by Company"}}}, "DetailedImmigrationHistory": {"type": "object", "title": "Detailed Immigration History", "properties": {"removal": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Removal"}, "deportation": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Deportation"}, "visaRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Visa Refusals"}, "asylumRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Asylum Refusals"}, "borderRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Border Refusals"}, "exclusionOrBan": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Exclusion or Ban"}, "requiredToLeave": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Required to Leave"}, "permissionRefusals": {"$ref": "#/definitions/ImmigrationActionBase", "title": "Permission Refusals"}}}, "DetailedSecurityAssessment": {"type": "object", "title": "Detailed Security Assessment", "required": ["warCrimes", "terroristActivities", "terroristOrganisations", "terroristViews", "extremistOrganisations", "extremistViews"], "properties": {"warCrimes": {"$ref": "#/definitions/SecurityIncidentBase", "title": "War Crimes"}, "extremistViews": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Extremist Views"}, "terroristViews": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Views"}, "terroristActivities": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Activities"}, "extremistOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Extremist Organisations"}, "terroristOrganisations": {"$ref": "#/definitions/SecurityIncidentBase", "title": "Terrorist Organisations"}}}, "StatusInApplicationCountry": {"type": "object", "title": "Status in Application Country", "required": ["permissionType", "statusDetails"], "properties": {"statusDetails": {"type": "string", "title": "Status Details", "maxLength": 255, "minLength": 2}, "permissionType": {"type": "string", "title": "Permission Type", "maxLength": 100, "minLength": 2}}}, "AdditionalCharacterInformation": {"$ref": "#/definitions/BreachBase"}}}'::jsonb, '{}'::text);


DROP TABLE legalcase.prompt_template_parameters;

