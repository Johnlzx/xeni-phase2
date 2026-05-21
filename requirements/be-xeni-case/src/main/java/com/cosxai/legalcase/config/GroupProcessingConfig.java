package com.cosxai.legalcase.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Configuration for group processing workflow (ConfirmProcessStreamHandler).
 *
 * <p>
 * Configuration properties:
 * </p>
 * <pre>
 * app:
 *   group-processing:
 *     parallelism:
 *       groups: 5              # Max concurrent group processing tasks
 *     timeout:
 *       total-workflow-seconds: 600  # 10 minutes
 *       allow-partial-success: true
 * </pre>
 *
 * <p>
 * Note: Chunking is NOT needed because TypedOcrProcessingNode already handles page-level
 * parallel processing with ParallelExecutor.
 * </p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.group-processing")
public class GroupProcessingConfig {

    private Parallelism parallelism = new Parallelism();

    private Timeout timeout = new Timeout();

    @Data
    public static class Parallelism {

        /**
         * Max concurrent group processing tasks. Controls semaphore permits in
         * ParallelExecutor. Each group internally uses TypedOcrProcessingNode which has
         * its own AI API rate limiting for segment processing.
         */
        private int groups = 5;

    }

    @Data
    public static class Timeout {

        /**
         * Total workflow timeout in seconds. Prevents infinite waits on slow groups.
         */
        private int totalWorkflowSeconds = 600;

        /**
         * If true, return partial results on timeout. If false, throw exception on
         * timeout.
         */
        private boolean allowPartialSuccess = true;

    }

}
