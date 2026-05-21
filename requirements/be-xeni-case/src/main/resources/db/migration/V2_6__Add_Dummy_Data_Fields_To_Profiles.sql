-- Add dummy_data_fields column to profiles table for tracking which fields contain dummy data
-- This enables the frontend to properly tag and display dummy data in the UI

ALTER TABLE profiles
    ADD COLUMN dummy_data_fields JSONB DEFAULT '[]'::jsonb;

-- Create index for performance when querying dummy data fields
CREATE INDEX idx_profiles_dummy_data_fields ON profiles USING GIN (dummy_data_fields);

-- Update existing profiles to initialize the dummy_data_fields as empty set
UPDATE profiles
SET dummy_data_fields = '[]'::jsonb
WHERE dummy_data_fields IS NULL;

-- Add comment to explain the column purpose
COMMENT ON COLUMN profiles.dummy_data_fields IS 'Set of field paths that contain dummy data for UI tagging. Format: ["personalDetails.firstName", "applicationDetails.visaLength"]'; 