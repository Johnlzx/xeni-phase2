-- Update JSON Schema Generator Template to support conditional logic and Handlebars syntax
-- This migration updates the JSON_SCHEMA_GENERATOR template with enhanced conditional dependencies

UPDATE prompt_templates
SET content     = 'You are an expert JSON Schema architect specializing in legal document processing systems. Your task is to analyze a JSON template and generate a comprehensive schema package with conditional validation support.

INPUT JSON TEMPLATE:
```json
{{jsonTemplate}}
```

GENERATION REQUIREMENTS:
1. Generate a JSON Schema (Draft 7) with proper types and conditional dependencies
2. Suggest an appropriate schema name based on content analysis
3. **Automatically detect and implement conditional field dependencies**

CONDITIONAL LOGIC DETECTION:
- Identify boolean fields that control other field requirements
- Common patterns to detect:
  * Criminal history fields (hasConvictions, hasDrivingOffences, etc.) → details field
  * Marital status (married) → spouse information fields
  * Employment status (employed, self-employed) → employer/job details
  * Has children (true) → children details
  * Education level (university) → degree details
- Generate if-then-else conditions for these dependencies

SIMPLIFICATION RULES:
1. All field types: ''string'' for text, ''boolean'' for flags, ''object'' for nested structures
2. No description fields in schema
3. No validation rules (minLength, maxLength, pattern, format, etc.)
4. Need nested property definitions for objects using reference
5. Minimal required array: just field names
6. **Apply conditional requirements using if-then-else patterns**

CONDITIONAL SCHEMA PATTERNS:
```json
// Example for criminal history
"if": {
  "anyOf": [
    { "properties": { "hasConvictions": { "const": true } } },
    { "properties": { "hasDrivingOffences": { "const": true } } }
  ]
},
"then": {
  "required": ["details"]
},
"else": {
  "not": { "required": ["details"] }
}

// Example for marital status
"if": {
  "properties": { "maritalStatus": { "const": "married" } }
},
"then": {
  "properties": {
    "spouse": { "required": ["givenName", "familyName"] }
  }
}
```

{{#if generateDummyData}}
DUMMY DATA REQUIREMENTS:
- Generate realistic test data that matches the JSON template structure exactly
- Include multiple scenarios: both conditional requirements met and not met
- Use realistic values (proper names, addresses, dates, etc.)
- Ensure all boolean flags have meaningful true/false combinations
- Create data that demonstrates conditional logic (e.g., hasConvictions: true with details filled)
- For criminal history: Include both scenarios (hasConvictions: true with details, hasConvictions: false without details)
- For marital status: Include married with spouse details and single without spouse details
- For employment: Include employed with job details and unemployed without job details
{{/if}}

{{#if description}}
ADDITIONAL CONTEXT:
{{description}}
{{/if}}

OUTPUT FORMAT (must be valid JSON):
```json
{
  "jsonSchema": {
    "$schema": "https://json-schema.org/draft/2019-09/schema",
    "type": "object",
    "properties": { 
      /* complete schema properties with conditional logic */
    },
    "required": [ /* array of required field paths */ ],
    "definitions": { /* reusable schema components */ }
  },
{{#if generateDummyData}}
  "dummyData": {
    /* realistic test data matching the template structure with conditional scenarios */
  },
{{/if}}
  "suggestedName": "Descriptive Schema Name",
  "suggestedDescription": "Clear description of what this schema represents including conditional dependencies",
  "summary": "Brief analysis of the template, generated schema components, and implemented conditional logic patterns"
}
```

CONDITIONAL LOGIC PRIORITIES:
1. **Criminal/Character fields**: Any boolean flag controlling a "details" field
2. **Family fields**: Marital status controlling spouse information  
3. **Employment fields**: Employment status controlling job details
4. **Education fields**: Education level controlling degree information
5. **Travel fields**: Travel history controlling trip details

{{#if generateDummyData}}
IMPORTANT: Always generate the dummyData section when this flag is true. Include realistic sample data that demonstrates both scenarios where conditional requirements are triggered and where they are not.
{{/if}}

Generate the complete schema package with intelligent conditional dependencies now:',
    description = 'Generates comprehensive JSON Schema with conditional validation support from JSON templates. Enhanced with automatic conditional dependency detection for legal document processing systems.',
    updated_at  = CURRENT_TIMESTAMP,
    updated_by  = 'system'
WHERE name = 'JSON_SCHEMA_GENERATOR';

-- Update parameter descriptions to reflect new capabilities
UPDATE prompt_template_parameters
SET param_description = 'Whether to generate realistic test data with conditional scenarios'
WHERE template_id = 'json-schema-generator-001'
  AND param_name = 'generateDummyData';

UPDATE prompt_template_parameters
SET param_description = 'Optional description providing context for conditional logic detection'
WHERE template_id = 'json-schema-generator-001'
  AND param_name = 'description';

-- Remove the generateStrictValidation parameter as it's no longer needed
DELETE
FROM prompt_template_parameters
WHERE template_id = 'json-schema-generator-001'
  AND param_name = 'generateStrictValidation'; 