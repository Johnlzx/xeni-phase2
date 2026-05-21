package com.cosxai.legalcase.config;

import com.cosxai.legalcase.dto.ConversationMessageType;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

/**
 * Configuration for SSE stream timeout per ConversationMessageType.
 *
 * Allows each message type to have independent timeout settings. Default timeout is 5
 * minutes for all types unless explicitly configured.
 *
 * Configuration example: <pre>
 * app:
 *   stream:
 *     timeout:
 *       default-seconds: 300           # Default 5 minutes for all types
 *       per-type:
 *         pre_classify: 600            # 10 minutes for pre-classify (large file uploads)
 *         file_processing: 600         # 10 minutes for file processing
 *         auto_fill: 900               # 15 minutes for auto-fill (portal automation)
 *         confirm_and_process: 600     # 10 minutes for confirm and process
 * </pre>
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.stream.timeout")
public class StreamTimeoutConfig {

    /**
     * Default timeout in seconds for message types not explicitly configured. Default:
     * 900 seconds (15 minutes)
     */
    private int defaultSeconds = 900;

    /**
     * Per-message-type timeout configuration in seconds. Keys should match
     * ConversationMessageType values (e.g., "pre_classify", "file_processing")
     */
    private Map<String, Integer> perType = new java.util.HashMap<>();

    /**
     * Get timeout duration for a specific message type. Falls back to default timeout if
     * not explicitly configured.
     * @param messageType the conversation message type
     * @return timeout duration for this message type
     */
    public Duration getTimeoutFor(ConversationMessageType messageType) {
        if (messageType == null) {
            return Duration.ofSeconds(defaultSeconds);
        }

        String typeKey = messageType.getValue();
        Integer configuredSeconds = perType.get(typeKey);

        if (configuredSeconds != null && configuredSeconds > 0) {
            return Duration.ofSeconds(configuredSeconds);
        }

        return Duration.ofSeconds(defaultSeconds);
    }

    /**
     * Get timeout in seconds for a specific message type. Convenience method for logging
     * and configuration display.
     * @param messageType the conversation message type
     * @return timeout in seconds for this message type
     */
    public int getTimeoutSecondsFor(ConversationMessageType messageType) {
        return (int) getTimeoutFor(messageType).toSeconds();
    }

    /**
     * Get all configured timeouts as a map of MessageType to Duration. Useful for
     * debugging and configuration display.
     * @return map of all message types with their effective timeouts
     */
    public Map<ConversationMessageType, Duration> getAllTimeouts() {
        Map<ConversationMessageType, Duration> result = new EnumMap<>(ConversationMessageType.class);
        for (ConversationMessageType type : ConversationMessageType.values()) {
            result.put(type, getTimeoutFor(type));
        }
        return result;
    }

}
