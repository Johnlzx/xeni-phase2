package com.cosxai.legalcase.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request DTO for processing chat-based field corrections
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Request for processing natural language field corrections via chat")
public class ChatFieldCorrectionRequest {

    @NotBlank(message = "User message is required")
    @Schema(description = "Natural language message from user containing field correction",
            example = "I was born in Jiangsu, China", required = true)
    private String userMessage;

    @Schema(description = "Context about current conflicts or validation issues")
    private Map<String, Object> conflictContext;

    @Schema(description = "Current validation results that might be relevant")
    private Map<String, Object> validationContext;

    @Schema(description = "User ID who sent the message", example = "user@example.com")
    private String userId;

    @Schema(description = "Thread ID for conversation context", example = "thread-123-uuid")
    private String threadId;

    @Schema(description = "Additional metadata for processing")
    private Map<String, Object> metadata;

}