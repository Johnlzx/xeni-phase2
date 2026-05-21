-- Migration: Migrate deleted DocumentType values to valid types
-- Background: DocumentType enum was cleaned up, removing unused types.
-- This migration maps old values to appropriate new values to prevent enum parsing errors.

-- ============================================================
-- Mapping Strategy:
-- ============================================================
-- BUILDING_SOCIETY_STATEMENT → BANK_STATEMENT (same category: FINANCIAL)
-- ECCTIS_STATEMENT → ENGLISH_LANGUAGE_CERTIFICATE (same category: ENGLISH_LANGUAGE)
-- ATAS_CERTIFICATE → ADDITIONAL_DOCUMENT (no direct match in VISA_SPECIFIC)
-- LOCAL_AUTHORITY_LETTER → LANDLORD_LETTER (same category: ACCOMMODATION)
-- REFEREE_STATEMENT → ADDITIONAL_DOCUMENT (SUPPORTING category removed)
-- CHARACTER_REFERENCE_LETTER → ADDITIONAL_DOCUMENT (SUPPORTING category removed)
-- PARENTAL_CONSENT_LETTER → ADDITIONAL_DOCUMENT (SUPPORTING category removed)
-- CONFERENCE_INVITATION → INVITATION_LETTER (same category: VISITOR)
-- WET_LEASE_LETTER → ADDITIONAL_DOCUMENT (no direct match in VISITOR)
-- ORGAN_DONOR_LETTER → ADDITIONAL_DOCUMENT (no direct match in VISITOR)
-- All INTAKE_FORM types → ADDITIONAL_DOCUMENT (INTAKE_FORM category still exists but types removed)
-- ============================================================

-- 1. Migrate case_documents table
UPDATE legalcase.case_documents
SET document_type = 'BANK_STATEMENT'
WHERE document_type = 'BUILDING_SOCIETY_STATEMENT';

UPDATE legalcase.case_documents
SET document_type = 'ENGLISH_LANGUAGE_CERTIFICATE'
WHERE document_type = 'ECCTIS_STATEMENT';

UPDATE legalcase.case_documents
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type = 'ATAS_CERTIFICATE';

UPDATE legalcase.case_documents
SET document_type = 'LANDLORD_LETTER'
WHERE document_type = 'LOCAL_AUTHORITY_LETTER';

UPDATE legalcase.case_documents
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type = 'REFEREE_STATEMENT';

UPDATE legalcase.case_documents
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type = 'CHARACTER_REFERENCE_LETTER';

UPDATE legalcase.case_documents
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type = 'PARENTAL_CONSENT_LETTER';

UPDATE legalcase.case_documents
SET document_type = 'INVITATION_LETTER'
WHERE document_type = 'CONFERENCE_INVITATION';

UPDATE legalcase.case_documents
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type = 'WET_LEASE_LETTER';

UPDATE legalcase.case_documents
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type = 'ORGAN_DONOR_LETTER';

-- Migrate all INTAKE_FORM types to ADDITIONAL_DOCUMENT
UPDATE legalcase.case_documents
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type IN (
    'CLIENT_QUESTIONNAIRE',
    'PERSONAL_DETAILS_FORM',
    'IMMIGRATION_HISTORY_FORM',
    'TRAVEL_HISTORY',
    'FAMILY_DETAILS_FORM',
    'EMPLOYMENT_HISTORY_FORM',
    'FINANCIAL_DETAILS_FORM',
    'ACCOMMODATION_DETAILS_FORM',
    'RELATIONSHIP_QUESTIONNAIRE',
    'SPONSOR_DETAILS_FORM',
    'DEPENDANT_DETAILS_FORM'
);

-- 2. Migrate document_pages table (detected_document_type column)
UPDATE legalcase.document_pages
SET detected_document_type = 'BANK_STATEMENT'
WHERE detected_document_type = 'BUILDING_SOCIETY_STATEMENT';

UPDATE legalcase.document_pages
SET detected_document_type = 'ENGLISH_LANGUAGE_CERTIFICATE'
WHERE detected_document_type = 'ECCTIS_STATEMENT';

UPDATE legalcase.document_pages
SET detected_document_type = 'ADDITIONAL_DOCUMENT'
WHERE detected_document_type = 'ATAS_CERTIFICATE';

UPDATE legalcase.document_pages
SET detected_document_type = 'LANDLORD_LETTER'
WHERE detected_document_type = 'LOCAL_AUTHORITY_LETTER';

UPDATE legalcase.document_pages
SET detected_document_type = 'ADDITIONAL_DOCUMENT'
WHERE detected_document_type = 'REFEREE_STATEMENT';

UPDATE legalcase.document_pages
SET detected_document_type = 'ADDITIONAL_DOCUMENT'
WHERE detected_document_type = 'CHARACTER_REFERENCE_LETTER';

UPDATE legalcase.document_pages
SET detected_document_type = 'ADDITIONAL_DOCUMENT'
WHERE detected_document_type = 'PARENTAL_CONSENT_LETTER';

UPDATE legalcase.document_pages
SET detected_document_type = 'INVITATION_LETTER'
WHERE detected_document_type = 'CONFERENCE_INVITATION';

UPDATE legalcase.document_pages
SET detected_document_type = 'ADDITIONAL_DOCUMENT'
WHERE detected_document_type = 'WET_LEASE_LETTER';

UPDATE legalcase.document_pages
SET detected_document_type = 'ADDITIONAL_DOCUMENT'
WHERE detected_document_type = 'ORGAN_DONOR_LETTER';

-- Migrate all INTAKE_FORM types to ADDITIONAL_DOCUMENT
UPDATE legalcase.document_pages
SET detected_document_type = 'ADDITIONAL_DOCUMENT'
WHERE detected_document_type IN (
    'CLIENT_QUESTIONNAIRE',
    'PERSONAL_DETAILS_FORM',
    'IMMIGRATION_HISTORY_FORM',
    'TRAVEL_HISTORY',
    'FAMILY_DETAILS_FORM',
    'EMPLOYMENT_HISTORY_FORM',
    'FINANCIAL_DETAILS_FORM',
    'ACCOMMODATION_DETAILS_FORM',
    'RELATIONSHIP_QUESTIONNAIRE',
    'SPONSOR_DETAILS_FORM',
    'DEPENDANT_DETAILS_FORM'
);

-- 3. Migrate conversation_message_issues table (if any data exists)
UPDATE legalcase.conversation_message_issues
SET document_type = 'BANK_STATEMENT'
WHERE document_type = 'BUILDING_SOCIETY_STATEMENT';

UPDATE legalcase.conversation_message_issues
SET document_type = 'ENGLISH_LANGUAGE_CERTIFICATE'
WHERE document_type = 'ECCTIS_STATEMENT';

UPDATE legalcase.conversation_message_issues
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type = 'ATAS_CERTIFICATE';

UPDATE legalcase.conversation_message_issues
SET document_type = 'LANDLORD_LETTER'
WHERE document_type = 'LOCAL_AUTHORITY_LETTER';

UPDATE legalcase.conversation_message_issues
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type IN (
    'REFEREE_STATEMENT',
    'CHARACTER_REFERENCE_LETTER',
    'PARENTAL_CONSENT_LETTER',
    'WET_LEASE_LETTER',
    'ORGAN_DONOR_LETTER'
);

UPDATE legalcase.conversation_message_issues
SET document_type = 'INVITATION_LETTER'
WHERE document_type = 'CONFERENCE_INVITATION';

UPDATE legalcase.conversation_message_issues
SET document_type = 'ADDITIONAL_DOCUMENT'
WHERE document_type IN (
    'CLIENT_QUESTIONNAIRE',
    'PERSONAL_DETAILS_FORM',
    'IMMIGRATION_HISTORY_FORM',
    'TRAVEL_HISTORY',
    'FAMILY_DETAILS_FORM',
    'EMPLOYMENT_HISTORY_FORM',
    'FINANCIAL_DETAILS_FORM',
    'ACCOMMODATION_DETAILS_FORM',
    'RELATIONSHIP_QUESTIONNAIRE',
    'SPONSOR_DETAILS_FORM',
    'DEPENDANT_DETAILS_FORM'
);