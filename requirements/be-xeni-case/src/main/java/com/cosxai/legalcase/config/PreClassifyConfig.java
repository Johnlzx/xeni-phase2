package com.cosxai.legalcase.config;

import com.cosxai.legalcase.domain.DocumentType;
import com.cosxai.legalcase.domain.DocumentType.DocumentCategory;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Centralized configuration for pre-classification workflow.
 *
 * Configuration properties: <pre>
 * app:
 *   preclassify:
 *     parallelism:
 *       extraction: 5        # Max concurrent page extraction tasks
 *       classification: 3    # Max concurrent LLM classification calls
 *     classification:
 *       batch-size: 10       # Pages per LLM call
 *     date-sorting:
 *       enabled: true        # Enable date-based sorting for applicable categories
 *       sortable-categories: # Document categories to sort by date
 *         - FINANCIAL
 *         - ACCOMMODATION
 * </pre>
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.preclassify")
public class PreClassifyConfig {

    private Parallelism parallelism = new Parallelism();

    private Classification classification = new Classification();

    private DateSorting dateSorting = new DateSorting();

    private Chunking chunking = new Chunking();

    private Timeout timeout = new Timeout();

    @Data
    public static class Parallelism {

        /**
         * Max concurrent page extraction tasks. Higher values speed up extraction but
         * increase memory usage.
         */
        private int extraction = 5;

        /**
         * Max concurrent LLM classification calls. Limited to avoid API rate limiting.
         */
        private int classification = 3;

        /**
         * Max concurrent async persistence operations. Separate from classification to
         * avoid blocking LLM calls.
         */
        private int persistence = 5;

    }

    @Data
    public static class Classification {

        /**
         * Number of pages per LLM call. Balance between batch efficiency and context
         * window limits.
         */
        private int batchSize = 10;

        /**
         * Enable async persistence of classification results. When true, LLM results are
         * persisted in background while next batch starts.
         */
        private boolean asyncPersistence = true;

    }

    /**
     * Chunking configuration for large file uploads. Enables progressive processing and
     * early response for many files.
     */
    @Data
    public static class Chunking {

        /**
         * Enable chunked processing for large file uploads. When enabled, files are
         * processed in chunks with intermediate progress updates.
         */
        private boolean enabled = true;

        /**
         * Number of files per chunk. Smaller chunks = more frequent progress updates,
         * larger = more efficient batching.
         */
        private int chunkSize = 10;

        /**
         * Maximum number of chunks to process in parallel. Higher values improve
         * throughput but increase resource usage. Grouping phase uses distributed lock,
         * so concurrent sessions are safe.
         */
        private int parallelChunks = 3;

    }

    /**
     * Timeout configuration for workflow phases. Prevents infinite waiting and enables
     * partial success responses.
     */
    @Data
    public static class Timeout {

        /**
         * Total workflow timeout in seconds. After this, workflow completes with partial
         * results.
         */
        private int totalWorkflowSeconds = 300;

        /**
         * Single task timeout in seconds. Individual extraction or classification tasks
         * timeout independently.
         */
        private int singleTaskSeconds = 60;

        /**
         * Enable partial success mode. When true, returns successfully processed results
         * even if some tasks timeout.
         */
        private boolean allowPartialSuccess = true;

    }

    @Data
    public static class DateSorting {

        /**
         * Enable date-based sorting for applicable document categories. When enabled,
         * pages with detectedDate are sorted chronologically within their assigned groups
         * during initial assignment.
         */
        private boolean enabled = true;

        /**
         * Document categories excluded from date-based sorting. All other categories
         * support intelligent sorting by default.
         *
         * Default exclusions: - UNCLASSIFIED: temporary holding, no sorting needed -
         * INTAKE_FORM: internal forms, not evidence documents - CASE_NOTES: lawyer notes,
         * typically single documents
         */
        private Set<DocumentCategory> excludedCategories = Set.of(DocumentCategory.UNCLASSIFIED);

        /**
         * Check if a document type should have date-based sorting. Returns true for all
         * categories except those in excludedCategories.
         * @param type Document type to check
         * @return true if the type's category is not excluded from sorting
         */
        public boolean isSortableType(DocumentType type) {
            return enabled && type != null && !excludedCategories.contains(type.getCategory());
        }

    }

}
