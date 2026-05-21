package com.cosxai.legalcase.config;

import com.cosxai.legalcase.dto.ConversationMessageType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for StreamTimeoutConfig. Verifies per-message-type timeout configuration
 * behavior.
 */
@DisplayName("StreamTimeoutConfig Tests")
class StreamTimeoutConfigTest {

    private StreamTimeoutConfig config;

    @BeforeEach
    void setUp() {
        config = new StreamTimeoutConfig();
    }

    @Nested
    @DisplayName("Default Timeout Tests")
    class DefaultTimeoutTests {

        @Test
        @DisplayName("Should return default timeout (15 minutes) when no per-type config exists")
        void shouldReturnDefaultTimeoutWhenNoPerTypeConfig() {
            // Given: default config with no per-type overrides

            // When
            Duration timeout = config.getTimeoutFor(ConversationMessageType.GENERAL);

            // Then
            assertThat(timeout).isEqualTo(Duration.ofSeconds(900));
            assertThat(timeout.toMinutes()).isEqualTo(15);
        }

        @Test
        @DisplayName("Should return default timeout for null message type")
        void shouldReturnDefaultTimeoutForNullMessageType() {
            // When
            Duration timeout = config.getTimeoutFor(null);

            // Then
            assertThat(timeout).isEqualTo(Duration.ofSeconds(900));
        }

        @Test
        @DisplayName("Should allow custom default timeout")
        void shouldAllowCustomDefaultTimeout() {
            // Given
            config.setDefaultSeconds(600);

            // When
            Duration timeout = config.getTimeoutFor(ConversationMessageType.GENERAL);

            // Then
            assertThat(timeout).isEqualTo(Duration.ofSeconds(600));
            assertThat(timeout.toMinutes()).isEqualTo(10);
        }

    }

    @Nested
    @DisplayName("Per-Type Timeout Tests")
    class PerTypeTimeoutTests {

        @Test
        @DisplayName("Should return per-type timeout when configured")
        void shouldReturnPerTypeTimeoutWhenConfigured() {
            // Given
            Map<String, Integer> perType = new HashMap<>();
            perType.put("pre_classify", 600);
            config.setPerType(perType);

            // When
            Duration timeout = config.getTimeoutFor(ConversationMessageType.PRE_CLASSIFY);

            // Then
            assertThat(timeout).isEqualTo(Duration.ofSeconds(600));
            assertThat(timeout.toMinutes()).isEqualTo(10);
        }

        @Test
        @DisplayName("Should return default timeout for unconfigured type")
        void shouldReturnDefaultForUnconfiguredType() {
            // Given: configure only pre_classify
            Map<String, Integer> perType = new HashMap<>();
            perType.put("pre_classify", 600);
            config.setPerType(perType);

            // When: request timeout for different type
            Duration timeout = config.getTimeoutFor(ConversationMessageType.GENERAL);

            // Then: should get default
            assertThat(timeout).isEqualTo(Duration.ofSeconds(900));
        }

        @Test
        @DisplayName("Should support multiple per-type configurations")
        void shouldSupportMultiplePerTypeConfigurations() {
            // Given
            Map<String, Integer> perType = new HashMap<>();
            perType.put("pre_classify", 600);
            perType.put("file_processing", 600);
            perType.put("auto_fill", 900);
            perType.put("confirm_and_process", 600);
            config.setPerType(perType);

            // Then
            assertThat(config.getTimeoutFor(ConversationMessageType.PRE_CLASSIFY)).isEqualTo(Duration.ofSeconds(600));
            assertThat(config.getTimeoutFor(ConversationMessageType.FILE_PROCESSING))
                .isEqualTo(Duration.ofSeconds(600));
            assertThat(config.getTimeoutFor(ConversationMessageType.AUTO_FILL)).isEqualTo(Duration.ofSeconds(900));
            assertThat(config.getTimeoutFor(ConversationMessageType.CONFIRM_AND_PROCESS))
                .isEqualTo(Duration.ofSeconds(600));

            // Unconfigured types should use default
            assertThat(config.getTimeoutFor(ConversationMessageType.GENERAL)).isEqualTo(Duration.ofSeconds(900));
            assertThat(config.getTimeoutFor(ConversationMessageType.EMAIL_DRAFT)).isEqualTo(Duration.ofSeconds(900));
        }

        @Test
        @DisplayName("Should ignore zero or negative timeout values")
        void shouldIgnoreZeroOrNegativeTimeoutValues() {
            // Given
            Map<String, Integer> perType = new HashMap<>();
            perType.put("pre_classify", 0);
            perType.put("file_processing", -1);
            config.setPerType(perType);

            // When/Then: should fall back to default
            assertThat(config.getTimeoutFor(ConversationMessageType.PRE_CLASSIFY)).isEqualTo(Duration.ofSeconds(900));
            assertThat(config.getTimeoutFor(ConversationMessageType.FILE_PROCESSING))
                .isEqualTo(Duration.ofSeconds(900));
        }

    }

    @Nested
    @DisplayName("Utility Method Tests")
    class UtilityMethodTests {

        @Test
        @DisplayName("Should return timeout in seconds")
        void shouldReturnTimeoutInSeconds() {
            // Given
            Map<String, Integer> perType = new HashMap<>();
            perType.put("pre_classify", 600);
            config.setPerType(perType);

            // When
            int seconds = config.getTimeoutSecondsFor(ConversationMessageType.PRE_CLASSIFY);

            // Then
            assertThat(seconds).isEqualTo(600);
        }

        @Test
        @DisplayName("Should return all timeouts map")
        void shouldReturnAllTimeoutsMap() {
            // Given
            Map<String, Integer> perType = new HashMap<>();
            perType.put("pre_classify", 600);
            perType.put("auto_fill", 900);
            config.setPerType(perType);

            // When
            Map<ConversationMessageType, Duration> allTimeouts = config.getAllTimeouts();

            // Then
            assertThat(allTimeouts).hasSize(ConversationMessageType.values().length);
            assertThat(allTimeouts.get(ConversationMessageType.PRE_CLASSIFY)).isEqualTo(Duration.ofSeconds(600));
            assertThat(allTimeouts.get(ConversationMessageType.AUTO_FILL)).isEqualTo(Duration.ofSeconds(900));
            assertThat(allTimeouts.get(ConversationMessageType.GENERAL)).isEqualTo(Duration.ofSeconds(900));
        }

    }

    @Nested
    @DisplayName("Configuration Binding Tests")
    class ConfigurationBindingTests {

        @Test
        @DisplayName("Should match ConversationMessageType values")
        void shouldMatchConversationMessageTypeValues() {
            // Given: all message type values
            Map<String, Integer> perType = new HashMap<>();
            for (ConversationMessageType type : ConversationMessageType.values()) {
                perType.put(type.getValue(), 120);
            }
            config.setPerType(perType);

            // Then: each type should resolve correctly
            for (ConversationMessageType type : ConversationMessageType.values()) {
                assertThat(config.getTimeoutFor(type)).as("Timeout for %s", type).isEqualTo(Duration.ofSeconds(120));
            }
        }

        @Test
        @DisplayName("Should verify all message type keys")
        void shouldVerifyAllMessageTypeKeys() {
            // Verify that all ConversationMessageType values are properly mapped
            assertThat(ConversationMessageType.GENERAL.getValue()).isEqualTo("general");
            assertThat(ConversationMessageType.FILE_PROCESSING.getValue()).isEqualTo("file_processing");
            assertThat(ConversationMessageType.EMAIL_DRAFT.getValue()).isEqualTo("email_draft");
            assertThat(ConversationMessageType.DOCUMENTS_SUMMARY.getValue()).isEqualTo("documents_summary");
            assertThat(ConversationMessageType.AUTO_FILL.getValue()).isEqualTo("auto_fill");
            assertThat(ConversationMessageType.CASE_CREATION.getValue()).isEqualTo("case_creation");
            assertThat(ConversationMessageType.PRE_CLASSIFY.getValue()).isEqualTo("pre_classify");
            assertThat(ConversationMessageType.CONFIRM_AND_PROCESS.getValue()).isEqualTo("confirm_and_process");
            assertThat(ConversationMessageType.FIELD_CORRECTION.getValue()).isEqualTo("field_correction");
        }

    }

}
