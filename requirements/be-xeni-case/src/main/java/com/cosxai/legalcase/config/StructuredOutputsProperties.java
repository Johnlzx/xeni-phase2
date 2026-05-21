package com.cosxai.legalcase.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration properties for Structured Outputs behavior. Controls whether to use
 * OpenAI native Structured Outputs API or prompt injection.
 *
 * @author COSX AI Team
 * @since 2.0.0
 */
@Configuration
@ConfigurationProperties(prefix = "spring.ai.structured-outputs")
@Data
public class StructuredOutputsProperties {

    /**
     * Enable OpenAI native Structured Outputs API (response_format parameter).
     * <ul>
     * <li>true: Uses OpenAI's native response_format with strict schema validation (100%
     * compliance)</li>
     * <li>false: Uses prompt injection method (schema injected into prompt text)</li>
     * </ul>
     */
    private boolean nativeMode = false;

    /**
     * Validate response against schema after receiving (applies to both modes).
     */
    private boolean validateResponse = true;

    /**
     * Strict mode for native structured outputs (enforces 100% schema compliance). Only
     * applies when nativeMode is true.
     */
    private boolean strict = true;

    /**
     * TOON encoding configuration for prompt injection mode. TOON (Textual Object
     * Notation) is a compact encoding format that significantly reduces token consumption
     * for large JSON schemas.
     */
    private ToonConfig toon = new ToonConfig();

    /**
     * Retry configuration for handling malformed JSON responses.
     */
    private RetryConfig retry = new RetryConfig();

    /**
     * TOON encoding configuration
     */
    @Data
    public static class ToonConfig {

        /**
         * Enable TOON encoding for schema injection. When disabled, always uses plain
         * JSON regardless of schema size.
         */
        private boolean enabled = true;

        /**
         * Schema size threshold in bytes for triggering TOON encoding.
         * <ul>
         * <li>Schema size < threshold: Use plain JSON (simple, reliable)</li>
         * <li>Schema size >= threshold: Use TOON encoding (compressed,
         * token-efficient)</li>
         * </ul>
         * <p>
         * Recommended values:
         * <ul>
         * <li>2KB (2048): Aggressive compression, may compress small schemas</li>
         * <li>8KB (8192): Balanced approach</li>
         * <li>32KB (32768): Conservative, only compress very large schemas (default)</li>
         * </ul>
         * <p>
         * Note: 32KB ≈ 8000 tokens. TOON can typically achieve 30-40% compression, saving
         * ~2400-3200 tokens for a 32KB schema.
         */
        private int thresholdBytes = 32768; // 32KB default

        /**
         * Check if TOON encoding should be used for a given schema size.
         * @param schemaSizeBytes the schema size in bytes
         * @return true if TOON should be used, false otherwise
         */
        public boolean shouldUseToon(int schemaSizeBytes) {
            return enabled && schemaSizeBytes >= thresholdBytes;
        }

    }

    /**
     * Retry configuration for handling malformed JSON responses
     */
    @Data
    public static class RetryConfig {

        /**
         * Enable retry mechanism for malformed JSON responses. When enabled, if JSON
         * validation fails, the system will retry the AI call (up to maxAttempts times)
         * instead of failing immediately.
         */
        private boolean enabled = true;

        /**
         * Maximum number of attempts (initial + retries) for AI calls. For example,
         * maxAttempts=3 means: 1 initial attempt + 2 retries. Minimum value is 1 (no
         * retries).
         */
        private int maxAttempts = 2;

    }

}
