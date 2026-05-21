-- Add profile_dummy_data column to profiles table for storing merged dummy data
-- This column stores the merged result of profileData + selected dummy data for specific fields
-- The profileData stores actual user data, while profileDummyData stores the merged display data

ALTER TABLE profiles
    ADD COLUMN profile_dummy_data JSONB DEFAULT '{}'::jsonb;

-- Create index for performance when querying profile dummy data
CREATE INDEX idx_profiles_profile_dummy_data ON profiles USING GIN (profile_dummy_data);

-- Update existing profiles to initialize the profile_dummy_data with their current profile_data
-- This ensures backward compatibility
UPDATE profiles
SET profile_dummy_data = COALESCE(profile_data, '{}'::jsonb)
WHERE profile_dummy_data IS NULL;

-- Add comment to explain the column purpose
COMMENT ON COLUMN profiles.profile_dummy_data IS 'Merged profile data including selected dummy data for specific fields. This is what should be displayed in the UI, while profile_data contains only actual user data.'; 