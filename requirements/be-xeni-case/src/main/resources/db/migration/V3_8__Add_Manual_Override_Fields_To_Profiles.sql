ALTER TABLE profiles
    ADD COLUMN IF NOT EXISTS manual_override_fields jsonb DEFAULT '[]'::jsonb NOT NULL;
