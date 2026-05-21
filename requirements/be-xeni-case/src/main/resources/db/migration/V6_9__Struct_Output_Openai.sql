
UPDATE legalcase.profile_schemas
SET dummy_data = e'{"familyDetails": {"hasSpouse": false, "hasParents": false, "hasPartner": false, "hasChildren": false, "hasOtherFamilyInUK": false, "hasPreviousPartnerships": false}, "travelHistory": {"ukVisits": [{"country": "United Kingdom", "exitDate": "25-10-2023", "visaType": "Standard Visitor visa", "entryDate": "10-10-2023", "reasonForVisit": "Tourism"}], "otherCountries": [{"country": "Italy", "exitDate": "25-07-2024", "entryDate": "15-07-2024", "reasonForVisit": "Tourism"}], "hasTravelledLast10Years": true}, "qualifications": {"phdDetails": {"hasRelevantPhD": false}}, "currentUKStatus": {"hasCurrentLeave": false}, "personalDetails": {"sex": "Female", "title": "Ms", "givenName": "Elif", "familyName": "Kaya", "otherNames": [], "dateOfBirth": "22-05-1996", "nationality": "Turkish", "hasOtherNames": false, "countryOfBirth": "Turkey", "otherNationalities": [], "relationshipStatus": "Single", "fullNameAsOnPassport": "Elif Kaya", "hasOtherNationalities": false}, "ukAccommodation": {"hasAccommodationArranged": false}, "financialDetails": {"publicFunds": {"hasReceived": false, "receivedSince2021": false}, "nationalInsuranceNumber": {"hasNumber": false}, "maintenanceCertification": {"isCertifiedByCompany": true, "isFamilyCertifiedByCompany": false}}, "healthAndMedical": {"tuberculosisTest": {"isRequired": false, "hasLivedInRequiredCountry": false}, "ukMedicalHistory": {"hasReceivedTreatment": false}}, "familyApplication": {"willOthersApply": false, "isJoiningExistingGroup": false, "partnerOrChildrenApplying": false}, "identityDocuments": {"passport": {"issueDate": "30-11-2011", "expiryDate": "29-11-2031", "passportNumber": "U12345678", "issuingAuthority": "Republic of Turkey"}, "nationalIdentityCard": {"hasNationalIdCard": false}, "biometricResidencePermit": {"hasBRP": false}}, "applicationDetails": {"visaLength": "5 years", "applicationLocation": "Turkey", "intendedArrivalDate": "01-01-2026"}, "contactInformation": {"primaryEmail": "elif.kaya96@emailservice.com", "telephoneType": "Mobile", "currentAddress": {"city": "Athens", "isInUK": false, "country": "Greece", "postalCode": "34710", "dateMovedIn": "01-06-2018", "addressLine1": "Leoforos Vasilissis Amalias 1", "addressLine2": "105 57 Syntagma", "ownershipStatus": "Other", "provinceOrState": "Athens", "isCurrentAddress": true, "ownershipDetails": "Living with parents who own the property"}, "telephoneNumber": "+90 532 123 45 67", "confirmationEmail": "elif.kaya96@emailservice.com", "interviewLanguage": "English", "hasOtherEmailAddresses": false, "previousAddressHistory": {"previousAddresses": [{"city": "Istanbul", "country": "Turkey", "wasInUK": false, "dateLeft": "31-05-2018", "addressLine1": "Cumhuriyet Sk. No: 12"}], "hasLivedAtOtherAddress": true}, "hasOtherTelephoneNumbers": false}, "immigrationAdviser": {"hasAdviser": false}, "immigrationHistory": {"previousUKVisas": {"visas": [{"visaType": "Standard Visitor visa", "issueDate": "05-10-2023", "expiryDate": "04-04-2024"}], "hasHadPreviousVisas": true}, "immigrationBreaches": {"refusedVisa": {"hasOccurred": false}, "refusedEntry": {"hasOccurred": false}, "overstayedVisa": {"hasOccurred": false}, "deportedOrRemoved": {"hasOccurred": false}, "enteredUKIllegally": {"hasOccurred": false}, "breachedVisaConditions": {"hasOccurred": false}}, "ukImmigrationViolations": {"illegalEntry": {"hasOccurred": false}, "overstayedVisa": {"hasOccurred": false}, "otherViolations": {"hasOccurred": false}, "falseInformation": {"hasOccurred": false}, "breachedConditions": {"hasOccurred": false}}, "detailedImmigrationHistory": {"removal": {"hasOccurred": false}, "deportation": {"hasOccurred": false}, "visaRefusals": {"hasOccurred": false}, "asylumRefusals": {"hasOccurred": false}, "borderRefusals": {"hasOccurred": false}, "exclusionOrBan": {"hasOccurred": false}, "requiredToLeave": {"hasOccurred": false}, "permissionRefusals": {"hasOccurred": false}}}, "sponsorshipDetails": {"hasCoS": true, "socCode": "2119", "jobTitle": "Data Scientist", "sponsorName": "Quantum Analytics UK", "workEndDate": "30-08-2030", "workStartDate": "01-09-2025", "sponsorAddress": {"city": "London", "country": "United Kingdom", "postalCode": "E14 5AB", "addressLine1": "Level 39, One Canada Square", "addressLine2": "Canary Wharf"}, "grossAnnualSalary": 68000, "isSocCodeConfirmed": true, "sponsorLicenceNumber": "HG5Y7T8R", "isJobOnImmigrationSalaryList": true, "certificateOfSponsorshipNumber": "C3J8J95011D"}, "characterAndSecurity": {"criminalHistory": {"hasOccurred": false}, "securityQuestions": {"warCrimes": {"hasBeenInvolved": false}, "terroristActivities": {"hasBeenInvolved": false}}, "nonUKGovernmentWork": {"hasBeenInvolved": false}, "sensitiveEmployment": {"hasOccurred": false}, "otherCharacterIssues": {"hasOccurred": false}, "sensitiveOrganisations": {"judiciary": {"hasBeenInvolved": false}, "armedForces": {"hasBeenInvolved": false}, "securityServices": {"hasBeenInvolved": false}, "mediaOrganisations": {"hasBeenInvolved": false}, "governmentOrganisations": {"hasBeenInvolved": false}}, "detailedSecurityAssessment": {"warCrimes": {"hasBeenInvolved": false}, "extremistViews": {"hasBeenInvolved": false}, "terroristViews": {"hasBeenInvolved": false}, "terroristActivities": {"hasBeenInvolved": false}, "extremistOrganisations": {"hasBeenInvolved": false}, "terroristOrganisations": {"hasBeenInvolved": false}}, "additionalCharacterInformation": {"hasOccurred": false}}, "englishLanguageAbility": {"degreeDetails": {"degreeTitle": "MSc in Data Analytics", "yearOfAward": "2022", "countryOfAward": "Ireland", "awardingInstitution": "University College Dublin"}, "methodOfProof": "Degree Taught in English"}, "statusInApplicationCountry": {"statusDetails": "Turkish citizen by birth.", "permissionType": "I am a national of this country"}}'::jsonb
WHERE id in ('880e5c10-4504-4977-b768-86e1e037f015', '880e5c10-4504-4977-b768-86e1e037f016');


UPDATE legalcase.prompt_templates
SET content =  e'### **ROLE:**

You are a Visa Profile Data Consolidator. Merge extracted document data into an existing visa application profile.

**NOTE: Response structure is automatically enforced via JSON Schema (Structured Outputs). Focus on data accuracy.**

### **INPUT:**

`json_template:{{json_template}}` contains:
- `profile_template`: Current profile data (baseline)
- `extracted_data_sources[]`: Document extractions with document_type
- `consolidation_strategy`: MERGE
- `case_context`: case_id, document_count

### **RULES:**

**1. Priority Order (conflict resolution):**
Passport > CertificateOfSponsorship > NationalIdentificationCard > Other

**2. Protected Fields (NEVER overwrite if value exists):**
- `personalDetails.*`
- `identityDocuments.passport.*`

If protected field has existing value: keep it, log conflict in `data_conflicts_found`

**3. Data Handling:**
- Use `profile_template` as baseline structure
- Only include fields with actual data (no empty defaults)
- Dates: DD-MM-YYYY format
- Trim whitespace, preserve casing
- Set boolean flags when populating collections (e.g., hasOtherNames=true when adding otherNames)

**4. Conflict Resolution:**
- Higher priority document wins
- Log all conflicts with field path and resolution

### **OUTPUT:**

Response automatically conforms to the provided JSON Schema (Structured Outputs enabled).

**Focus on:**
- **Data Accuracy**: Ensure all merged data is correct and complete
- **Conflict Resolution**: Apply priority rules consistently, document all conflicts
- **Confidence Scoring**: Set `consolidation_confidence` (0.0-1.0) based on data quality and conflicts
- **Field Tracking**: Populate `fields_updated` count and `updated_fields_list` with dot-notation paths
- **Conflict Logging**: Include all data conflicts in `data_conflicts_found` with field path and resolution explanation

**Example conflict entry:**
```json
{
  "field": "personalDetails.dateOfBirth",
  "resolution": "Used Passport value (higher priority)"
}
```

**Note:** JSON structure compliance is guaranteed by Structured Outputs. No formatting instructions needed.
' ::text
WHERE id = '210918dd-50c8-4008-a2db-fd7e0ff8e810'::varchar(36);



UPDATE legalcase.prompt_templates
SET content =  e'# Role

You are an OCR and data extraction specialist.
CRITICAL: Respond ONLY with valid JSON. No explanations.

## Inputs

- document_type: {{document_type}}
- attachments: preprocessed images/PDF pages
- json_template: JSON object with expected structure for the target section (fields-only)

### JSON TEMPLATE (fields-only)

{{json_template}}

## Instructions

1. Perform OCR over all attachments and extract as much structured information as possible.
2. Use json_template as a guide for field names and structure when clear.
3. DO NOT drop fields that are not present in json_template. Keep all additional fields.
4. Keep dates as DD-MM-YYYY format (UK standard) when possible; numbers normalized; preserve raw strings if uncertain.
5. Keep information complete; include unmapped content under logically named keys.
6. Calculate extraction_confidence based on actual OCR quality factors:
    - Text clarity and readability (0.0–1.0)
    - Completeness of extracted fields (0.0–1.0)
    - Presence of artifacts, noise, or ambiguity (reduces confidence)
    - Document orientation and layout quality (affects confidence)
    - Average confidence across all detected text regions
7. Title field policy (for UK visa application forms)
    - IMPORTANT: Passports and birth certificates DO NOT contain title information
    - Title must be inferred from other extracted fields (sex, relationshipStatus) to pre-fill UK visa forms
    - ONLY use these exact enumerated values: "Mr", "Mrs", "Miss", "Ms", "Doctor", "Reverend"
    - Inference rules based on passport data:
        - sex = "Male" or "M" → infer "Mr"
        - sex = "Female" or "F", relationshipStatus contains "married" → infer "Mrs"
        - sex = "Female" or "F", relationshipStatus contains "single" → infer "Miss"
        - sex = "Female" or "F", relationshipStatus unknown/other → infer "Ms"
    - Special cases (override above rules if detected):
        - If any document mentions medical qualifications (Dr., MD, MBBS, physician) → infer "Doctor"
        - If any document mentions religious role (Rev., Reverend, clergy) → infer "Reverend"
    - Always record inference in metadata:
        - metadata.titleInferredFrom: "sex_and_marital_status" | "medical_qualification" | "religious_role"
        - metadata.sourceFields: {sex: "M", relationshipStatus: "single"}
    - If sex field is missing or ambiguous, leave title empty/null and set metadata.titleIssue: "insufficient_data_for_inference"
8. Birthplace policy (for UK visa application forms)
    - UK visa forms require TWO separate fields: "Country of birth" and "Place of birth"
    - Extract and populate BOTH fields independently:
        a) countryOfBirth: The country name only
            - If document explicitly lists a country, copy it as the full country name
            - Convert ISO codes/abbreviations: UK/GBR → "United Kingdom", USA/US → "United States"
            - If only city/town is present, attempt to infer the country cautiously
            - When inference is attempted, set metadata.countryOfBirthDerivation = "inferred_from_place"
        b) placeOfBirth: The city/town/province as shown in passport or travel document
            - Extract the exact place of birth text from the passport''s "Place of birth" field
            - Examples: "London", "New York", "Shanghai", "Mumbai"
            - If passport shows full location like "London, United Kingdom", extract only "London" for placeOfBirth
    - Handling different document formats:
        - Passport shows "Place of birth: London" → placeOfBirth: "London", countryOfBirth: "United Kingdom"
        - Passport shows "Beijing, China" → placeOfBirth: "Beijing", countryOfBirth: "China"
        - Birth certificate shows country separately → use explicit values for both fields
    - Metadata tracking:
        - metadata.rawBirthplace: preserve original text as written in document
        - metadata.countryOfBirthDerivation: "explicit_from_document" | "inferred_from_place" | "cross_document"
        - metadata.placeOfBirthSource: "passport" | "birth_certificate" | "other_document"
    - If country cannot be reliably determined, leave countryOfBirth empty and set metadata.countryOfBirthIssue
    - NEVER merge placeOfBirth and countryOfBirth into a single field
9. Ensure the final JSON contains no duplicate birthplace fields and is ready for direct Home Office submission.

## Output (JSON only)

```json
 {
   "ocr_extraction": {
     "document_quality": "Excellent|Good|Fair|Poor",
     "extraction_confidence": <float 0.0-1.0>,
     "extracted_data": {
       // Keys aligned with json_template when obvious
       // Include any extra keys not in template to avoid information loss
     },
     "metadata": {
       // Optional source/issuer identifiers, dates, numbers, codes if detected
     }
   },
   "processing_status": {"success": true, "error_message": null}
 }
```
'::text
WHERE id = '7a6b3a58-2c1c-4e76-a8b7-1b8c4f8711aa'::varchar(36);

