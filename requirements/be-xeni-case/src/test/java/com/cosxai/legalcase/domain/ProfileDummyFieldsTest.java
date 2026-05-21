package com.cosxai.legalcase.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.util.*;

/**
 * Test class to verify the identifyDummyFields functionality correctly handles the
 * removal of dummy field markers when real data is provided.
 *
 * This test specifically validates the fix for the issue where dummyDataFields were not
 * being removed after users filled in real values.
 */
class ProfileDummyFieldsTest {

    private Profile profile;

    @BeforeEach
    void setUp() {
        profile = Profile.builder()
            .profileData(new HashMap<>())
            .profileDummyData(new HashMap<>())
            .dummyDataFields(new HashSet<>())
            .build();
    }

    @Test
    @DisplayName("Basic scenario: dummy fields should be removed when real data is provided")
    void testBasicScenario_DummyFieldsRemovedWhenRealDataProvided() {
        // Step 1: Initial state - field is empty
        assertTrue(profile.getProfileData().isEmpty());
        assertTrue(profile.getDummyDataFields().isEmpty());

        // Step 2: Add dummy data for a simple field
        Map<String, Object> dummyData = new HashMap<>();
        dummyData.put("name", "John Dummy");
        profile.setProfileDummyData(dummyData);

        // Verify dummy field is marked
        assertTrue(profile.getDummyDataFields().contains("name"), "Dummy field 'name' should be marked as dummy");

        // Step 3: User fills in real value
        Map<String, Object> realData = new HashMap<>();
        realData.put("name", "Jane Real");
        profile.setProfileData(realData);

        // Step 4: Re-synchronize (simulating what happens when profileDummyData is
        // updated)
        profile.setProfileDummyData(dummyData); // This triggers
                                                // synchronizeDummyDataFields

        // Step 5: Verify dummy field marker is removed
        assertFalse(profile.getDummyDataFields().contains("name"),
                "Dummy field 'name' should be removed after real data is provided");
    }

    @Test
    @DisplayName("Nested Map scenario: dummy fields in nested objects should be removed when real data exists")
    void testNestedMapScenario_DummyFieldsRemovedInNestedObjects() {
        // Step 1: Create dummy data with nested object
        Map<String, Object> dummyData = new HashMap<>();
        Map<String, Object> personalDetails = new HashMap<>();
        personalDetails.put("firstName", "John Dummy");
        personalDetails.put("lastName", "Doe Dummy");
        dummyData.put("personalDetails", personalDetails);
        profile.setProfileDummyData(dummyData);

        // Verify nested dummy fields are marked
        assertTrue(profile.getDummyDataFields().contains("personalDetails.firstName"),
                "Nested field 'personalDetails.firstName' should be marked as dummy");
        assertTrue(profile.getDummyDataFields().contains("personalDetails.lastName"),
                "Nested field 'personalDetails.lastName' should be marked as dummy");

        // Step 2: User fills in real value for firstName only
        Map<String, Object> realData = new HashMap<>();
        Map<String, Object> realPersonalDetails = new HashMap<>();
        realPersonalDetails.put("firstName", "Jane Real");
        realData.put("personalDetails", realPersonalDetails);
        profile.setProfileData(realData);

        // Step 3: Re-synchronize
        profile.setProfileDummyData(dummyData);

        // Step 4: Verify only firstName dummy marker is removed
        assertFalse(profile.getDummyDataFields().contains("personalDetails.firstName"),
                "Dummy field 'personalDetails.firstName' should be removed after real data is provided");
        assertTrue(profile.getDummyDataFields().contains("personalDetails.lastName"),
                "Dummy field 'personalDetails.lastName' should remain as dummy since no real data provided");
    }

    @Test
    @DisplayName("List<Map> scenario: dummy fields in array elements should be handled correctly")
    void testListMapScenario_DummyFieldsInArrayElements() {
        // Step 1: Create dummy data with array of objects
        Map<String, Object> dummyData = new HashMap<>();
        Map<String, Object> travelHistory = new HashMap<>();
        List<Map<String, Object>> ukVisits = new ArrayList<>();

        Map<String, Object> visit1 = new HashMap<>();
        visit1.put("country", "United Kingdom Dummy");
        visit1.put("entryDate", "2023-01-01");
        visit1.put("exitDate", "2023-01-10");
        ukVisits.add(visit1);

        Map<String, Object> visit2 = new HashMap<>();
        visit2.put("country", "France Dummy");
        visit2.put("entryDate", "2023-02-01");
        ukVisits.add(visit2);

        travelHistory.put("ukVisits", ukVisits);
        dummyData.put("travelHistory", travelHistory);
        profile.setProfileDummyData(dummyData);

        // Verify array element dummy fields are marked
        assertTrue(profile.getDummyDataFields().contains("travelHistory.ukVisits[0].country"),
                "Array element field should be marked as dummy");
        assertTrue(profile.getDummyDataFields().contains("travelHistory.ukVisits[1].country"),
                "Array element field should be marked as dummy");

        // Step 2: User fills in real value for first visit's country only
        Map<String, Object> realData = new HashMap<>();
        Map<String, Object> realTravelHistory = new HashMap<>();
        List<Map<String, Object>> realUkVisits = new ArrayList<>();

        Map<String, Object> realVisit1 = new HashMap<>();
        realVisit1.put("country", "China Real");
        realUkVisits.add(realVisit1);

        // Second visit has no real data (empty map)
        Map<String, Object> realVisit2 = new HashMap<>();
        realUkVisits.add(realVisit2);

        realTravelHistory.put("ukVisits", realUkVisits);
        realData.put("travelHistory", realTravelHistory);
        profile.setProfileData(realData);

        // Step 3: Re-synchronize
        profile.setProfileDummyData(dummyData);

        // Step 4: Verify first visit's country dummy marker is removed
        assertFalse(profile.getDummyDataFields().contains("travelHistory.ukVisits[0].country"),
                "First visit's country should not be marked as dummy after real data is provided");

        // First visit's other fields should still be marked as dummy
        assertTrue(profile.getDummyDataFields().contains("travelHistory.ukVisits[0].entryDate"),
                "First visit's entryDate should remain as dummy");

        // Second visit's fields should still be marked as dummy
        assertTrue(profile.getDummyDataFields().contains("travelHistory.ukVisits[1].country"),
                "Second visit's country should remain as dummy");
    }

    @Test
    @DisplayName("Mixed scenario: verify complex nested structure with both real and dummy data")
    void testMixedScenario_ComplexNestedStructure() {
        // Create a complex dummy data structure
        Map<String, Object> dummyData = new HashMap<>();

        // Personal details with nested address
        Map<String, Object> personalDetails = new HashMap<>();
        personalDetails.put("firstName", "John Dummy");
        personalDetails.put("lastName", "Doe Dummy");

        Map<String, Object> address = new HashMap<>();
        address.put("street", "123 Dummy St");
        address.put("city", "Dummy City");
        address.put("postcode", "D12 34D");
        personalDetails.put("address", address);

        dummyData.put("personalDetails", personalDetails);

        // Employment history array
        Map<String, Object> employmentHistory = new HashMap<>();
        List<Map<String, Object>> jobs = new ArrayList<>();

        Map<String, Object> job1 = new HashMap<>();
        job1.put("company", "Dummy Corp");
        job1.put("position", "Dummy Position");
        jobs.add(job1);

        employmentHistory.put("jobs", jobs);
        dummyData.put("employmentHistory", employmentHistory);

        profile.setProfileDummyData(dummyData);

        // Verify all dummy fields are marked
        assertTrue(profile.getDummyDataFields().contains("personalDetails.firstName"));
        assertTrue(profile.getDummyDataFields().contains("personalDetails.address.city"));
        assertTrue(profile.getDummyDataFields().contains("employmentHistory.jobs[0].company"));

        // User provides partial real data
        Map<String, Object> realData = new HashMap<>();

        // Update firstName and city
        Map<String, Object> realPersonalDetails = new HashMap<>();
        realPersonalDetails.put("firstName", "Jane Real");

        Map<String, Object> realAddress = new HashMap<>();
        realAddress.put("city", "Real City");
        realPersonalDetails.put("address", realAddress);

        realData.put("personalDetails", realPersonalDetails);

        // Update job company
        Map<String, Object> realEmploymentHistory = new HashMap<>();
        List<Map<String, Object>> realJobs = new ArrayList<>();
        Map<String, Object> realJob1 = new HashMap<>();
        realJob1.put("company", "Real Corp");
        realJobs.add(realJob1);
        realEmploymentHistory.put("jobs", realJobs);
        realData.put("employmentHistory", realEmploymentHistory);

        profile.setProfileData(realData);

        // Re-synchronize
        profile.setProfileDummyData(dummyData);

        // Verify updated fields are no longer marked as dummy
        assertFalse(profile.getDummyDataFields().contains("personalDetails.firstName"),
                "firstName should not be dummy after real data");
        assertFalse(profile.getDummyDataFields().contains("personalDetails.address.city"),
                "city should not be dummy after real data");
        assertFalse(profile.getDummyDataFields().contains("employmentHistory.jobs[0].company"),
                "company should not be dummy after real data");

        // Verify non-updated fields are still marked as dummy
        assertTrue(profile.getDummyDataFields().contains("personalDetails.lastName"),
                "lastName should remain as dummy");
        assertTrue(profile.getDummyDataFields().contains("personalDetails.address.street"),
                "street should remain as dummy");
        assertTrue(profile.getDummyDataFields().contains("employmentHistory.jobs[0].position"),
                "position should remain as dummy");
    }

    @Test
    @DisplayName("synchronizeDummyDataFields should rebuild dummy markers and drop stale ones")
    void testSynchronizeDummyDataFields_RemovesStaleEntries() throws Exception {
        // Arrange: mark a dummy field
        Map<String, Object> dummyData = new HashMap<>();
        dummyData.put("name", "Dummy Name");
        profile.setProfileDummyData(dummyData);
        assertTrue(profile.getDummyDataFields().contains("name"));

        // Provide real data for that field and leave an extra stale marker
        Map<String, Object> realData = new HashMap<>();
        realData.put("name", "Real Name");
        profile.setProfileData(realData);
        profile.getDummyDataFields().add("legacy.stale.field");

        // Act: invoke synchronizeDummyDataFields via reflection to ensure it cleans up
        Method syncMethod = Profile.class.getDeclaredMethod("synchronizeDummyDataFields");
        syncMethod.setAccessible(true);
        syncMethod.invoke(profile);

        // Assert: all stale markers are removed because real data exists
        assertFalse(profile.getDummyDataFields().contains("name"));
        assertFalse(profile.getDummyDataFields().contains("legacy.stale.field"));
        assertTrue(profile.getDummyDataFields().isEmpty());
    }

    @Test
    @DisplayName("Edge case: empty profileData should mark all fields as dummy")
    void testEdgeCase_EmptyProfileDataMarksAllFieldsAsDummy() {
        // Create dummy data
        Map<String, Object> dummyData = new HashMap<>();
        dummyData.put("field1", "dummy value 1");
        dummyData.put("field2", "dummy value 2");

        Map<String, Object> nested = new HashMap<>();
        nested.put("nestedField", "dummy nested value");
        dummyData.put("nested", nested);

        profile.setProfileDummyData(dummyData);

        // Verify all fields are marked as dummy when profileData is empty
        assertTrue(profile.getDummyDataFields().contains("field1"));
        assertTrue(profile.getDummyDataFields().contains("field2"));
        assertTrue(profile.getDummyDataFields().contains("nested.nestedField"));
    }

    @Test
    @DisplayName("Edge case: same value in both profileData and profileDummyData should not be marked as dummy")
    void testEdgeCase_SameValueNotMarkedAsDummy() {
        // Create identical data in both profileData and profileDummyData
        Map<String, Object> data = new HashMap<>();
        data.put("name", "Same Name");

        profile.setProfileData(new HashMap<>(data));
        profile.setProfileDummyData(new HashMap<>(data));

        // Verify field is not marked as dummy when same value exists in profileData
        assertFalse(profile.getDummyDataFields().contains("name"),
                "Field should not be marked as dummy when real data exists with same value");
    }

    @Test
    @DisplayName("Regression test: different values should not cause field to be marked as dummy if real data exists")
    void testRegressionTest_DifferentValuesDoNotMarkAsDummy() {
        // This is the key regression test for the bug fix
        // Step 1: Create profileData with real value
        Map<String, Object> realData = new HashMap<>();
        realData.put("name", "Real Name");
        profile.setProfileData(realData);

        // Step 2: Create profileDummyData with different value
        Map<String, Object> dummyData = new HashMap<>();
        dummyData.put("name", "Dummy Name");

        // Step 3: Set profileDummyData (triggers synchronizeDummyDataFields)
        profile.setProfileDummyData(dummyData);

        // Step 4: THE BUG FIX VERIFICATION
        // Even though values are different, if profileData has a value, it should NOT be
        // marked as dummy
        assertFalse(profile.getDummyDataFields().contains("name"),
                "REGRESSION: Field should NOT be marked as dummy when profileData has a value, even if different from profileDummyData");
    }

}
