-- Replace sample legal rules with real UK visa document validation rules
-- Based on actual legal requirements for UK visa applications

-- First, delete all existing sample rules
DELETE
FROM legal_validation_results
WHERE legal_rule_id IN (SELECT id
                        FROM legal_rules
                        WHERE created_by = 'system');
DELETE
FROM legal_rules
WHERE created_by = 'system';

-- Insert real legal rules for UK visa document validation

-- ==================================================
-- PASSPORT VALIDATION RULES
-- ==================================================

-- Rule 1: Passport Expiry Warning
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440001',
        'Passport Must Not Expire Within 3 Months of Travel',
        'The passport expiry date must be at least 3 months after the applicant''s planned travel date. If the passport expires within 3 months of travel, this creates a risk for visa approval.',
        'DOCUMENT_VALIDITY',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS", "TOURIST"]',
        '{"field_path": "passport.expiryDate", "condition": "must_be_valid_for_months", "value": 3, "reference_date_field": "applicant_planned_travel_date", "issue_code": "PASSPORT_EXPIRY_WARNING"}',
        'UK Home Office',
        'https://www.gov.uk/guidance/passport-rules-for-travel-to-europe',
        '2024-01-01',
        true,
        100,
        '["passport", "validity", "expiry", "travel_date"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 2: Passport Information Inconsistency
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440002',
        'Passport Information Must Match Reference Documents',
        'Personal information on passport (full name, date of birth, nationality) must exactly match the corresponding information in other reference documents such as Certificate of Sponsorship.',
        'DOCUMENT_VALIDITY',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]',
        '{"field_path": "passport", "condition": "cross_reference_check", "reference_documents": ["CertificateOfSponsorship"], "fields_to_check": ["full_name", "date_of_birth", "nationality", "passport_number"], "issue_code": "PASSPORT_INCONSISTENT_DATA"}',
        'UK Home Office',
        'https://www.gov.uk/government/publications/identity-document-validation-technology',
        '2024-01-01',
        true,
        100,
        '["passport", "consistency", "identity", "verification"]',
        CURRENT_TIMESTAMP,
        'system');

-- ==================================================
-- NATIONAL ID CARD VALIDATION RULES
-- ==================================================

-- Rule 3: National ID Card Expired
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440003',
        'National ID Card Must Not Be Expired',
        'The National ID Card expiry date must be after the application submission date. An expired ID card cannot be accepted as valid identification.',
        'DOCUMENT_VALIDITY',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]',
        '{"field_path": "nationalId.expiryDate", "condition": "must_be_after", "reference_date_field": "application_submission_date", "issue_code": "NATIONAL_ID_EXPIRED"}',
        'UK Home Office',
        'https://www.gov.uk/government/publications/identity-document-validation-technology',
        '2024-01-01',
        true,
        95,
        '["national_id", "identity_card", "expiry", "validity"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 4: National ID Information Inconsistency with Passport
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440004',
        'National ID Information Must Match Passport',
        'Personal information on National ID Card (full name, date of birth) must exactly match the corresponding information from the passport, which serves as the primary source for identity verification.',
        'DOCUMENT_VALIDITY',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]',
        '{"field_path": "nationalId", "condition": "cross_reference_check", "reference_documents": ["Passport"], "fields_to_check": ["full_name", "date_of_birth"], "issue_code": "NATIONAL_ID_INCONSISTENT_DATA"}',
        'UK Home Office',
        'https://www.gov.uk/government/publications/identity-document-validation-technology',
        '2024-01-01',
        true,
        95,
        '["national_id", "passport", "consistency", "identity"]',
        CURRENT_TIMESTAMP,
        'system');

-- ==================================================
-- CERTIFICATE OF SPONSORSHIP VALIDATION RULES
-- ==================================================

-- Rule 5: Certificate of Sponsorship Wrong Status
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440005',
        'Certificate of Sponsorship Must Have "Assigned" Status',
        'The Certificate of Sponsorship status must be exactly "Assigned". Other statuses such as "Used" or "Withdrawn" are not acceptable for visa applications.',
        'EMPLOYMENT_REQUIREMENTS',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER"]',
        '{"field_path": "certificateOfSponsorship.status", "condition": "must_equal", "value": "Assigned", "issue_code": "COS_WRONG_STATUS"}',
        'UK Home Office',
        'https://www.gov.uk/government/publications/sponsor-a-skilled-worker',
        '2024-01-01',
        true,
        100,
        '["certificate_of_sponsorship", "cos", "status", "sponsorship"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 6: Certificate of Sponsorship Expired
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440006',
        'Certificate of Sponsorship Must Not Be Expired',
        'The Certificate of Sponsorship is valid for 3 months from the date it is assigned. The application submission date must be within 3 months of the CoS assigned date.',
        'EMPLOYMENT_REQUIREMENTS',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER"]',
        '{"field_path": "certificateOfSponsorship.dateAssigned", "condition": "must_be_within_months", "value": 3, "reference_date_field": "application_submission_date", "issue_code": "COS_EXPIRED"}',
        'UK Home Office',
        'https://www.gov.uk/government/publications/sponsor-a-skilled-worker',
        '2024-01-01',
        true,
        100,
        '["certificate_of_sponsorship", "cos", "validity", "expiry"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 7: Certificate of Sponsorship Information Inconsistency
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440007',
        'Certificate of Sponsorship Personal Details Must Match Passport',
        'Personal details on Certificate of Sponsorship (full name, passport number, date of birth) must exactly match the primary identity data from the passport.',
        'EMPLOYMENT_REQUIREMENTS',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER"]',
        '{"field_path": "certificateOfSponsorship", "condition": "cross_reference_check", "reference_documents": ["Passport"], "fields_to_check": ["full_name", "passport_number", "date_of_birth"], "issue_code": "COS_INCONSISTENT_DATA"}',
        'UK Home Office',
        'https://www.gov.uk/government/publications/sponsor-a-skilled-worker',
        '2024-01-01',
        true,
        100,
        '["certificate_of_sponsorship", "cos", "consistency", "passport"]',
        CURRENT_TIMESTAMP,
        'system');

-- ==================================================
-- ENGLISH LANGUAGE EVIDENCE VALIDATION RULES
-- ==================================================

-- Rule 8: English Language - Nationality Not Listed
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440008',
        'English Language Requirement - Nationality Path',
        'For the nationality path, the applicant must be a national of a majority English-speaking country: Antigua and Barbuda, Australia, The Bahamas, Barbados, Belize, The British Overseas Territories, Canada, Dominica, Grenada, Guyana, Jamaica, Malta, New Zealand, St Kitts and Nevis, St Lucia, St Vincent and the Grenadines, Trinidad and Tobago, United States of America.',
        'LANGUAGE_PROFICIENCY',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY"]',
        '{"field_path": "passport.nationality", "condition": "must_be_in_list", "value": ["Antigua and Barbuda", "Australia", "The Bahamas", "Barbados", "Belize", "The British Overseas Territories", "Canada", "Dominica", "Grenada", "Guyana", "Jamaica", "Malta", "New Zealand", "St Kitts and Nevis", "St Lucia", "St Vincent and the Grenadines", "Trinidad and Tobago", "United States of America"], "issue_code": "ENG_NATIONALITY_NOT_LISTED"}',
        'UK Home Office',
        'https://www.gov.uk/guidance/knowledge-of-english-and-life-in-the-uk',
        '2024-01-01',
        true,
        90,
        '["english_language", "nationality", "proficiency"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 9: English Language Test Expired
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440009',
        'English Language Test Certificate Must Not Be Expired',
        'English Language Test certificates are valid for 2 years. The test date must be within 2 years of the application submission date.',
        'LANGUAGE_PROFICIENCY',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY"]',
        '{"field_path": "englishLanguageTest.testDate", "condition": "must_be_within_years", "value": 2, "reference_date_field": "application_submission_date", "issue_code": "ENG_TEST_EXPIRED"}',
        'UK Home Office',
        'https://www.gov.uk/guidance/knowledge-of-english-and-life-in-the-uk',
        '2024-01-01',
        true,
        95,
        '["english_language", "test", "validity", "expiry"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 10: English Language Test Invalid Provider
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440010',
        'English Language Test Must Be From Approved Provider',
        'English Language Test must be from one of the approved providers: LANGUAGECERT, Pearson, PSI Services (UK) Ltd, IELTS SELT Consortium, Trinity College London.',
        'LANGUAGE_PROFICIENCY',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY"]',
        '{"field_path": "englishLanguageTest.provider", "condition": "must_be_in_list", "value": ["LANGUAGECERT", "Pearson", "PSI Services (UK) Ltd", "IELTS SELT Consortium", "Trinity College London"], "issue_code": "ENG_TEST_PROVIDER_INVALID"}',
        'UK Home Office',
        'https://www.gov.uk/guidance/knowledge-of-english-and-life-in-the-uk',
        '2024-01-01',
        true,
        95,
        '["english_language", "test", "provider", "approved"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 11: English Language Test Score Too Low
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440011',
        'English Language Test Scores Must Meet CEFR B1 Minimum',
        'All four component scores (reading, writing, speaking, listening) must be at least 4.0 to meet the minimum CEFR B1 level requirement.',
        'LANGUAGE_PROFICIENCY',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY"]',
        '{"field_path": "englishLanguageTest.componentScores", "condition": "all_scores_minimum", "value": 4.0, "components": ["reading", "writing", "speaking", "listening"], "issue_code": "ENG_TEST_SCORE_TOO_LOW"}',
        'UK Home Office',
        'https://www.gov.uk/guidance/knowledge-of-english-and-life-in-the-uk',
        '2024-01-01',
        true,
        95,
        '["english_language", "test", "scores", "cefr_b1"]',
        CURRENT_TIMESTAMP,
        'system');

-- ==================================================
-- TUBERCULOSIS TEST CERTIFICATE VALIDATION RULES
-- ==================================================

-- Rule 12: TB Certificate Required But Missing
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440012',
        'TB Certificate Required for High-Risk Countries',
        'A TB test certificate is required if the applicant has been present for 6 months or more in a TB high-risk country, and that period includes any time within the 6 months immediately before the application submission date.',
        'MEDICAL_REQUIREMENTS',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]',
        '{"field_path": "tuberculosisTestCertificate", "condition": "required_for_countries", "high_risk_countries": ["Afghanistan", "Algeria", "Angola", "Armenia", "Azerbaijan", "Bangladesh", "Belarus", "Benin", "Bhutan", "Bolivia", "Botswana", "Brunei Darussalam", "Burkina Faso", "Burma", "Burundi", "Cambodia", "Cape Verde", "Central African Republic", "Chad", "Cameroon", "China", "Congo", "Congo Democratic Republic", "Côte d''Ivoire", "Democratic People''s Republic of Korea", "Djibouti", "Dominican Republic", "Ecuador", "Equatorial Guinea", "Eritrea", "Ethiopia", "Gabon", "Gambia", "Georgia", "Ghana", "Guatemala", "Guinea", "Guinea Bissau", "Guyana", "Haiti", "Hong Kong or Macau", "India", "Indonesia", "Iraq", "Kazakhstan", "Kenya", "Kiribati", "Korea", "Kyrgyzstan", "Laos", "Lesotho", "Liberia", "Madagascar", "Malawi", "Malaysia", "Mali", "Marshall Islands", "Mauritania", "Micronesia", "Moldova", "Mongolia", "Morocco", "Mozambique", "Namibia", "Nepal", "Niger", "Nigeria", "Pakistan", "Palau", "Papua New Guinea", "Panama", "Paraguay", "Peru", "Philippines", "Russian Federation", "Rwanda", "Sao Tome and Principe", "Senegal", "Sierra Leone", "Solomon Islands", "Somalia", "South Africa", "South Sudan", "Sri Lanka", "Sudan", "Suriname", "Swaziland", "Tajikistan", "Tanzania", "Thailand", "Timor Leste", "Togo", "Turkmenistan", "Tuvalu", "Uganda", "Ukraine", "Uzbekistan", "Vanuatu", "Vietnam", "Zambia", "Zimbabwe"], "residence_period_months": 6, "recent_period_months": 6, "issue_code": "TB_CERTIFICATE_REQUIRED_BUT_MISSING"}',
        'UK Home Office',
        'https://www.gov.uk/tb-test-visa',
        '2024-01-01',
        true,
        100,
        '["tuberculosis", "tb", "medical", "certificate", "high_risk"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 13: TB Certificate Expired
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440013',
        'TB Certificate Must Not Be Expired',
        'TB test certificates are valid for 6 months. The application submission date must be within 6 months of the certificate test date.',
        'MEDICAL_REQUIREMENTS',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]',
        '{"field_path": "tuberculosisTestCertificate.testDate", "condition": "must_be_within_months", "value": 6, "reference_date_field": "application_submission_date", "issue_code": "TB_CERTIFICATE_EXPIRED"}',
        'UK Home Office',
        'https://www.gov.uk/tb-test-visa',
        '2024-01-01',
        true,
        95,
        '["tuberculosis", "tb", "validity", "expiry"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 14: TB Certificate Not from Approved Clinic
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440014',
        'TB Certificate Must Be From UKVI-Approved Clinic',
        'The TB test must be from a UKVI-approved clinic. The certificate must contain the text "Home Office" or "UKVI" to indicate it is from an approved clinic.',
        'MEDICAL_REQUIREMENTS',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]',
        '{"field_path": "tuberculosisTestCertificate.documentText", "condition": "must_contain_text", "value": ["Home Office", "UKVI"], "issue_code": "TB_CLINIC_UNAPPROVED"}',
        'UK Home Office',
        'https://www.gov.uk/tb-test-visa',
        '2024-01-01',
        true,
        95,
        '["tuberculosis", "tb", "clinic", "approved", "ukvi"]',
        CURRENT_TIMESTAMP,
        'system');

-- ==================================================
-- CRIMINAL RECORD CERTIFICATE VALIDATION RULES
-- ==================================================

-- Rule 15: Criminal Record Certificate Required But Missing
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440015',
        'Criminal Record Certificate Required for Specific Jobs',
        'Criminal Record Certificate is required for applicants in specific SOC codes including healthcare, education, and other regulated professions.',
        'CHARACTER_REQUIREMENTS',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER"]',
        '{"field_path": "criminalRecordCertificate", "condition": "required_for_soc_codes", "required_soc_codes": ["1171", "1172", "1231", "1232", "1233", "2211", "2212", "2221", "2222", "2223", "2224", "2225", "2226", "2229", "2231", "2232", "2233", "2234", "2235", "2236", "2237", "2251", "2252", "2253", "2254", "2255", "2256", "2259", "2312", "2313", "2314", "2315", "2316", "2317", "2319", "2321", "2322", "2323", "2324", "2329", "2461", "2462", "2464", "2469", "3211", "3212", "3213", "3214", "3219", "3221", "3222", "3223", "3224", "3229", "3231", "3232", "3433", "3571", "6111", "6112", "6113", "6114", "6117", "6131", "6133", "6134", "6135", "6136"], "issue_code": "CRC_REQUIRED_BUT_MISSING"}',
        'UK Home Office',
        'https://www.gov.uk/government/publications/criminal-record-checks-for-overseas-applicants',
        '2024-01-01',
        true,
        100,
        '["criminal_record", "character", "certificate", "soc_code"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 16: Criminal Record Certificate Incomplete Coverage
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440016',
        'Criminal Record Certificate Must Cover All Required Countries',
        'A certificate must be provided for every country the applicant has lived in for 12 months or more (while over the age of 18) in the last 10 years.',
        'CHARACTER_REQUIREMENTS',
        'CRITICAL',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY"]',
        '{"field_path": "criminalRecordCertificate.countries", "condition": "must_cover_residence_countries", "minimum_residence_months": 12, "minimum_age": 18, "coverage_period_years": 10, "issue_code": "CRC_INCOMPLETE_COVERAGE"}',
        'UK Home Office',
        'https://www.gov.uk/government/publications/criminal-record-checks-for-overseas-applicants',
        '2024-01-01',
        true,
        100,
        '["criminal_record", "coverage", "residence", "countries"]',
        CURRENT_TIMESTAMP,
        'system');

-- Rule 17: Criminal Record Certificate Adverse Record Found
INSERT INTO legal_rules (id, rule_title, rule_description, category, severity,
                         applicable_countries, applicable_visa_types, validation_condition,
                         source_authority, source_reference, effective_date, is_active,
                         priority_weight, tags, created_at, created_by)
VALUES ('710e8400-e29b-41d4-a716-446655440017',
        'Criminal Record Certificate Adverse Record Detection',
        'Scan the full text of criminal record certificates for keywords related to criminal activity that require human review.',
        'CHARACTER_REQUIREMENTS',
        'WARNING',
        '["GB"]',
        '["SKILLED_WORKER", "STUDENT", "FAMILY", "BUSINESS"]',
        '{"field_path": "criminalRecordCertificate.documentText", "condition": "scan_for_keywords", "keywords": ["conviction", "arrest", "charge", "offense", "guilty", "sentence", "record", "adverse", "felony", "misdemeanor"], "action": "flag_for_human_review", "issue_code": "CRC_ADVERSE_RECORD_FOUND"}',
        'UK Home Office',
        'https://www.gov.uk/government/publications/criminal-record-checks-for-overseas-applicants',
        '2024-01-01',
        true,
        90,
        '["criminal_record", "adverse", "review", "keywords"]',
        CURRENT_TIMESTAMP,
        'system');

-- Add metadata and comments
UPDATE legal_rules
SET metadata = jsonb_build_object(
        'document_type', 'real_uk_visa_rules',
        'source_document', 'UK Visa Document Analyst AI Role',
        'extraction_date', '2024-12-19',
        'rule_complexity', 'high',
        'automation_level', 'full'
               )
WHERE created_by = 'system'
  AND created_at >= CURRENT_TIMESTAMP - INTERVAL '1 minute';

-- Create indexes for the new rules (if not already existing)
CREATE INDEX IF NOT EXISTS idx_legal_rules_real_validation ON legal_rules USING GIN (validation_condition);
CREATE INDEX IF NOT EXISTS idx_legal_rules_issue_codes ON legal_rules ((validation_condition->>'issue_code'));

-- Add final comment
COMMENT ON TABLE legal_rules IS 'Updated with real UK visa document validation rules from official Home Office guidance'; 