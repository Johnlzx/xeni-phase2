package com.cosxai.legalcase.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;
import java.util.*;

/**
 * Test class to verify the deepMerge functionality handles arrays correctly
 */
class ProfileDeepMergeTest {

    private Profile profile;

    private Method deepMergeMethod;

    @BeforeEach
    void setUp() throws Exception {
        profile = new Profile();
        // Use reflection to access the private deepMerge method
        deepMergeMethod = Profile.class.getDeclaredMethod("deepMerge", Map.class, Map.class);
        deepMergeMethod.setAccessible(true);
    }

    @Test
    void testDeepMergeWithArrayFieldLevelMerging() throws Exception {
        // Setup target data (dummy data with more complete information)
        Map<String, Object> target = new HashMap<>();
        Map<String, Object> travelHistory = new HashMap<>();
        List<Map<String, Object>> ukVisitsTarget = new ArrayList<>();
        Map<String, Object> ukVisitTarget = new HashMap<>();
        ukVisitTarget.put("country", "United Kingdom");
        ukVisitTarget.put("exitDate", "2023-10-25");
        ukVisitTarget.put("visaType", "Standard Visitor visa");
        ukVisitTarget.put("entryDate", "2023-10-10");
        ukVisitTarget.put("reasonForVisit", "Tourism");
        ukVisitsTarget.add(ukVisitTarget);
        travelHistory.put("ukVisits", ukVisitsTarget);
        target.put("travelHistory", travelHistory);

        // Setup source data (real user data with partial information)
        Map<String, Object> source = new HashMap<>();
        Map<String, Object> travelHistorySource = new HashMap<>();
        List<Map<String, Object>> ukVisitsSource = new ArrayList<>();
        Map<String, Object> ukVisitSource = new HashMap<>();
        ukVisitSource.put("country", "China");
        ukVisitsSource.add(ukVisitSource);
        travelHistorySource.put("ukVisits", ukVisitsSource);
        source.put("travelHistory", travelHistorySource);

        // Perform the merge
        deepMergeMethod.invoke(profile, target, source);

        // Verify the result
        Map<String, Object> resultTravelHistory = (Map<String, Object>) target.get("travelHistory");
        List<Map<String, Object>> resultUkVisits = (List<Map<String, Object>>) resultTravelHistory.get("ukVisits");

        assertNotNull(resultUkVisits);
        assertEquals(1, resultUkVisits.size());

        Map<String, Object> resultUkVisit = resultUkVisits.get(0);

        // The country should be updated to "China" from source (source takes precedence)
        assertEquals("China", resultUkVisit.get("country"));

        // Other fields should remain from target (dummy data preserved when source is
        // empty)
        assertEquals("2023-10-25", resultUkVisit.get("exitDate"));
        assertEquals("Standard Visitor visa", resultUkVisit.get("visaType"));
        assertEquals("2023-10-10", resultUkVisit.get("entryDate"));
        assertEquals("Tourism", resultUkVisit.get("reasonForVisit"));
    }

    @Test
    void testDeepMergeWithMultipleArrayElements() throws Exception {
        // Setup target with multiple elements
        Map<String, Object> target = new HashMap<>();
        Map<String, Object> travelHistory = new HashMap<>();
        List<Map<String, Object>> ukVisitsTarget = new ArrayList<>();

        Map<String, Object> ukVisit1Target = new HashMap<>();
        ukVisit1Target.put("country", "United Kingdom");
        ukVisit1Target.put("exitDate", "2023-10-25");
        ukVisitsTarget.add(ukVisit1Target);

        Map<String, Object> ukVisit2Target = new HashMap<>();
        ukVisit2Target.put("country", "United Kingdom");
        ukVisit2Target.put("visaType", "Work visa");
        ukVisitsTarget.add(ukVisit2Target);

        travelHistory.put("ukVisits", ukVisitsTarget);
        target.put("travelHistory", travelHistory);

        // Setup source with partial data for first element only
        Map<String, Object> source = new HashMap<>();
        Map<String, Object> travelHistorySource = new HashMap<>();
        List<Map<String, Object>> ukVisitsSource = new ArrayList<>();
        Map<String, Object> ukVisitSource = new HashMap<>();
        ukVisitSource.put("country", "France");
        ukVisitSource.put("entryDate", "2023-10-05");
        ukVisitsSource.add(ukVisitSource);
        travelHistorySource.put("ukVisits", ukVisitsSource);
        source.put("travelHistory", travelHistorySource);

        // Perform the merge
        deepMergeMethod.invoke(profile, target, source);

        // Verify the result
        Map<String, Object> resultTravelHistory = (Map<String, Object>) target.get("travelHistory");
        List<Map<String, Object>> resultUkVisits = (List<Map<String, Object>>) resultTravelHistory.get("ukVisits");

        assertEquals(2, resultUkVisits.size());

        // First element should be merged
        Map<String, Object> resultUkVisit1 = resultUkVisits.get(0);
        assertEquals("France", resultUkVisit1.get("country")); // Updated from source
        assertEquals("2023-10-25", resultUkVisit1.get("exitDate")); // Preserved from
                                                                    // target
        assertEquals("2023-10-05", resultUkVisit1.get("entryDate")); // Added from source

        // Second element should remain unchanged
        Map<String, Object> resultUkVisit2 = resultUkVisits.get(1);
        assertEquals("United Kingdom", resultUkVisit2.get("country"));
        assertEquals("Work visa", resultUkVisit2.get("visaType"));
    }

    @Test
    void testDeepMergeNestedMapsOnly() throws Exception {
        // Test the original nested map functionality still works
        Map<String, Object> target = new HashMap<>();
        Map<String, Object> personalDetails = new HashMap<>();
        personalDetails.put("firstName", "John");
        personalDetails.put("lastName", "Doe");
        target.put("personalDetails", personalDetails);

        Map<String, Object> source = new HashMap<>();
        Map<String, Object> personalDetailsSource = new HashMap<>();
        personalDetailsSource.put("firstName", "Jane");
        personalDetailsSource.put("middleName", "Smith");
        source.put("personalDetails", personalDetailsSource);

        // Perform the merge
        deepMergeMethod.invoke(profile, target, source);

        // Verify the result
        Map<String, Object> resultPersonalDetails = (Map<String, Object>) target.get("personalDetails");
        assertEquals("Jane", resultPersonalDetails.get("firstName")); // Updated from
                                                                      // source
        assertEquals("Doe", resultPersonalDetails.get("lastName")); // Preserved from
                                                                    // target
        assertEquals("Smith", resultPersonalDetails.get("middleName")); // Added from
                                                                        // source
    }

}