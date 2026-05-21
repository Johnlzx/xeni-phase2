-- Fix checklist table column types: UUID -> VARCHAR(36)
-- All other tables in the project use VARCHAR(36) for id columns,
-- but V7_38 created case_checklist and checklist_section with native UUID type.
-- Hibernate sends the generated UUID as a varchar string, causing:
--   ERROR: column "id" is of type uuid but expression is of type character varying

-- 1. Drop FK constraint on checklist_section.checklist_id
ALTER TABLE checklist_section DROP CONSTRAINT fk_checklist_section_checklist_id;

-- 2. Alter case_checklist.id: UUID -> VARCHAR(36)
ALTER TABLE case_checklist ALTER COLUMN id TYPE VARCHAR(36) USING id::text;

-- 3. Alter checklist_section.id: UUID -> VARCHAR(36)
ALTER TABLE checklist_section ALTER COLUMN id TYPE VARCHAR(36) USING id::text;

-- 4. Alter checklist_section.checklist_id: UUID -> VARCHAR(36)
ALTER TABLE checklist_section ALTER COLUMN checklist_id TYPE VARCHAR(36) USING checklist_id::text;

-- 5. Re-add FK constraint
ALTER TABLE checklist_section ADD CONSTRAINT fk_checklist_section_checklist_id
    FOREIGN KEY (checklist_id) REFERENCES case_checklist(id) ON DELETE CASCADE;
