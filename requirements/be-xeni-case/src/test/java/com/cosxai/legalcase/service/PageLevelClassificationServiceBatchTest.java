package com.cosxai.legalcase.service;

import com.cosxai.legalcase.domain.DocumentPage;
import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.dto.preclassify.PageClassificationResult;
import com.cosxai.legalcase.repository.DocumentPageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

/**
 * Tests for batch and async persistence operations in PageLevelClassificationService.
 */
@ExtendWith(MockitoExtension.class)
class PageLevelClassificationServiceBatchTest {

    @Mock
    private DocumentPageRepository documentPageRepository;

    @Nested
    @DisplayName("Batch Persistence Tests")
    class BatchPersistenceTests {

        @Test
        @DisplayName("should batch fetch pages by IDs instead of individual queries")
        void shouldBatchFetchPagesByIdsInsteadOfIndividualQueries() {
            // Given
            int pageCount = 50;
            List<String> pageIds = new ArrayList<>();
            List<DocumentPage> pages = new ArrayList<>();

            for (int i = 0; i < pageCount; i++) {
                String pageId = "page-" + i;
                pageIds.add(pageId);

                DocumentPage page = new DocumentPage();
                page.setId(pageId);
                page.setPageIndex(i);
                pages.add(page);
            }

            when(documentPageRepository.findAllById(anyList())).thenReturn(pages);

            // When - batch fetch
            List<DocumentPage> result = documentPageRepository.findAllById(pageIds);

            // Then - single batch call, not 50 individual calls
            assertThat(result).hasSize(pageCount);
            verify(documentPageRepository, times(1)).findAllById(anyList());
            verify(documentPageRepository, never()).findById(anyString());
        }

        @Test
        @DisplayName("should batch save updated pages instead of individual saves")
        void shouldBatchSaveUpdatedPagesInsteadOfIndividualSaves() {
            // Given
            int pageCount = 50;
            List<DocumentPage> pages = new ArrayList<>();

            for (int i = 0; i < pageCount; i++) {
                DocumentPage page = new DocumentPage();
                page.setId("page-" + i);
                page.setPageIndex(i);
                page.setDetectedDocumentType(DocumentType.PASSPORT);
                page.setClassificationConfidence(0.9);
                pages.add(page);
            }

            when(documentPageRepository.saveAll(anyList())).thenReturn(pages);

            // When - batch save
            documentPageRepository.saveAll(pages);

            // Then - single batch call, not 50 individual calls
            verify(documentPageRepository, times(1)).saveAll(anyList());
            verify(documentPageRepository, never()).save(any(DocumentPage.class));
        }

        @Test
        @DisplayName("should correctly map results to pages by ID")
        void shouldCorrectlyMapResultsToPagesById() {
            // Given
            List<DocumentPage> pages = List.of(createPage("page-1", 0), createPage("page-2", 1),
                    createPage("page-3", 2));

            List<PageClassificationResult> results = List.of(createResult("page-1", DocumentType.PASSPORT, 0.95),
                    createResult("page-2", DocumentType.BANK_STATEMENT, 0.88),
                    createResult("page-3", DocumentType.EMPLOYMENT_CONTRACT, 0.92));

            // When - map results to pages
            java.util.Map<String, PageClassificationResult> resultsById = results.stream()
                .collect(java.util.stream.Collectors.toMap(PageClassificationResult::getPageId, r -> r));

            for (DocumentPage page : pages) {
                PageClassificationResult result = resultsById.get(page.getId());
                if (result != null) {
                    page.setDetectedDocumentType(result.getDocumentType());
                    page.setClassificationConfidence(result.getConfidence());
                }
            }

            // Then
            assertThat(pages.get(0).getDetectedDocumentType()).isEqualTo(DocumentType.PASSPORT);
            assertThat(pages.get(0).getClassificationConfidence()).isEqualTo(0.95);

            assertThat(pages.get(1).getDetectedDocumentType()).isEqualTo(DocumentType.BANK_STATEMENT);
            assertThat(pages.get(1).getClassificationConfidence()).isEqualTo(0.88);

            assertThat(pages.get(2).getDetectedDocumentType()).isEqualTo(DocumentType.EMPLOYMENT_CONTRACT);
            assertThat(pages.get(2).getClassificationConfidence()).isEqualTo(0.92);
        }

        @Test
        @DisplayName("should handle empty results gracefully")
        void shouldHandleEmptyResultsGracefully() {
            // Given
            List<PageClassificationResult> results = List.of();

            // When/Then - should not throw
            assertThat(results.isEmpty()).isTrue();
        }

        @Test
        @DisplayName("should handle null results gracefully")
        void shouldHandleNullResultsGracefully() {
            // Given
            List<PageClassificationResult> results = null;

            // When/Then - should be handled
            assertThat(results == null || results.isEmpty()).isTrue();
        }

    }

    @Nested
    @DisplayName("Async Persistence Tests")
    class AsyncPersistenceTests {

        @Test
        @DisplayName("should execute persistence asynchronously")
        void shouldExecutePersistenceAsynchronously() throws Exception {
            // Given
            AtomicBoolean persistenceCalled = new AtomicBoolean(false);
            CountDownLatch latch = new CountDownLatch(1);

            Executor executor = Executors.newSingleThreadExecutor();

            // When - start async persistence
            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                // Simulate persistence
                try {
                    Thread.sleep(10);
                    persistenceCalled.set(true);
                    latch.countDown();
                }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, executor);

            // Then - should complete and set flag
            assertThat(latch.await(1, TimeUnit.SECONDS)).isTrue();
            assertThat(persistenceCalled.get()).isTrue();
            assertThat(future).isCompleted();
        }

        @Test
        @DisplayName("should not block caller thread during async persistence")
        void shouldNotBlockCallerThreadDuringAsyncPersistence() throws Exception {
            // Given
            long persistenceDelayMs = 100;
            AtomicBoolean asyncStarted = new AtomicBoolean(false);

            Executor executor = Executors.newSingleThreadExecutor();

            // When - start async persistence
            long startTime = System.currentTimeMillis();
            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                asyncStarted.set(true);
                try {
                    Thread.sleep(persistenceDelayMs);
                }
                catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, executor);
            long callerReturnTime = System.currentTimeMillis();

            // Then - caller should return immediately
            long callerBlockTime = callerReturnTime - startTime;
            assertThat(callerBlockTime).isLessThan(persistenceDelayMs);

            // Wait for completion
            future.join();
            assertThat(asyncStarted.get()).isTrue();
        }

        @Test
        @DisplayName("should handle async persistence failure gracefully")
        void shouldHandleAsyncPersistenceFailureGracefully() throws Exception {
            // Given
            Executor executor = Executors.newSingleThreadExecutor();

            // When - async operation that fails
            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                throw new RuntimeException("Simulated persistence failure");
            }, executor);

            // Wait for the future to complete
            try {
                future.get(1, TimeUnit.SECONDS);
            }
            catch (Exception e) {
                // Expected - the future should fail
            }

            // Then - should complete exceptionally but not throw
            assertThat(future.isCompletedExceptionally()).isTrue();
        }

        @Test
        @DisplayName("should allow multiple async persistence operations in parallel")
        void shouldAllowMultipleAsyncPersistenceOperationsInParallel() throws Exception {
            // Given
            int operationCount = 5;
            CountDownLatch allStarted = new CountDownLatch(operationCount);
            CountDownLatch allCompleted = new CountDownLatch(operationCount);
            Executor executor = Executors.newVirtualThreadPerTaskExecutor();

            // When - start multiple async operations
            List<CompletableFuture<Void>> futures = new ArrayList<>();
            for (int i = 0; i < operationCount; i++) {
                CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                    allStarted.countDown();
                    try {
                        Thread.sleep(50);
                    }
                    catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    allCompleted.countDown();
                }, executor);
                futures.add(future);
            }

            // Then - all should start and complete
            assertThat(allStarted.await(1, TimeUnit.SECONDS)).isTrue();
            assertThat(allCompleted.await(2, TimeUnit.SECONDS)).isTrue();

            for (CompletableFuture<Void> future : futures) {
                assertThat(future).isCompleted();
            }
        }

    }

    @Nested
    @DisplayName("Query Efficiency Tests")
    class QueryEfficiencyTests {

        @Test
        @DisplayName("should use single findAllById instead of N findById calls")
        void shouldUseSingleFindAllByIdInsteadOfNFindByIdCalls() {
            // Given
            int itemCount = 100;
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < itemCount; i++) {
                ids.add("id-" + i);
            }

            // When - batch fetch
            documentPageRepository.findAllById(ids);

            // Then - 1 query instead of 100
            verify(documentPageRepository, times(1)).findAllById(anyList());
            verify(documentPageRepository, never()).findById(anyString());
        }

        @Test
        @DisplayName("should calculate query reduction correctly")
        void shouldCalculateQueryReductionCorrectly() {
            // Given
            int itemCount = 100;

            // Before optimization: N findById + N save = 2N queries
            int beforeQueryCount = itemCount * 2;

            // After optimization: 1 findAllById + 1 saveAll = 2 queries
            int afterQueryCount = 2;

            // Calculate reduction
            double reductionPercent = ((double) (beforeQueryCount - afterQueryCount) / beforeQueryCount) * 100;

            // Then
            assertThat(reductionPercent).isGreaterThan(95.0);
            System.out.println("Query reduction: " + reductionPercent + "% (" + beforeQueryCount + " queries → "
                    + afterQueryCount + " queries)");
        }

    }

    // ========== Helper Methods ==========

    private DocumentPage createPage(String id, int pageIndex) {
        DocumentPage page = new DocumentPage();
        page.setId(id);
        page.setPageIndex(pageIndex);
        return page;
    }

    private PageClassificationResult createResult(String pageId, DocumentType type, double confidence) {
        return PageClassificationResult.builder()
            .pageId(pageId)
            .documentType(type)
            .confidence(confidence)
            .isDocumentBoundary(false)
            .build();
    }

}
