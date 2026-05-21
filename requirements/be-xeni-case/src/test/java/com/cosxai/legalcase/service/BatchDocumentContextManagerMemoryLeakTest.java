package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests to verify memory leak fixes in BatchDocumentContextManager.
 * <p>
 * FIXED ISSUES: 1. Now has scheduled cleanup of expired contexts 2. Now has max contexts
 * limit 3. Now has removeBatchContext method for manual cleanup 4. Now has
 * getBatchContext method for retrieval 5. Now has forceCleanup method for manual cleanup
 */
@DisplayName("BatchDocumentContextManager Memory Leak Tests")
class BatchDocumentContextManagerMemoryLeakTest {

    private BatchDocumentContextManager manager;

    @BeforeEach
    void setUp() {
        manager = new BatchDocumentContextManager();
        // Set test values via reflection since @Value won't work in unit tests
        ReflectionTestUtils.setField(manager, "cleanupDelayMinutes", 30L);
        ReflectionTestUtils.setField(manager, "cleanupIntervalMinutes", 5L);
        ReflectionTestUtils.setField(manager, "maxContexts", 1000);
    }

    @Nested
    @DisplayName("Fix Validation Tests")
    class FixValidationTests {

        @Test
        @DisplayName("FIXED: Max contexts limit is enforced")
        void shouldEnforceMaxContextsLimit() {
            // Set a small limit for testing
            ReflectionTestUtils.setField(manager, "maxContexts", 10);

            List<String> documentIds = Arrays.asList("doc-1");

            // Create exactly 10 contexts
            for (int i = 0; i < 10; i++) {
                String caseId = java.util.UUID.randomUUID().toString();
                manager.createBatchContext(caseId, "profile-" + i, documentIds, "Test " + i);
            }

            assertThat(manager.getActiveContextCount()).isEqualTo(10);

            // Try to create one more - should fail
            assertThatThrownBy(() -> {
                String caseId = java.util.UUID.randomUUID().toString();
                manager.createBatchContext(caseId, "profile-extra", documentIds, "Extra");
            }).isInstanceOf(IllegalStateException.class).hasMessageContaining("Maximum batch contexts limit reached");
        }

        @Test
        @DisplayName("FIXED: removeBatchContext properly removes context")
        void shouldRemoveContext_whenRemoveBatchContextCalled() {
            List<String> documentIds = Arrays.asList("doc-1");
            String caseId = java.util.UUID.randomUUID().toString();

            DocumentContext context = manager.createBatchContext(caseId, "profile-1", documentIds, "Test");
            String batchId = context.getBatchId();

            assertThat(manager.getActiveContextCount()).isEqualTo(1);
            assertThat(manager.getBatchContext(batchId)).isNotNull();

            // Remove the context
            manager.removeBatchContext(batchId);

            assertThat(manager.getActiveContextCount()).isEqualTo(0);
            assertThat(manager.getBatchContext(batchId)).isNull();
        }

        @Test
        @DisplayName("FIXED: getBatchContext returns stored context")
        void shouldRetrieveContext_whenGetBatchContextCalled() {
            List<String> documentIds = Arrays.asList("doc-1", "doc-2");
            String caseId = java.util.UUID.randomUUID().toString();

            DocumentContext created = manager.createBatchContext(caseId, "profile-1", documentIds, "Test description");
            String batchId = created.getBatchId();

            DocumentContext retrieved = manager.getBatchContext(batchId);

            assertThat(retrieved).isNotNull();
            assertThat(retrieved.getCaseId()).isEqualTo(caseId);
            assertThat(retrieved.getProfileId()).isEqualTo("profile-1");
            assertThat(retrieved.getBatchId()).isEqualTo(batchId);
        }

        @Test
        @DisplayName("FIXED: forceCleanup is available for manual cleanup")
        void shouldHaveForceCleanupMethod() {
            List<String> documentIds = Arrays.asList("doc-1");

            // Create some contexts
            for (int i = 0; i < 5; i++) {
                String caseId = java.util.UUID.randomUUID().toString();
                manager.createBatchContext(caseId, "profile-" + i, documentIds, "Test " + i);
            }

            assertThat(manager.getActiveContextCount()).isEqualTo(5);

            // Force cleanup won't remove non-expired contexts
            manager.forceCleanup();

            // Contexts are still there (not expired yet)
            assertThat(manager.getActiveContextCount()).isEqualTo(5);
        }

    }

    @Nested
    @DisplayName("Context Lifecycle Tests")
    class ContextLifecycleTests {

        @Test
        @DisplayName("createBatchContext generates unique batch IDs")
        void shouldGenerateUniqueBatchIds() {
            List<String> documentIds = Arrays.asList("doc-1");

            String caseId1 = java.util.UUID.randomUUID().toString();
            String caseId2 = java.util.UUID.randomUUID().toString();

            DocumentContext context1 = manager.createBatchContext(caseId1, "profile-1", documentIds, "Batch 1");
            DocumentContext context2 = manager.createBatchContext(caseId2, "profile-1", documentIds, "Batch 2");

            assertThat(context1.getBatchId()).isNotEqualTo(context2.getBatchId());
            assertThat(manager.getActiveContextCount()).isEqualTo(2);
        }

        @Test
        @DisplayName("createBatchContext initializes batch metadata correctly")
        void shouldInitializeBatchMetadataCorrectly() {
            List<String> documentIds = Arrays.asList("doc-1", "doc-2", "doc-3");
            String caseId = java.util.UUID.randomUUID().toString();

            DocumentContext context = manager.createBatchContext(caseId, "profile-metadata", documentIds,
                    "Test description");

            assertThat(context.getCaseId()).isEqualTo(caseId);
            assertThat(context.getProfileId()).isEqualTo("profile-metadata");
            assertThat(context.getBatchId()).startsWith("batch_");
            assertThat(context.getBatchMetadata().getTotalDocuments()).isEqualTo(3);
            assertThat(context.getBatchMetadata().getBatchDescription()).isEqualTo("Test description");
        }

        @Test
        @DisplayName("Multiple contexts can be created and managed")
        void shouldManageMultipleContexts() {
            List<String> documentIds = Arrays.asList("doc-1", "doc-2");

            // Create multiple contexts
            String[] batchIds = new String[5];
            for (int i = 0; i < 5; i++) {
                String caseId = java.util.UUID.randomUUID().toString();
                DocumentContext context = manager.createBatchContext(caseId, "profile-" + i, documentIds, "Test " + i);
                batchIds[i] = context.getBatchId();
            }

            assertThat(manager.getActiveContextCount()).isEqualTo(5);

            // All contexts are retrievable
            for (String batchId : batchIds) {
                assertThat(manager.getBatchContext(batchId)).isNotNull();
            }

            // Remove some
            manager.removeBatchContext(batchIds[0]);
            manager.removeBatchContext(batchIds[2]);

            assertThat(manager.getActiveContextCount()).isEqualTo(3);
            assertThat(manager.getBatchContext(batchIds[0])).isNull();
            assertThat(manager.getBatchContext(batchIds[1])).isNotNull();
            assertThat(manager.getBatchContext(batchIds[2])).isNull();
        }

    }

}
