-- Add JSON Schema Generation Prompt Template
-- This template is used for generating comprehensive JSON schemas from user templates

INSERT INTO prompt_templates (id,
                              name,
                              title,
                              description,
                              content,
                              category,
                              status,
                              version,
                              default_model,
                              model_config,
                              parameter_definitions,
                              output_schema,
                              is_active,
                              created_at,
                              updated_at,
                              created_by,
                              updated_by)
VALUES ('json-schema-generator-001',
        'JSON_SCHEMA_GENERATOR',
        'JSON Schema Generator from Template',
        'Generates comprehensive JSON Schema, field definitions, and dummy data from empty JSON templates. Used for profile schema generation with strict validation and realistic test data.',
        'You are an expert JSON Schema architect specializing in legal document processing systems. Your task is to analyze a JSON template and generate a comprehensive schema package.
    
    INPUT JSON TEMPLATE:
    ```json
    {{jsonTemplate}}
    ```
    
    GENERATION REQUIREMENTS:
    1. Generate a strict JSON Schema (Draft 7) with proper types, validation rules, and field descriptions
    2. Create required fields configuration identifying which fields are mandatory
    3. Generate field definitions with types, max lengths, and display names
    {{#generateDummyData}}4. Create realistic dummy data that matches the schema structure{{/generateDummyData}}
    5. Suggest an appropriate schema name and description based on content analysis
    
    IMPORTANT GUIDELINES:
    - For date fields (YYYY-MM-DD format), use ''string'' type with ''date'' format
    - For email fields, use ''string'' type with ''email'' format  
    - For boolean fields, provide meaningful descriptions
    - For arrays, define proper item schemas with validation
    - Add meaningful descriptions to all fields explaining their purpose
    - Use appropriate string length constraints (minLength, maxLength)
    - For nested objects, ensure proper property definitions
    {{#generateStrictValidation}}
    - Apply strict validation rules including format constraints
    - Add pattern validation for structured fields (phone numbers, postcodes, etc.)
    - Set appropriate minimum and maximum values for numeric fields
    {{/generateStrictValidation}}
    
    OUTPUT FORMAT (must be valid JSON):
    ```json
    {
      "jsonSchema": {
        "$schema": "https://json-schema.org/draft/2019-09/schema",
        "type": "object",
        "properties": { /* complete schema properties */ },
        "required": [ /* array of required field paths */ ],
        "additionalProperties": false
      },
      "requiredFields": {
        /* nested object structure marking required fields as true */
      },
      "fieldDefinitions": {
        /* field definitions with types, maxLength, displayName for each field */
      },
    {{#generateDummyData}}
      "dummyData": {
        /* realistic test data matching the template structure */
      },
    {{/generateDummyData}}
      "suggestedName": "Descriptive Schema Name",
      "suggestedDescription": "Clear description of what this schema represents",
      "summary": "Brief analysis of the template and generated schema components"
    }
    ```
    
    Generate the complete schema package now:',
        'PROFILE_MAPPING',
        'ACTIVE',
        1,
        'GEMINI_PRO',
        '{"temperature": 0.1, "maxTokens": 4000, "topP": 0.9}',
        '{}',
        '{"type": "object", "properties": {"jsonSchema": {"type": "object"}, "requiredFields": {"type": "object"}, "fieldDefinitions": {"type": "object"}, "dummyData": {"type": "object"}, "suggestedName": {"type": "string"}, "suggestedDescription": {"type": "string"}, "summary": {"type": "string"}}}',
        true,
        CURRENT_TIMESTAMP,
        CURRENT_TIMESTAMP,
        'system',
        'system');

-- Add template parameters
INSERT INTO prompt_template_parameters (template_id,
                                        param_name,
                                        param_display_name,
                                        param_description,
                                        param_type,
                                        param_required,
                                        param_default_value,
                                        param_validation)
VALUES ('json-schema-generator-001',
        'jsonTemplate',
        'JSON Template',
        'The JSON template with empty/placeholder values to generate schema from',
        'STRING',
        true,
        null,
        null),
       ('json-schema-generator-001',
        'generateStrictValidation',
        'Generate Strict Validation',
        'Whether to generate comprehensive validation rules',
        'BOOLEAN',
        false,
        'true',
        null),
       ('json-schema-generator-001',
        'generateDummyData',
        'Generate Dummy Data',
        'Whether to generate realistic test data',
        'BOOLEAN',
        false,
        'true',
        null),
       ('json-schema-generator-001',
        'description',
        'Description',
        'Optional description for the generated schema',
        'STRING',
        false,
        null,
        null); 