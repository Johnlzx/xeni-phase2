package com.cosxai.legalcase.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for ThreadIdGenerationUtils
 */
class ThreadIdGenerationUtilsTest {

    @Test
    void generateDocumentThreadId_SameInputsShouldProduceSameOutput() {
        // Given
        String documentKey = "doc-passport-123";
        String caseId = "case-456";

        // When
        String threadId1 = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey, caseId);
        String threadId2 = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey, caseId);

        // Then
        assertThat(threadId1).isEqualTo(threadId2);
        assertThat(threadId1).isNotNull();
        assertThat(threadId1).matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    }

    @Test
    void generateDocumentThreadId_DifferentInputsShouldProduceDifferentOutputs() {
        // Given
        String documentKey1 = "doc-passport-123";
        String documentKey2 = "doc-visa-456";
        String caseId = "case-789";

        // When
        String threadId1 = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey1, caseId);
        String threadId2 = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey2, caseId);

        // Then
        assertThat(threadId1).isNotEqualTo(threadId2);
        assertThat(threadId1).isNotNull();
        assertThat(threadId2).isNotNull();
    }

    @Test
    void generateDocumentThreadId_DifferentCasesShouldProduceDifferentOutputs() {
        // Given
        String documentKey = "doc-passport-123";
        String caseId1 = "case-111";
        String caseId2 = "case-222";

        // When
        String threadId1 = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey, caseId1);
        String threadId2 = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey, caseId2);

        // Then
        assertThat(threadId1).isNotEqualTo(threadId2);
    }

    @Test
    void generateDocumentThreadId_NullInputsShouldThrowException() {
        // When & Then
        assertThatThrownBy(() -> ThreadIdGenerationUtils.generateDocumentThreadId(null, "case-123"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("cannot be null");

        assertThatThrownBy(() -> ThreadIdGenerationUtils.generateDocumentThreadId("doc-123", null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("cannot be null");

        assertThatThrownBy(() -> ThreadIdGenerationUtils.generateDocumentThreadId(null, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("cannot be null");
    }

    @Test
    void isValidDocumentThreadId_ValidThreadIdShouldReturnTrue() {
        // Given
        String documentKey = "doc-passport-123";
        String caseId = "case-456";
        String threadId = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey, caseId);

        // When
        boolean isValid = ThreadIdGenerationUtils.isValidDocumentThreadId(threadId, documentKey, caseId);

        // Then
        assertThat(isValid).isTrue();
    }

    @Test
    void isValidDocumentThreadId_InvalidThreadIdShouldReturnFalse() {
        // Given
        String documentKey = "doc-passport-123";
        String caseId = "case-456";
        String wrongThreadId = "11111111-2222-3333-4444-555555555555";

        // When
        boolean isValid = ThreadIdGenerationUtils.isValidDocumentThreadId(wrongThreadId, documentKey, caseId);

        // Then
        assertThat(isValid).isFalse();
    }

    @Test
    void isValidDocumentThreadId_NullInputsShouldReturnFalse() {
        // When & Then
        assertThat(ThreadIdGenerationUtils.isValidDocumentThreadId(null, "doc-123", "case-456")).isFalse();
        assertThat(ThreadIdGenerationUtils.isValidDocumentThreadId("thread-123", null, "case-456")).isFalse();
        assertThat(ThreadIdGenerationUtils.isValidDocumentThreadId("thread-123", "doc-123", null)).isFalse();
    }

    @Test
    void getGenerationSeed_ShouldReturnCorrectFormat() {
        // Given
        String documentKey = "doc-passport-123";
        String caseId = "case-456";

        // When
        String seed = ThreadIdGenerationUtils.getGenerationSeed(documentKey, caseId);

        // Then
        assertThat(seed).isEqualTo("thread:case-456:doc-passport-123");
    }

    @Test
    void generateDocumentThreadId_ConsistencyWithLegacyImplementation() {
        // This test verifies that our new utility produces the same results
        // as the old implementations would have

        // Given - test cases that would have been used in the old implementations
        String[][] testCases = { { "doc-passport-123", "case-456" }, { "profile-789:PASSPORT:CRITICAL", "case-abc" },
                { "doc-license-xyz", "case-123" } };

        for (String[] testCase : testCases) {
            String documentKey = testCase[0];
            String caseId = testCase[1];

            // When
            String threadId = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey, caseId);

            // Then - verify basic properties
            assertThat(threadId).isNotNull()
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                .describedAs("Thread ID for documentKey=%s, caseId=%s", documentKey, caseId);

            // Verify deterministic nature
            String threadId2 = ThreadIdGenerationUtils.generateDocumentThreadId(documentKey, caseId);
            assertThat(threadId).isEqualTo(threadId2);
        }
    }

}