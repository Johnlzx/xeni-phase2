-- Remove legal rule category constraints to allow flexible enum evolution

ALTER TABLE legal_validation_results
    DROP CONSTRAINT IF EXISTS ck_validation_result_category;
ALTER TABLE legal_rules
    DROP CONSTRAINT IF EXISTS ck_legal_rule_category; 