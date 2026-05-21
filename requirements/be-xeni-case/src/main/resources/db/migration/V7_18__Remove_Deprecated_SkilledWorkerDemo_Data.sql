-- V7_18__Remove_Deprecated_SkilledWorkerDemo_Data.sql
-- Clean up deprecated SKILLED_WORKER_DEMO visa type data
-- This visa type was used for demo/testing and is no longer supported

-- First, delete related data in dependent tables

-- Delete conversation messages for cases with SKILLED_WORKER_DEMO
DELETE FROM legalcase.conversation_messages
WHERE case_id IN (
    SELECT id FROM legalcase.legal_cases WHERE visa_type = 'SKILLED_WORKER_DEMO'
);

-- Delete conversation message issues for cases with SKILLED_WORKER_DEMO
DELETE FROM legalcase.conversation_message_issues
WHERE case_id IN (
    SELECT id FROM legalcase.legal_cases WHERE visa_type = 'SKILLED_WORKER_DEMO'
);

-- Delete case documents for cases with SKILLED_WORKER_DEMO
DELETE FROM legalcase.case_documents
WHERE case_id IN (
    SELECT id FROM legalcase.legal_cases WHERE visa_type = 'SKILLED_WORKER_DEMO'
);

-- Delete profiles for cases with SKILLED_WORKER_DEMO
DELETE FROM legalcase.profiles
WHERE case_id IN (
    SELECT id FROM legalcase.legal_cases WHERE visa_type = 'SKILLED_WORKER_DEMO'
);

DELETE FROM legalcase.legal_cases
WHERE visa_type = 'SKILLED_WORKER_DEMO';

